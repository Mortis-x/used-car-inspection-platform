package com.usedcar.platform.intention;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.usedcar.platform.audit.AuditLogService;
import com.usedcar.platform.auth.AuthContext;
import com.usedcar.platform.auth.Role;
import com.usedcar.platform.auth.UserPrincipal;
import com.usedcar.platform.common.BizException;
import com.usedcar.platform.intention.dto.CreateIntentionRequest;
import com.usedcar.platform.intention.dto.IntentionRow;
import com.usedcar.platform.report.InspectionReport;
import com.usedcar.platform.report.InspectionReportMapper;
import com.usedcar.platform.vehicle.Vehicle;
import com.usedcar.platform.vehicle.VehicleMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
public class IntentionService {

    private final IntentionOrderMapper intentionOrderMapper;
    private final InspectionReportMapper reportMapper;
    private final VehicleMapper vehicleMapper;
    private final AuditLogService auditLogService;

    public IntentionService(IntentionOrderMapper intentionOrderMapper,
                            InspectionReportMapper reportMapper,
                            VehicleMapper vehicleMapper,
                            AuditLogService auditLogService) {
        this.intentionOrderMapper = intentionOrderMapper;
        this.reportMapper = reportMapper;
        this.vehicleMapper = vehicleMapper;
        this.auditLogService = auditLogService;
    }

    public List<IntentionRow> list() {
        UserPrincipal principal = AuthContext.require();
        Long buyerId = Role.BUYER.name().equals(principal.role()) ? principal.id() : null;
        Long dealerId = principal.hasRole("DEALER") ? principal.id() : null;
        return intentionOrderMapper.selectRows(buyerId, dealerId);
    }

    @Transactional
    public IntentionOrder create(CreateIntentionRequest request) {
        InspectionReport initial = reportMapper.selectOne(Wrappers.<InspectionReport>lambdaQuery()
                .eq(InspectionReport::getReportNo, request.reportNo()));
        if (initial == null) throw new BizException("报告不存在");
        vehicleMapper.lockById(initial.getVehicleId());
        InspectionReport report = reportMapper.selectOne(Wrappers.<InspectionReport>lambdaQuery()
                .eq(InspectionReport::getReportNo, request.reportNo())
                .last("limit 1 for update"));
        if (report == null || !"ACTIVE".equals(report.getStatus())) {
            throw new BizException("只有已生效报告可以发起购车意向");
        }
        if (request.offerPrice() == null || request.offerPrice() <= 0) {
            throw new BizException("出价必须大于 0");
        }
        if (intentionOrderMapper.findSaleForUpdate(report.getVehicleId()) != null) {
            throw new BizException("该车辆已成交，无法继续出价");
        }
        if (intentionOrderMapper.existingOfferStatus(report.getId(), AuthContext.userId()) != null) {
            throw new BizException("你对该报告已有进行中或已成交的意向单");
        }

        IntentionOrder intention = new IntentionOrder();
        intention.setReportId(report.getId());
        intention.setBuyerId(AuthContext.userId());
        intention.setOfferPrice(request.offerPrice());
        intention.setStatus("PENDING");
        intention.setMessage(request.message());
        intentionOrderMapper.insert(intention);

        auditLogService.record("CREATE", "INTENTION", intention.getId(),
                "买家对报告 " + report.getReportNo() + " 出价 " + request.offerPrice() + " 分");
        return intention;
    }

    @Transactional
    public IntentionOrder counter(Long id, Long price) {
        IntentionOrder intention = require(id);
        requireDealer(intention);
        if (!"PENDING".equals(intention.getStatus())) {
            throw new BizException("当前状态不支持还价");
        }
        if (price == null || price <= 0) {
            throw new BizException("还价必须大于 0");
        }
        ensureNotSold(vehicleIdOf(intention), intention.getId());
        intention.setDealerReplyPrice(price);
        intention.setStatus("COUNTERED");
        intentionOrderMapper.updateById(intention);
        auditLogService.record("UPDATE", "INTENTION", id, "车商还价 " + price + " 分");
        return intention;
    }

    @Transactional
    public IntentionOrder accept(Long id) {
        IntentionOrder intention = require(id);
        requireDealer(intention);
        if (!"PENDING".equals(intention.getStatus())) {
            throw new BizException("当前状态不支持接受");
        }
        Long vehicleId = vehicleIdOf(intention);
        ensureNotSold(vehicleId, intention.getId());
        intention.setStatus("ACCEPTED");
        intentionOrderMapper.updateById(intention);
        closeOtherOpenForVehicle(vehicleId, intention.getId());
        auditLogService.record("UPDATE", "INTENTION", id, "车商接受意向");
        return intention;
    }

    @Transactional
    public IntentionOrder reject(Long id) {
        IntentionOrder intention = require(id);
        requireDealer(intention);
        if (!"PENDING".equals(intention.getStatus())) {
            throw new BizException("当前状态不支持拒绝");
        }
        intention.setStatus("REJECTED");
        intentionOrderMapper.updateById(intention);
        auditLogService.record("UPDATE", "INTENTION", id, "车商拒绝意向");
        return intention;
    }

