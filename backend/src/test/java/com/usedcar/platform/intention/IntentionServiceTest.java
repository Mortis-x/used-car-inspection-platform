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
        order.setReportId(3L);
        order.setBuyerId(1L);
        order.setStatus("PENDING");
        when(orders.selectOne(any())).thenReturn(order);

        service.counter(4L, 12000L);
        assertThrows(BizException.class, () -> service.counter(4L, 14000L));
        assertThrows(BizException.class, () -> service.accept(4L));
        assertEquals(12000L, order.getDealerReplyPrice());
        AuthContext.set(new UserPrincipal(1L, "buyer", "", "BUYER"));
        assertEquals("ACCEPTED", service.confirmCounter(4L).getStatus());
    }

    @Test
    void buyerCannotBidAgainAfterAcceptance() {
        AuthContext.set(new UserPrincipal(1L, "buyer", "", "BUYER"));
        var report = new InspectionReport();
        report.setId(3L);
        report.setStatus("ACTIVE");
        when(reports.selectOne(any())).thenReturn(report);
        when(orders.existingOfferStatus(3L, 1L)).thenReturn("ACCEPTED");
        assertThrows(BizException.class, () -> service.create(new CreateIntentionRequest("RP1", 10000L, "")));
    }
}
