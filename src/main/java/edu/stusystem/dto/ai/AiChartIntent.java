package edu.stusystem.dto.ai;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AiChartIntent(
        @NotNull UUID snapshotId,
        @NotNull ChartType chartType,
        @NotNull ChartMetric metric,
        @NotNull ChartGroup groupBy) {
    public enum ChartType { LINE, BAR, DISTRIBUTION }
    public enum ChartMetric { TERM_GPA, ARITHMETIC_AVERAGE, RECORD_COUNT, PASS_RATE, SCORE_DISTRIBUTION }
    public enum ChartGroup { TERM, COURSE, CLASS }
}
