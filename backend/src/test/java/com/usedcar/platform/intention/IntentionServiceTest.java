package com.usedcar.platform.intention;

import com.usedcar.platform.audit.AuditLogService;
import com.usedcar.platform.auth.AuthContext;
import com.usedcar.platform.auth.UserPrincipal;
import com.usedcar.platform.common.BizException;
import com.usedcar.platform.intention.dto.CreateIntentionRequest;
import com.usedcar.platform.report.InspectionReport;
import com.usedcar.platform.report.InspectionReportMapper;
import com.usedcar.platform.vehicle.VehicleMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IntentionServiceTest {
    private final IntentionOrderMapper orders = mock(IntentionOrderMapper.class);
    private final InspectionReportMapper reports = mock(InspectionReportMapper.class);
    private final IntentionService service = new IntentionService(orders, reports,
            mock(VehicleMapper.class), mock(AuditLogService.class));

    @AfterEach
    void clearUser() {
        AuthContext.clear();
    }

    @Test
    void counterOfferRequiresBuyerConfirmation() {
        AuthContext.set(new UserPrincipal(2L, "dealer", "", "DEALER"));
        var order = new IntentionOrder();
        order.setId(4L);
        order.setReportId(3L);
        order.setBuyerId(1L);
        order.setStatus("PENDING");
        when(orders.selectById(4L)).thenReturn(order);
        when(orders.selectForUpdate(4L)).thenReturn(order);
        // 成交校验需要报告与车辆信息，这里给出可以正常解析的报告
        var report = new InspectionReport();
        report.setId(3L);
        report.setVehicleId(9L);
        when(reports.selectById(3L)).thenReturn(report);
        // 该车辆此前没有其他成交记录
        when(orders.findSaleForUpdate(9L)).thenReturn(null);
        when(orders.selectOpenForVehicle(9L)).thenReturn(java.util.List.of(4L));

        service.counter(4L, 12000L);
        assertThrows(BizException.class, () -> service.counter(4L, 14000L));
        assertThrows(BizException.class, () -> service.accept(4L));
        assertEquals(12000L, order.getDealerReplyPrice());
        AuthContext.set(new UserPrincipal(1L, "buyer", "", "BUYER"));
        assertEquals("ACCEPTED", service.confirmCounter(4L).getStatus());
    }

    @Test
    void cannotAcceptWhenVehicleAlreadySold() {
        AuthContext.set(new UserPrincipal(2L, "dealer", "", "DEALER"));
        var order = new IntentionOrder();
        order.setId(5L);
        order.setReportId(3L);
        order.setBuyerId(2L);
        order.setStatus("PENDING");
        when(orders.selectById(5L)).thenReturn(order);
        when(orders.selectForUpdate(5L)).thenReturn(order);
        var report = new InspectionReport();
        report.setId(3L);
        report.setVehicleId(9L);
        when(reports.selectById(3L)).thenReturn(report);
        // 同一车辆已有其他意向成交
        when(orders.findSaleForUpdate(9L)).thenReturn(99L);

        assertThrows(BizException.class, () -> service.accept(5L));
        assertEquals("PENDING", order.getStatus());
    }

    @Test
    void anotherBuyerCannotBidAfterVehicleIsSold() {
        AuthContext.set(new UserPrincipal(1L, "buyer", "", "BUYER"));
        var report = new InspectionReport();
        report.setId(3L);
        report.setStatus("ACTIVE");
        report.setVehicleId(9L);
        when(reports.selectOne(any())).thenReturn(report);
        when(orders.findSaleForUpdate(9L)).thenReturn(99L);
        assertEquals("该车辆已成交，无法继续出价", assertThrows(BizException.class,
                () -> service.create(new CreateIntentionRequest("RP1", 10000L, ""))).getMessage());
    }
}
