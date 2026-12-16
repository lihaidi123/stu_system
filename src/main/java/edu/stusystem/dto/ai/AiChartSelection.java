package edu.stusystem.dto.ai;

public record AiChartSelection(
        boolean generate,
        AiChartIntent.ChartType chartType,
        AiChartIntent.ChartMetric metric,
        AiChartIntent.ChartGroup groupBy,
        Reason reason) {
    public enum Reason { INSUFFICIENT_DATA, UNSUPPORTED_REQUEST, NOT_CHARTABLE }
}
