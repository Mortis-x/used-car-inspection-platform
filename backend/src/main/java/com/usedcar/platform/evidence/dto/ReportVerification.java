package com.usedcar.platform.evidence.dto;

import java.time.LocalDateTime;

/**
 * 单份报告验真结果。
 */
public record ReportVerification(
        String reportNo,
        boolean valid,
        String message,
        Integer totalScore,
        String grade,
        LocalDateTime issuedAt,
        Long chainSeq,
        String recordHash
) {
}