    /**
     * 买家接受车商还价：还价后必须由买家确认，意向单才真正成交。
     */
    @Transactional
    public IntentionOrder confirmCounter(Long id) {
        IntentionOrder intention = require(id);
        requireBuyerOwner(intention);
        if (!"COUNTERED".equals(intention.getStatus())) {
            throw new BizException("当前没有待确认的车商还价");
        }
        Long vehicleId = vehicleIdOf(intention);
        ensureNotSold(vehicleId, intention.getId());
        intention.setStatus("ACCEPTED");
        intentionOrderMapper.updateById(intention);
        closeOtherOpenForVehicle(vehicleId, intention.getId());
        auditLogService.record("UPDATE", "INTENTION", id, "买家接受车商还价，意向成交");
        return intention;
    }

    @Transactional
    public IntentionOrder declineCounter(Long id) {
        IntentionOrder intention = require(id);
        requireBuyerOwner(intention);
        if (!"COUNTERED".equals(intention.getStatus())) {
            throw new BizException("当前没有待确认的车商还价");
        }
        intention.setStatus("REJECTED");
        intentionOrderMapper.updateById(intention);
        auditLogService.record("UPDATE", "INTENTION", id, "买家拒绝车商还价");
        return intention;
    }

    @Transactional
    public IntentionOrder cancel(Long id) {
        IntentionOrder intention = require(id);
        if (!Objects.equals(intention.getBuyerId(), AuthContext.userId())) {
            throw new BizException(403, "只能取消自己的意向单");
        }
        if (!List.of("PENDING", "COUNTERED").contains(intention.getStatus())) {
            throw new BizException("当前状态不支持取消");
        }
        intention.setStatus("CANCELLED");
        intentionOrderMapper.updateById(intention);
        auditLogService.record("UPDATE", "INTENTION", id, "买家取消意向");
        return intention;
    }

    private IntentionOrder require(Long id) {
        IntentionOrder initial = intentionOrderMapper.selectById(id);
        if (initial == null) throw new BizException(404, "意向单不存在");
        vehicleMapper.lockById(vehicleIdOf(initial));
        IntentionOrder intention = intentionOrderMapper.selectForUpdate(id);
        if (intention == null) {
            throw new BizException(404, "意向单不存在");
        }
        return intention;
    }

    /** 意向单对应的车辆 */
    private Long vehicleIdOf(IntentionOrder intention) {
        InspectionReport report = reportMapper.selectById(intention.getReportId());
        if (report == null || report.getVehicleId() == null) {
            throw new BizException("意向单对应的报告或车辆不存在");
        }
        return report.getVehicleId();
    }

    /**
     * 同一辆车只允许成交一次。
     * 对车辆下的意向行加锁后检查是否已有其他成交记录，避免两个买家同时被接受。
     */
    private void ensureNotSold(Long vehicleId, Long selfId) {
        Long soldId = intentionOrderMapper.findSaleForUpdate(vehicleId);
        if (soldId != null && !Objects.equals(soldId, selfId)) {
            throw new BizException("该车辆已有成交意向，不能重复成交");
        }
    }

    /** 成交后自动关闭同一车辆下其他待响应/已还价的意向 */
    private void closeOtherOpenForVehicle(Long vehicleId, Long selfId) {
        List<Long> openIds = intentionOrderMapper.selectOpenForVehicle(vehicleId);
        if (openIds == null) {
            return;
        }
        for (Long openId : openIds) {
            if (Objects.equals(openId, selfId)) {
                continue;
            }
            IntentionOrder other = intentionOrderMapper.selectById(openId);
            if (other == null) {
                continue;
            }
            other.setStatus("CANCELLED");
            intentionOrderMapper.updateById(other);
            auditLogService.record("UPDATE", "INTENTION", openId, "车辆已成交，系统自动关闭该意向");
        }
    }

    private void requireBuyerOwner(IntentionOrder intention) {
        if (!Objects.equals(intention.getBuyerId(), AuthContext.userId())) {
            throw new BizException(403, "只能操作自己的意向单");
        }
    }

    /**
     * 车商响应权限：车辆登记了归属车商时校验归属，未登记则任一车商可响应（便于演示）。
     */
    private void requireDealer(IntentionOrder intention) {
        UserPrincipal principal = AuthContext.require();
        if (principal.hasRole("OPERATOR", "ADMIN")) {
            return;
        }
        if (!Role.DEALER.name().equals(principal.role())) {
            throw new BizException(403, "只有车商可以响应意向单");
        }
        InspectionReport report = reportMapper.selectById(intention.getReportId());
        Vehicle vehicle = report == null ? null : vehicleMapper.selectById(report.getVehicleId());
        if (vehicle != null && vehicle.getDealerId() != null
                && !Objects.equals(vehicle.getDealerId(), principal.id())) {
            throw new BizException(403, "该车辆不属于你，无法响应");
        }
    }
}
