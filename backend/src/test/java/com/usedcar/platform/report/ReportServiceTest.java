package com.usedcar.platform.report;

import com.usedcar.platform.approval.ApprovalTask;
import com.usedcar.platform.approval.ApprovalTaskMapper;
import com.usedcar.platform.attachment.AttachmentService;
import com.usedcar.platform.audit.AuditLogService;
import com.usedcar.platform.auth.AuthContext;
import com.usedcar.platform.auth.UserPrincipal;
import com.usedcar.platform.common.BizException;
import com.usedcar.platform.inspection.InspectionItem;
import com.usedcar.platform.inspection.InspectionItemMapper;
import com.usedcar.platform.inspection.InspectionOrder;
import com.usedcar.platform.inspection.InspectionOrderMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReportServiceTest {

    @Test
    void applicantCannotApproveOrRejectOwnTaskEvenAsAdmin() {
        var tasks = mock(ApprovalTaskMapper.class);
        var service = new ReportService(null, null, null, null, null, tasks, null, null, null, null, null, null);
        var pending = new ApprovalTask();
        pending.setStatus("PENDING");
        pending.setApplyUserId(1L);
        when(tasks.selectOne(any())).thenReturn(pending);
        AuthContext.set(new UserPrincipal(1L, "admin", "", "ADMIN"));
        try {
            assertEquals(403, assertThrows(BizException.class, () -> service.approve(3L, null)).getCode());
            assertEquals(403, assertThrows(BizException.class, () -> service.reject(3L, "补充材料")).getCode());
            assertEquals("PENDING", pending.getStatus());
        } finally {
            AuthContext.clear();
        }
    }

    @Test
    void rejectedDraftCanBeReplacedOnceWithANewVersion() {
        var reports = mock(InspectionReportMapper.class);
        var orders = mock(InspectionOrderMapper.class);
        var items = mock(InspectionItemMapper.class);
        var service = new ReportService(reports, null, orders, items, null,
                mock(ApprovalTaskMapper.class), null, null, null, null, mock(AuditLogService.class), mock(AttachmentService.class));
        var order = new InspectionOrder();
        order.setStatus("PENDING_REPORT");
        order.setInspectorId(1L);
        var previous = new InspectionReport();
        previous.setStatus("VOID");
        previous.setVersion(1);
        var item = new InspectionItem();
        item.setCategory("ENGINE");
        item.setScore(80);
        when(orders.lockById(3L)).thenReturn(order);
        when(reports.selectOne(any())).thenReturn(previous);
        when(items.selectList(any())).thenReturn(List.of(item));
        AuthContext.set(new UserPrincipal(1L, "inspector", "", "INSPECTOR"));
        try {
            service.generate(3L, "复核");
            var replacement = ArgumentCaptor.forClass(InspectionReport.class);
            verify(reports).insert(replacement.capture());
            assertEquals(2, replacement.getValue().getVersion());
            assertEquals("DRAFT", replacement.getValue().getStatus());
            assertThrows(BizException.class, () -> service.generate(3L, "重复提交"));
        } finally {
            AuthContext.clear();
        }
    }
}
