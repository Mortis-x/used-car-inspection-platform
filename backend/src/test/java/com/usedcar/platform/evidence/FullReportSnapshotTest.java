package com.usedcar.platform.evidence;

import com.usedcar.platform.common.BizException;
import com.usedcar.platform.report.InspectionReport;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FullReportSnapshotTest {
    @Test
    void itemChangesAffectActiveVersionsAndArchivedVersionsKeepTheirOwnScores() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        FullReportSnapshot snapshots = new FullReportSnapshot(jdbc);
        InspectionReport report = new InspectionReport();
        report.setId(1L);
        report.setOrderId(2L);
        report.setVehicleId(3L);
        when(jdbc.queryForMap(anyString(), anyLong())).thenReturn(Map.of("id", 1L));
        when(jdbc.queryForList(contains("from inspection_item"), eq(2L)))
                .thenReturn(List.of(Map.of("score", 80, "remark", "复检前")))
                .thenReturn(List.of(Map.of("score", 85, "remark", "复检后")));

        String issued = snapshots.issue(report, "{}");
        var saved = FullReportSnapshot.read(issued);
        assertEquals(2, saved.get("schemaVersion").intValue());
        assertNotEquals(issued, snapshots.capture(report, "{}", null));
        assertEquals(issued, snapshots.capture(report, "{}", saved.get("items")));
        assertEquals(80, FullReportSnapshot.archivedItems(saved).getFirst().getScore());
    }

    @Test
    void waitsForAttachmentFingerprintBeforeIssuing() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        InspectionReport report = new InspectionReport();
        report.setOrderId(2L);
        when(jdbc.queryForList(contains("from attachment"), eq(2L)))
                .thenReturn(List.of(Map.of("status", "PROCESSING")));
        assertThrows(BizException.class, () -> new FullReportSnapshot(jdbc).issue(report, "{}"));
    }
}
