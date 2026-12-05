package com.usedcar.platform.evidence.dto;

import java.time.Instant;
import java.util.List;

/**
 * 历史 v1 摘要，也是 v2 完整快照的摘要部分。
 */
public record ReportSnapshot(
        String reportNo,
        String vin,
        Integer mileage,
        Integer totalScore,
        String grade,
        List<DefectEntry> defects,
        Long priceLow,
        Long priceHigh,
        Instant issuedAt
) {
}
