package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.dto.ai.AiChartIntent;
import edu.stusystem.dto.ai.AiSummarySnapshot;
import edu.stusystem.entity.ai.AiCredentialReference;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AiChartServiceTest {
    private final AiSummarySnapshotService snapshots = mock(AiSummarySnapshotService.class);
    private final AiCredentialBoundedExecutor credentials = mock(AiCredentialBoundedExecutor.class);
    private final AiRateLimitService limits = mock(AiRateLimitService.class);
    private final AiChartService service = new AiChartService(snapshots, credentials, limits);
    private final CurrentUser student = new CurrentUser(12, "u", "User", "STUDENT", 4, 41L);
    private final AiCredentialReference credential = mock(AiCredentialReference.class);
    private final UUID snapshotId = UUID.randomUUID();

    @Test
    void buildsTermTrendWithAlignedCategoriesValuesAndDenominators() {
        Map<String, Object> first = Map.of("termName", "2025-2026 第一学期", "gpa", new BigDecimal("3.2"),
                "recordCount", 2L, "studentCount", 1L);
        Map<String, Object> second = Map.of("termName", "2025-2026 第二学期", "gpa", new BigDecimal("3.6"),
                "recordCount", 3L, "studentCount", 1L);
        var snapshot = snapshot(Map.of("recordCount", 5L, "studentCount", 1L, "terms", List.of(first, second)));
        when(snapshots.revalidate(student, credential, snapshotId)).thenReturn(snapshot);

        var spec = service.createForAssistant(student, credential,
                new AiChartIntent(snapshotId, AiChartIntent.ChartType.LINE, AiChartIntent.ChartMetric.TERM_GPA,
                        AiChartIntent.ChartGroup.TERM));

        assertThat(spec.categories()).containsExactly("2025-2026 第一学期", "2025-2026 第二学期");
        assertThat(spec.series()).singleElement().satisfies(series -> {
            assertThat(series.values()).containsExactly(new BigDecimal("3.2"), new BigDecimal("3.6"));
            assertThat(series.recordCounts()).containsExactly(2L, 3L);
            assertThat(series.studentCounts()).containsExactly(1L, 1L);
        });
        assertThat(spec.warnings()).contains("仅显示当前可见单个学生的学期 GPA；不代表班级 GPA");
    }

    @Test
    void buildsScopedClassComparisonFromSnapshotAggregates() {
        Map<String, Object> classA = Map.of("classId", "11", "className", "班级 A", "recordCount", 4L,
                "studentCount", 2L, "averageScore", new BigDecimal("82.5"), "passRate", new BigDecimal("75.0"));
        Map<String, Object> classB = Map.of("classId", "12", "className", "班级 B", "recordCount", 3L,
                "studentCount", 1L, "averageScore", new BigDecimal("90.0"), "passRate", new BigDecimal("100.0"));
        var counselor = new CurrentUser(14, "c", "Counselor", "COUNSELOR", 4, null);
        var snapshot = snapshot(Map.of("recordCount", 7L, "studentCount", 3L, "classes", List.of(classA, classB)));
        when(snapshots.revalidate(counselor, credential, snapshotId)).thenReturn(snapshot);

        var spec = service.createForAssistant(counselor, credential,
                new AiChartIntent(snapshotId, AiChartIntent.ChartType.BAR, AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE,
                        AiChartIntent.ChartGroup.CLASS));

        assertThat(spec.categories()).containsExactly("班级 A", "班级 B");
        assertThat(spec.series()).singleElement().satisfies(series -> {
            assertThat(series.values()).containsExactly(new BigDecimal("82.5"), new BigDecimal("90.0"));
            assertThat(series.recordCounts()).containsExactly(4L, 3L);
            assertThat(series.studentCounts()).containsExactly(2L, 1L);
        });
    }

    @Test
    void rejectsClassGroupingForStudentsAndWhenOnlyOneClassIsVisible() {
        Map<String, Object> classA = Map.of("classId", "11", "className", "班级 A", "recordCount", 4L,
                "studentCount", 2L, "averageScore", new BigDecimal("82.5"), "passRate", new BigDecimal("75.0"));
        var oneClassSnapshot = snapshot(Map.of("recordCount", 4L, "studentCount", 2L, "classes", List.of(classA)));
        when(snapshots.revalidate(student, credential, snapshotId)).thenReturn(oneClassSnapshot);
        var studentFailure = assertThrows(ApiException.class, () -> service.createForAssistant(student, credential,
                new AiChartIntent(snapshotId, AiChartIntent.ChartType.BAR,
                        AiChartIntent.ChartMetric.RECORD_COUNT, AiChartIntent.ChartGroup.CLASS)));
        assertThat(studentFailure.code()).isEqualTo("AI_CHART_UNSUPPORTED");

        var counselor = new CurrentUser(14, "c", "Counselor", "COUNSELOR", 4, null);
        when(snapshots.revalidate(counselor, credential, snapshotId)).thenReturn(oneClassSnapshot);
        var insufficient = assertThrows(ApiException.class, () -> service.createForAssistant(counselor, credential,
                new AiChartIntent(snapshotId, AiChartIntent.ChartType.BAR,
                        AiChartIntent.ChartMetric.RECORD_COUNT, AiChartIntent.ChartGroup.CLASS)));
        assertThat(insufficient.code()).isEqualTo("AI_CHART_INSUFFICIENT_DATA");
    }

    @Test
    void rejectsMoreThanEightVisibleClassesInsteadOfTruncating() {
        List<Map<String, Object>> classes = java.util.stream.IntStream.range(1, 10)
                .mapToObj(id -> Map.<String, Object>of("classId", Integer.toString(id), "className", "班级 " + id,
                        "recordCount", 1L, "studentCount", 1L, "averageScore", BigDecimal.valueOf(80 + id),
                        "passRate", new BigDecimal("100.0")))
                .toList();
        var counselor = new CurrentUser(14, "c", "Counselor", "COUNSELOR", 4, null);
        var snapshot = snapshot(Map.of("recordCount", 9L, "studentCount", 9L, "classes", classes));
        when(snapshots.revalidate(counselor, credential, snapshotId)).thenReturn(snapshot);

        var failure = assertThrows(ApiException.class, () -> service.createForAssistant(counselor, credential,
                new AiChartIntent(snapshotId, AiChartIntent.ChartType.BAR,
                        AiChartIntent.ChartMetric.RECORD_COUNT, AiChartIntent.ChartGroup.CLASS)));

        assertThat(failure.code()).isEqualTo("AI_LIMIT_EXCEEDED");
    }

    @Test
    void buildsDistributionInDocumentedOrderWithSeparateRecordAndStudentCounts() {
        List<Map<String, Object>> bands = List.of(
                band("0-59.99", 1, 1), band("60-69.99", 2, 1), band("70-79.99", 3, 2),
                band("80-89.99", 4, 3), band("90-100", 5, 4));
        Map<String, Object> term = Map.of("termName", "2025-2026 第一学期", "scoreDistribution", bands);
        var snapshot = snapshot(Map.of("recordCount", 15L, "studentCount", 4L, "terms", List.of(term)));
        when(snapshots.revalidate(student, credential, snapshotId)).thenReturn(snapshot);

        var spec = service.createForAssistant(student, credential,
                new AiChartIntent(snapshotId, AiChartIntent.ChartType.DISTRIBUTION,
                        AiChartIntent.ChartMetric.SCORE_DISTRIBUTION, AiChartIntent.ChartGroup.TERM));

        assertThat(spec.categories()).containsExactly("[0,60)", "[60,70)", "[70,80)", "[80,90)", "[90,100]");
        assertThat(spec.series()).singleElement().satisfies(series -> {
            assertThat(series.values()).containsExactly(new BigDecimal("5"), new BigDecimal("4"),
                    new BigDecimal("3"), new BigDecimal("2"), new BigDecimal("1"));
            assertThat(series.recordCounts()).containsExactly(5L, 4L, 3L, 2L, 1L);
            assertThat(series.studentCounts()).containsExactly(4L, 3L, 2L, 1L, 1L);
        });
    }

    @Test
    void rejectsLineTrendWhenOnlyOneVisibleTermExists() {
        Map<String, Object> term = Map.of("termName", "2025-2026 第一学期", "gpa", new BigDecimal("3.2"),
                "recordCount", 2L, "studentCount", 1L);
        var snapshot = snapshot(Map.of("recordCount", 2L, "studentCount", 1L, "terms", List.of(term)));
        when(snapshots.revalidate(student, credential, snapshotId)).thenReturn(snapshot);

        var failure = assertThrows(ApiException.class, () -> service.createForAssistant(student, credential,
                new AiChartIntent(snapshotId, AiChartIntent.ChartType.LINE, AiChartIntent.ChartMetric.TERM_GPA,
                        AiChartIntent.ChartGroup.TERM)));

        assertThat(failure.code()).isEqualTo("AI_CHART_INSUFFICIENT_DATA");
    }

    @Test
    void rejectsCourseComparisonWhenOnlyOneVisibleCourseExists() {
        Map<String, Object> course = Map.of("courseName", "课程 A", "averageScore", new BigDecimal("88.0"),
                "recordCount", 2L, "studentCount", 1L);
        var snapshot = snapshot(Map.of("recordCount", 2L, "studentCount", 1L, "courses", List.of(course)));
        when(snapshots.revalidate(student, credential, snapshotId)).thenReturn(snapshot);

        var failure = assertThrows(ApiException.class, () -> service.createForAssistant(student, credential,
                new AiChartIntent(snapshotId, AiChartIntent.ChartType.BAR,
                        AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE, AiChartIntent.ChartGroup.COURSE)));

        assertThat(failure.code()).isEqualTo("AI_CHART_INSUFFICIENT_DATA");
    }

    private static Map<String, Object> band(String range, long count, long studentCount) {
        return Map.of("range", range, "count", count, "studentCount", studentCount);
    }

    private AiSummarySnapshot snapshot(Map<String, Object> metrics) {
        Instant now = Instant.now();
        return new AiSummarySnapshot(snapshotId, null, null, null, "本人", now, now.plusSeconds(120),
                "digest", metrics);
    }
}
