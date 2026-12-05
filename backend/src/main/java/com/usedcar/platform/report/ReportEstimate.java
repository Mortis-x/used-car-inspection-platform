package com.usedcar.platform.report;

public record ReportEstimate(int totalScore, String grade, long priceLow, long priceHigh) {
    public static ReportEstimate calculate(int score, String grade) {
        long center = 12_000_000L * score / 100;
        return new ReportEstimate(score, grade, center * 92 / 100 / 1000 * 1000,
                center * 108 / 100 / 1000 * 1000);
    }
}
