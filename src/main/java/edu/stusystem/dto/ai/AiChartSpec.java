package edu.stusystem.dto.ai;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AiChartSpec(
        int schemaVersion,
        UUID chartId,
        UUID datasetId,
        AiChartIntent.ChartType chartType,
        AiChartIntent.ChartMetric metric,
        String title,
        String unit,
        String scopeLabel,
        List<String> categories,
        List<Series> series,
        Instant generatedAt,
        List<String> warnings) {
    public record Series(String name, List<BigDecimal> values, List<Long> recordCounts, List<Long> studentCounts) {}
}
