package com.usedcar.platform.evidence;

import com.usedcar.platform.evidence.dto.ChainVerification;
import com.usedcar.platform.evidence.dto.ReportSnapshot;
import com.usedcar.platform.inspection.InspectionItemMapper;
import com.usedcar.platform.report.InspectionReport;
import com.usedcar.platform.report.InspectionReportMapper;
import com.usedcar.platform.vehicle.Vehicle;
import com.usedcar.platform.vehicle.VehicleMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicVerifyServiceTest {

    @Test
    void verificationChecksBothLiveFieldsAndTheStoredSnapshot() {
        var reports = mock(InspectionReportMapper.class);
        var vehicles = mock(VehicleMapper.class);
        var chain = mock(EvidenceChainMapper.class);
        var evidence = mock(EvidenceService.class);
        var canonicalizer = new Canonicalizer();
        var service = new PublicVerifyService(reports, vehicles, mock(InspectionItemMapper.class),
                chain, mock(VerifyRecordMapper.class), evidence, canonicalizer, null);

        var report = new InspectionReport();
        report.setId(1L);
        report.setVehicleId(2L);
        report.setOrderId(3L);
        report.setReportNo("RP1");
        report.setStatus("ACTIVE");
        report.setIssuedAt(LocalDateTime.of(2026, 1, 2, 12, 0));
        report.setTotalScore(82);
        report.setGrade("A");
        var vehicle = new Vehicle();
        vehicle.setMileage(92000);
        vehicle.setVin("VIN");
        var snapshot = new ReportSnapshot("RP1", "VIN", 92000, 82, "A", List.of(),
                null, null, report.getIssuedAt().atZone(ZoneId.systemDefault()).toInstant());
        report.setCanonicalJson(canonicalizer.canonicalize(snapshot));
        var record = new EvidenceChainRecord();
        record.setReportId(1L);
        record.setReportHash(canonicalizer.canonicalizeAndHash(snapshot));
        when(reports.selectOne(any())).thenReturn(report);
        when(vehicles.selectById(2L)).thenReturn(vehicle);
        when(chain.selectOne(any())).thenReturn(record);
        when(evidence.verifyAll()).thenReturn(ChainVerification.pass());

        assertTrue(service.verify("RP1", null, null).valid());
        vehicle.setPlateNo(" 沪A12 ");
        assertEquals("***", service.verify("RP1", null, null).plateMasked());
        vehicle.setPlateNo("沪A12345");
        assertEquals("沪A***45", service.verify("RP1", null, null).plateMasked());
        vehicle.setVin("DIFFERENT");
        var mismatch = service.verify("RP1", null, null);
        assertFalse(mismatch.valid());
        assertEquals("已隐藏", mismatch.diffs().getFirst().stored());
        assertFalse(mismatch.diffs().getFirst().current().contains("DIFFERENT"));
        vehicle.setVin("VIN");
        vehicle.setMileage(95000);
        var changed = service.verify("RP1", null, null);
        assertFalse(changed.valid());
        assertEquals("表显里程", changed.diffs().get(0).field());
        vehicle.setMileage(92000);
        report.setVersion(1);
        report.setStatus("SUPERSEDED");
        assertFalse(service.verify("RP1", null, null).valid());
        when(reports.hasIssuedSuccessor(3L, 1)).thenReturn(true);
        assertTrue(service.verify("RP1", null, null).valid());
        report.setCanonicalJson("{}");
        assertFalse(service.verify("RP1", null, null).valid());
    }
}
