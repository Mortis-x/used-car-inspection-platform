package com.usedcar.platform.dashboard;

import com.usedcar.platform.audit.AuditLogService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class WorkflowTimeoutService {

    private final JdbcTemplate jdbc;
    private final AuditLogService audit;

    @Value("${app.workflow.order-start-hours:168}")
    private long orderStartHours;
    @Value("${app.workflow.intention-response-hours:72}")
    private long intentionResponseHours;
    @Value("${app.workflow.expire-enabled:true}")
    private boolean enabled;

    public WorkflowTimeoutService(JdbcTemplate jdbc, AuditLogService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Scheduled(fixedDelayString = "${app.workflow.sweep-ms:60000}",
            initialDelayString = "${app.workflow.sweep-ms:60000}")
    @Transactional
    public void expireUnansweredWork() {
        if (!enabled) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime orderCutoff = now.minusHours(orderStartHours);
        var orders = jdbc.queryForList("""
                SELECT id FROM inspection_order WHERE status = 'PENDING' AND created_at <= ?
                ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED
                """, Long.class, orderCutoff);
        for (Long id : orders) {
            jdbc.update("UPDATE inspection_order SET status = 'WITHDRAWN', withdraw_reason = ? WHERE id = ?",
                    "待检测超时，系统撤回", id);
            audit.record(null, "SYSTEM", null, "TIMEOUT", "ORDER", id, "待检测超时，系统撤回");
        }

        LocalDateTime intentionCutoff = now.minusHours(intentionResponseHours);
        var intentions = jdbc.queryForList("""
                SELECT id FROM intention_order WHERE status IN ('PENDING', 'COUNTERED') AND updated_at <= ?
                ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED
                """, Long.class, intentionCutoff);
        for (Long id : intentions) {
            jdbc.update("UPDATE intention_order SET status = 'CANCELLED' WHERE id = ?", id);
            audit.record(null, "SYSTEM", null, "TIMEOUT", "INTENTION", id, "交易意向响应超时，系统取消");
        }
    }
}
