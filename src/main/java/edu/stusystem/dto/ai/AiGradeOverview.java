package edu.stusystem.dto.ai;

import java.math.BigDecimal;
import java.util.List;

public record AiGradeOverview(
        String scope,
        Integer recordCount,
        Integer studentCount,
        BigDecimal arithmeticAverage,
        BigDecimal weightedAverage,
        BigDecimal gpa,
        BigDecimal passRate,
        List<ScoreBucket> scoreDistribution,
        List<CourseAggregate> courses,
        List<TermAggregate> terms) {

    public record ScoreBucket(String range, Integer count) { }
    public record CourseAggregate(String name, BigDecimal averageScore, Integer recordCount) { }
    public record TermAggregate(String name, BigDecimal averageScore, BigDecimal gpa) { }
}
