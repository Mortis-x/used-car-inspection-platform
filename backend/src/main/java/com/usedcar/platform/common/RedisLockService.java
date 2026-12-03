package com.usedcar.platform.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 基于 Redis 的简单分布式锁：SET NX + TTL，释放时用 Lua 校验持有者。
 * 单机课程项目其实用数据库行锁就够，这里保留 Redis 锁是为了覆盖“多实例部署”场景。
 *
 * 演示环境补充：当 Redis 连接不可用时，自动退化为进程内内存锁，
 * 保证单实例部署下功能仍然可用（多实例部署必须使用 Redis）。
 */
@Service
public class RedisLockService {

    private static final Logger log = LoggerFactory.getLogger(RedisLockService.class);

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;

    /** 单机降级用的内存锁 */
    private final Map<String, String> localLocks = new ConcurrentHashMap<>();
    private final Map<String, Long> localExpireAt = new ConcurrentHashMap<>();
    private volatile boolean redisAvailable = true;

    public RedisLockService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * @return 锁令牌；拿不到锁返回 null
     */
    public String tryLock(String key, Duration ttl) {
        String token = UUID.randomUUID().toString();
        if (redisAvailable) {
            try {
                Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, token, ttl);
                return Boolean.TRUE.equals(acquired) ? token : null;
            } catch (Exception e) {
                redisAvailable = false;
                log.warn("Redis 不可用，自动切换为单机内存锁: {}", e.getMessage());
            }
        }
        return localTryLock(key, token, ttl);
    }

    public void unlock(String key, String token) {
        if (token == null) {
            return;
        }
        if (redisAvailable) {
            try {
                redisTemplate.execute(UNLOCK_SCRIPT, List.of(key), token);
                return;
            } catch (Exception e) {
                redisAvailable = false;
                log.warn("Redis 不可用，改为释放单机内存锁: {}", e.getMessage());
            }
        }
        if (token.equals(localLocks.get(key))) {
            localLocks.remove(key);
            localExpireAt.remove(key);
        }
    }

    private String localTryLock(String key, String token, Duration ttl) {
        long now = System.currentTimeMillis();
        Long expireAt = localExpireAt.get(key);
        if (expireAt != null && expireAt < now) {
            localLocks.remove(key);
            localExpireAt.remove(key);
        }
        if (localLocks.putIfAbsent(key, token) != null) {
            return null;
        }
        localExpireAt.put(key, now + ttl.toMillis());
        return token;
    }
}
