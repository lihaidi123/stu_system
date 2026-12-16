package edu.stusystem.service.common.grade;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class GradeAnalyticsService {
    public Map<String, Object> overview(List<Map<String, Object>> rows,
                                        List<Map<String, Object>> termOrder) {
        var facts = rows.stream().map(GradeAnalyticsService::fact).toList();
        var metrics = GradeMetrics.summarize(facts);
        BigDecimal weightedTotal = BigDecimal.ZERO;
        BigDecimal gpaTotal = BigDecimal.ZERO;
        BigDecimal weightSum = BigDecimal.ZERO;
        var studentIds = new HashSet<Long>();
        var bands = new int[5];

        for (var fact : facts) {
            BigDecimal weight = "EXAM".equals(fact.assessmentType())
                    ? fact.credits() : fact.credits().divide(BigDecimal.valueOf(2));
            weightedTotal = weightedTotal.add(fact.score().multiply(weight));
            gpaTotal = gpaTotal.add(fact.gradePoint().multiply(weight));
            weightSum = weightSum.add(weight);
            studentIds.add(fact.studentId());
            int band = fact.score().compareTo(BigDecimal.valueOf(90)) >= 0 ? 0
                    : fact.score().compareTo(BigDecimal.valueOf(80)) >= 0 ? 1
                    : fact.score().compareTo(BigDecimal.valueOf(70)) >= 0 ? 2
                    : fact.score().compareTo(BigDecimal.valueOf(60)) >= 0 ? 3 : 4;
            bands[band]++;
        }

        int recordCount = facts.size();
        int passed = (int) facts.stream()
                .filter(f -> f.score().compareTo(BigDecimal.valueOf(60)) >= 0).count();
        var distribution = new ArrayList<Map<String, Object>>();
        String[] labels = {"90-100", "80-89.99", "70-79.99", "60-69.99", "0-59.99"};
        for (int i = 0; i < bands.length; i++) {
            distribution.add(Map.of("range", labels[i], "count", bands[i]));
        }

        var courseGroups = new TreeMap<String, List<Map<String, Object>>>();
        var termGroups = new TreeMap<String, List<Map<String, Object>>>();
        for (var row : rows) {
            courseGroups.computeIfAbsent((String) row.get("course_id"), ignored -> new ArrayList<>()).add(row);
            termGroups.computeIfAbsent((String) row.get("term_id"), ignored -> new ArrayList<>()).add(row);
        }

        var courses = new ArrayList<Map<String, Object>>();
        courseGroups.values().stream()
                .sorted(Comparator.comparing(items -> (String) items.getFirst().get("course_name")))
                .forEach(items -> {
                    var courseMetrics = GradeMetrics.summarize(items.stream().map(GradeAnalyticsService::fact).toList());
                    var item = new LinkedHashMap<String, Object>();
                    item.put("courseId", items.getFirst().get("course_id"));
                    item.put("courseName", items.getFirst().get("course_name"));
                    item.put("recordCount", courseMetrics.recordCount());
                    item.put("averageScore", rounded(courseMetrics.arithmeticAverage(), 1));
                    item.put("passRate", passRate(items));
                    item.put("studentCount", distinctStudents(items));
                    courses.add(item);
                });

        var trend = new ArrayList<Map<String, Object>>();
        for (var term : termOrder) {
            List<Map<String, Object>> items = termGroups.get((String) term.get("term_id"));
            if (items == null) continue;
            var termMetrics = GradeMetrics.summarize(items.stream().map(GradeAnalyticsService::fact).toList());
            var item = new LinkedHashMap<String, Object>();
            item.put("termId", term.get("term_id"));
            item.put("termName", term.get("term_name"));
            item.put("averageScore", rounded(termMetrics.arithmeticAverage(), 1));
            item.put("gpa", termMetrics.gpa());
            item.put("recordCount", termMetrics.recordCount());
            item.put("passRate", passRate(items));
            item.put("studentCount", distinctStudents(items));
            item.put("scoreDistribution", distribution(items));
            trend.add(item);
        }

        var result = new LinkedHashMap<String, Object>();
        result.put("studentCount", studentIds.size());
        result.put("recordCount", recordCount);
        result.put("totalScore", metrics.totalScore());
        result.put("arithmeticAverage", divide(metrics.totalScore(), recordCount, 1));
        result.put("passRate", recordCount == 0 ? null : BigDecimal.valueOf(passed)
                .multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(recordCount), 1, RoundingMode.HALF_UP));
        result.put("weightedAverage", weightSum.signum() == 0 ? null : weightedTotal.divide(weightSum, 1, RoundingMode.HALF_UP));
        result.put("gpa", weightSum.signum() == 0 ? null : gpaTotal.divide(weightSum, 2, RoundingMode.HALF_UP));
        result.put("scoreDistribution", distribution);
        result.put("courses", courses);
        result.put("terms", trend);
        return result;
    }

    private static BigDecimal rounded(BigDecimal value, int scale) {
        return value == null ? null : value.setScale(scale, RoundingMode.HALF_UP);
    }

    private static BigDecimal divide(BigDecimal numerator, int denominator, int scale) {
        return denominator == 0 ? null : numerator.divide(BigDecimal.valueOf(denominator), scale, RoundingMode.HALF_UP);
    }

    private static BigDecimal passRate(List<Map<String, Object>> rows) {
        if (rows.isEmpty()) return null;
        long passed = rows.stream().filter(row -> ((BigDecimal) row.get("score_value")).compareTo(BigDecimal.valueOf(60)) >= 0).count();
        return BigDecimal.valueOf(passed).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(rows.size()), 1, RoundingMode.HALF_UP);
    }

    private static long distinctStudents(List<Map<String, Object>> rows) {
        return rows.stream().map(row -> row.get("student_id").toString()).distinct().count();
    }

    private static List<Map<String, Object>> distribution(List<Map<String, Object>> rows) {
        String[] labels = {"90-100", "80-89.99", "70-79.99", "60-69.99", "0-59.99"};
        int[] counts = new int[labels.length];
        var students = new java.util.ArrayList<java.util.Set<String>>();
        for (int i = 0; i < labels.length; i++) students.add(new java.util.HashSet<>());
        for (var row : rows) {
            BigDecimal score = (BigDecimal) row.get("score_value");
            int band = score.compareTo(BigDecimal.valueOf(90)) >= 0 ? 0
                    : score.compareTo(BigDecimal.valueOf(80)) >= 0 ? 1
                    : score.compareTo(BigDecimal.valueOf(70)) >= 0 ? 2
                    : score.compareTo(BigDecimal.valueOf(60)) >= 0 ? 3 : 4;
            counts[band]++;
            students.get(band).add(row.get("student_id").toString());
        }
        var result = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < labels.length; i++) {
            var item = new LinkedHashMap<String, Object>();
            item.put("range", labels[i]);
            item.put("count", counts[i]);
            item.put("studentCount", students.get(i).size());
            result.add(item);
        }
        return result;
    }

    private static GradeMetrics.Fact fact(Map<String, Object> row) {
        return new GradeMetrics.Fact(Long.parseLong((String) row.get("student_id")),
                Long.parseLong((String) row.get("course_id")), Long.parseLong((String) row.get("term_id")),
                (BigDecimal) row.get("score_value"), (BigDecimal) row.get("grade_point"),
                (BigDecimal) row.get("credits_snapshot"), (String) row.get("assessment_type"));
    }
}
