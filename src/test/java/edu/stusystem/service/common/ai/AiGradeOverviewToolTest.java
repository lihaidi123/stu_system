package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.service.common.scope.ScopedQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AiGradeOverviewToolTest {
    private final ScopedQueryService queries = mock(ScopedQueryService.class);
    private final AiCredentialBoundedExecutor credentials = mock(AiCredentialBoundedExecutor.class);
    private final AiMessageSafetyGuard safety = new AiMessageSafetyGuard();
    private final AiGradeOverviewTool tool = new AiGradeOverviewTool(queries, credentials, safety);
    private final CurrentUser user = new CurrentUser(10, "teacher", "Teacher", "TEACHER", 3, null);
    private final AiCredentialReference credential = mock(AiCredentialReference.class);

    @Test
    void resolvesExactVisibleFiltersAndReturnsOnlyAllowlistedAggregates() {
        when(queries.options(user, ScopeResource.TERM, "2026 Fall", 1, 100)).thenReturn(options("71", "2026 Fall"));
        when(queries.options(user, ScopeResource.CLASS, "Class A", 1, 100)).thenReturn(options("81", "Class A"));
        when(queries.options(user, ScopeResource.COURSE, "Algorithms", 1, 100)).thenReturn(options("91", "Algorithms"));
        when(queries.overview(user, 71L, 81L, 91L)).thenReturn(Map.ofEntries(
                Map.entry("recordCount", 5), Map.entry("studentCount", 3), Map.entry("arithmeticAverage", 80.0),
                Map.entry("weightedAverage", 82.5), Map.entry("gpa", 3.4), Map.entry("passRate", 80.0),
                Map.entry("scoreDistribution", List.of()), Map.entry("courses", List.of()), Map.entry("terms", List.of()),
                Map.entry("studentId", 777), Map.entry("full_name", "Private Name")));
        tool.callback(user, credential).call("{\"termName\":\"2026 Fall\",\"className\":\"Class A\",\"courseName\":\"Algorithms\"}");
        verify(queries).overview(user, 71L, 81L, 91L);
        verify(credentials, times(2)).verifyCurrent(credential);
    }

    @Test
    void unknownOrOutOfScopeNameUsesUniformUnavailableResponseAndNeverQueriesOverview() {
        when(queries.options(user, ScopeResource.CLASS, "Secret Class", 1, 100))
                .thenReturn(Map.of("items", List.of(), "total", 0));
        String result = tool.callback(user, credential).call("{\"className\":\"Secret Class\"}");
        assertThat(result).contains("查询未能完成").doesNotContain("Secret Class");
        verify(queries, never()).overview(any(), any(), any(), any());
    }

    @Test
    void duplicateVisibleNamesAreRejectedAsAmbiguousWithoutQueryingFacts() {
        when(queries.options(user, ScopeResource.COURSE, "Seminar", 1, 100)).thenReturn(Map.of(
                "items", List.of(option("1", "Seminar"), option("2", "Seminar")), "total", 2));
        assertThat(tool.callback(user, credential).call("{\"courseName\":\"Seminar\"}"))
                .contains("查询未能完成");
        verify(queries, never()).overview(any(), any(), any(), any());
    }

    @Test
    void permitsAtMostEightCallsInOneChatRequest() {
        when(queries.overview(user, null, null, null)).thenReturn(Map.of(
                "recordCount", 0, "studentCount", 0, "scoreDistribution", List.of(), "courses", List.of(), "terms", List.of()));
        var callback = tool.callback(user, credential);
        for (int i = 0; i < 8; i++) callback.call("{}");
        assertThat(callback.call("{}")).contains("超过本轮限制");
        verify(queries, times(8)).overview(user, null, null, null);
    }

    @Test
    void returnsAuthorizedStudentGradeRowsWithoutStudentNumbers() {
        var admin = new CurrentUser(1, "admin", "Admin", "ADMIN", 1, null);
        when(queries.students(admin, null, "测试学生", 1, 100)).thenReturn(Map.of(
                "items", List.of(Map.of("id", "1", "student_no", "00012345678901234567",
                        "full_name", "测试学生", "class_id", "11", "class_name", "Test Class")),
                "total", 1));
        when(queries.studentDetail(admin, 1L, null, null)).thenReturn(Map.of(
                "records", List.of(Map.of("course_name", "数据结构", "term_name", "Seed Term 1",
                        "credits_snapshot", new java.math.BigDecimal("3"), "assessment_type", "EXAM",
                        "score_value", new java.math.BigDecimal("90"), "grade_point", new java.math.BigDecimal("4"))),
                "summaries", List.of()));

        String result = tool.studentGradesSession(admin, credential).callback().call("{\"studentName\":\"测试学生\"}");

        assertThat(result).contains("测试学生", "Test Class", "数据结构", "Seed Term 1", "90")
                .doesNotContain("student_no", "00012345678901234567", "studentId");
        verify(queries).studentDetail(admin, 1L, null, null);
    }

    @Test
    void studentRoleCanQueryOwnGradesWithoutSupplyingANameButCannotUseAnotherName() {
        var self = new CurrentUser(3, "student1", "测试学生", "STUDENT", 0, 1L);
        when(queries.students(self, null, null, 1, 100)).thenReturn(Map.of(
                "items", List.of(Map.of("id", "1", "full_name", "测试学生", "class_name", "Test Class")), "total", 1));
        when(queries.studentDetail(self, 1L, null, null)).thenReturn(Map.of(
                "records", List.of(Map.of("course_name", "数据结构", "term_name", "Seed Term 1",
                        "credits_snapshot", new java.math.BigDecimal("3"), "assessment_type", "EXAM",
                        "score_value", new java.math.BigDecimal("90"), "grade_point", new java.math.BigDecimal("4"))),
                "summaries", List.of()));

        assertThat(tool.studentGradesSession(self, credential).callback().call("{}"))
                .contains("测试学生", "数据结构", "90");
        assertThat(tool.studentGradesSession(self, credential).callback().call("{\"studentName\":\"其他学生\"}"))
                .contains("查询未能完成");
        verify(queries).studentDetail(self, 1L, null, null);
    }

    @Test
    void ambiguousVisibleStudentNamesDoNotQueryDetails() {
        var admin = new CurrentUser(1, "admin", "Admin", "ADMIN", 1, null);
        when(queries.students(admin, null, "同名", 1, 100)).thenReturn(Map.of(
                "items", List.of(
                        Map.of("id", "1", "full_name", "同名", "class_name", "A"),
                        Map.of("id", "2", "full_name", "同名", "class_name", "B")),
                "total", 2));
        assertThat(tool.studentGradesSession(admin, credential).callback().call("{\"studentName\":\"同名\"}"))
                .contains("查询未能完成");
        verify(queries, never()).studentDetail(any(), any(), any(), any());
    }

    @Test
    void resolvesVisibleStudentNameFromIntentForServerSideGradeLookup() {
        var admin = new CurrentUser(1, "admin", "Admin", "ADMIN", 1, null);
        var student = Map.<String, Object>of("id", "1", "full_name", "测试学生", "class_name", "Test Class");
        when(queries.students(admin, null, null, 1, 100)).thenReturn(Map.of("items", List.of(student), "total", 1));
        when(queries.students(admin, null, "测试学生", 1, 100)).thenReturn(Map.of("items", List.of(student), "total", 1));
        when(queries.options(admin, ScopeResource.TERM, null, 1, 100)).thenReturn(Map.of("items", List.of(), "total", 0));
        when(queries.options(admin, ScopeResource.CLASS, null, 1, 100)).thenReturn(Map.of("items", List.of(), "total", 0));
        when(queries.options(admin, ScopeResource.COURSE, null, 1, 100)).thenReturn(Map.of("items", List.of(), "total", 0));
        when(queries.studentDetail(admin, 1L, null, null)).thenReturn(Map.of(
                "records", List.of(Map.of("course_name", "数据结构", "term_name", "Seed Term 1",
                        "credits_snapshot", new java.math.BigDecimal("3"), "assessment_type", "EXAM",
                        "score_value", new java.math.BigDecimal("90"), "grade_point", new java.math.BigDecimal("4"))),
                "summaries", List.of()));

        var result = tool.studentGradesForIntent(admin, credential, "测试学生的成绩有哪些");

        assertThat(result).isNotNull();
        assertThat(result.toString()).contains("测试学生", "数据结构", "90").doesNotContain("student_no");
        verify(queries).studentDetail(admin, 1L, null, null);
    }

    private static Map<String, Object> options(String id, String name) {
        return Map.of("items", List.of(option(id, name)), "total", 1);
    }
    private static Map<String, Object> option(String id, String name) {
        return Map.of("id", id, "name", name);
    }
}
