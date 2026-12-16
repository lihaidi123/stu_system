package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.dto.ai.AiGradeOverview;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.service.common.scope.ScopedQueryService;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class AiGradeOverviewTool {
    private static final int MAX_CALLS = 8;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final ScopedQueryService queries;
    private final AiCredentialBoundedExecutor credentials;
    private final AiMessageSafetyGuard safety;

    public AiGradeOverviewTool(ScopedQueryService queries, AiCredentialBoundedExecutor credentials, AiMessageSafetyGuard safety) {
        this.queries = queries;
        this.credentials = credentials;
        this.safety = safety;
    }

    public ToolCallback callback(CurrentUser actor, AiCredentialReference credential) {
        return session(actor, credential).callback();
    }

    public ToolSession session(CurrentUser actor, AiCredentialReference credential) {
        return session(actor, credential, new AtomicInteger());
    }

    public ToolSession session(CurrentUser actor, AiCredentialReference credential, AtomicInteger calls) {
        var callback = FunctionToolCallback.<GradeOverviewQuery, String>builder("query_visible_grade_summary", query -> {
                    if (calls.incrementAndGet() > MAX_CALLS) {
                        return "查询次数超过本轮限制，请基于已取得的汇总回答。";
                    }
                    credentials.verifyCurrent(credential);
                    try {
                        String result = execute(actor, credential, query == null ? new GradeOverviewQuery(null, null, null) : query);
                        credentials.verifyCurrent(credential);
                        return result;
                    } catch (RuntimeException failure) {
                        if (failure instanceof ApiException api && ("INVALID_CREDENTIALS".equals(api.code())
                                || "AUTH_STATE_UNAVAILABLE".equals(api.code()))) throw api;
                        credentials.verifyCurrent(credential);
                        return "查询未能完成。目标可能不在当前授权范围内，或查询服务暂不可用。不要推断或透露目标是否存在。";
                    }
                }).inputType(GradeOverviewQuery.class)
                .description("Query de-identified aggregate grade statistics in the caller's currently authorized scope. Optional filters must be exact visible term, class, or course names. Never returns individual records.")
                .build();
        return new ToolSession(callback, calls);
    }

    public StudentGradeToolSession studentGradesSession(CurrentUser actor, AiCredentialReference credential) {
        return studentGradesSession(actor, credential, new AtomicInteger());
    }

    public StudentGradeToolSession studentGradesSession(CurrentUser actor, AiCredentialReference credential, AtomicInteger calls) {
        var callback = FunctionToolCallback.<StudentGradeQuery, String>builder("query_visible_student_grades", query -> {
                    if (calls.incrementAndGet() > MAX_CALLS) {
                        return "查询次数超过本轮限制，请基于已取得的结果回答。";
                    }
                    credentials.verifyCurrent(credential);
                    try {
                        String result = executeStudentGrades(actor, credential, query == null
                                ? new StudentGradeQuery(null, null, null, null) : query);
                        credentials.verifyCurrent(credential);
                        return result;
                    } catch (RuntimeException failure) {
                        if (failure instanceof ApiException api && ("INVALID_CREDENTIALS".equals(api.code())
                                || "AUTH_STATE_UNAVAILABLE".equals(api.code()))) throw api;
                        credentials.verifyCurrent(credential);
                        return "查询未能完成。目标可能不在当前授权范围内，或查询服务暂不可用。不要推断或透露目标是否存在。";
                    }
                }).inputType(StudentGradeQuery.class)
                .description("Query authorized detailed grade records for one visible student by exact full name. Optional filters must be exact visible term, class, or course names. For STUDENT, omit studentName to query self. Returns only authorized course, term, score, credit and GPA facts; never passwords, contacts, account identifiers, or student numbers.")
                .build();
        return new StudentGradeToolSession(callback, calls);
    }

    public String visibleStudentNameForIntent(CurrentUser actor, AiCredentialReference credential, String intent) {
        credentials.verifyCurrent(credential);
        String name = findVisibleStudentName(actor, intent);
        credentials.verifyCurrent(credential);
        return name;
    }

    public Long visibleStudentIdForIntent(CurrentUser actor, AiCredentialReference credential, String intent) {
        credentials.verifyCurrent(credential);
        Long id = findVisibleStudentId(actor, intent);
        credentials.verifyCurrent(credential);
        return id;
    }

    public String visibleOptionNameForIntent(CurrentUser actor, AiCredentialReference credential, ScopeResource resource, String intent) {
        credentials.verifyCurrent(credential);
        String name = findVisibleOptionName(actor, resource, intent);
        credentials.verifyCurrent(credential);
        return name;
    }

    String execute(CurrentUser actor, AiCredentialReference credential, GradeOverviewQuery input) {
        Long termId = resolve(actor, ScopeResource.TERM, input.termName());
        Long classId = resolve(actor, ScopeResource.CLASS, input.className());
        Long courseId = resolve(actor, ScopeResource.COURSE, input.courseName());
        var raw = queries.overview(actor, termId, classId, courseId);
        String scope = "当前账户可见范围"
                + (termId == null ? "" : "，已限定学期")
                + (classId == null ? "" : "，已限定班级")
                + (courseId == null ? "" : "，已限定课程");
        var result = new AiGradeOverview(scope,
                integer(raw.get("recordCount")), integer(raw.get("studentCount")),
                decimal(raw.get("arithmeticAverage")), decimal(raw.get("weightedAverage")),
                decimal(raw.get("gpa")), decimal(raw.get("passRate")),
                buckets(raw.get("scoreDistribution")), courses(raw.get("courses")), terms(raw.get("terms")));
        try {
            return safety.validateAggregateOutput(JSON.writeValueAsString(result));
        } catch (JacksonException failure) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_TOOL_UNAVAILABLE", "查询结果暂时无法处理");
        }
    }

    String executeStudentGrades(CurrentUser actor, AiCredentialReference credential, StudentGradeQuery input) {
        Map<String, Object> result = studentGradeData(actor, credential, input);
        try {
            return safety.validateAggregateOutput(JSON.writeValueAsString(result));
        } catch (JacksonException failure) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_TOOL_UNAVAILABLE", "查询结果暂时无法处理");
        }
    }

    public Map<String, Object> studentGradesForIntent(CurrentUser actor, AiCredentialReference credential, String intent) {
        credentials.verifyCurrent(credential);
        String studentName = findVisibleStudentName(actor, intent);
        if (studentName == null) return null;
        String termName = findVisibleOptionName(actor, ScopeResource.TERM, intent);
        String className = findVisibleOptionName(actor, ScopeResource.CLASS, intent);
        String courseName = findVisibleOptionName(actor, ScopeResource.COURSE, intent);
        Map<String, Object> result = studentGradeData(actor, credential,
                new StudentGradeQuery(studentName, className, termName, courseName));
        credentials.verifyCurrent(credential);
        return result;
    }

    private Map<String, Object> studentGradeData(CurrentUser actor, AiCredentialReference credential, StudentGradeQuery input) {
        Long termId = resolve(actor, ScopeResource.TERM, input.termName());
        Long classId = resolve(actor, ScopeResource.CLASS, input.className());
        Long courseId = resolve(actor, ScopeResource.COURSE, input.courseName());
        String requestedName = input.studentName() == null ? "" : input.studentName().strip();
        Map<String, Object> student = resolveStudent(actor, classId, requestedName);
        var detail = queries.studentDetail(actor, Long.valueOf(student.get("id").toString()), termId, courseId);
        var records = maps(detail.get("records"));
        if (records.size() > 50) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "该学生的成绩记录过多，请按学期或课程筛选");
        }
        List<Map<String, Object>> gradeRows = records.stream().map(row -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("courseName", string(row.get("course_name")));
            entry.put("termName", string(row.get("term_name")));
            entry.put("credits", decimal(row.get("credits_snapshot")));
            entry.put("assessmentType", string(row.get("assessment_type")));
            entry.put("score", decimal(row.get("score_value")));
            entry.put("gradePoint", decimal(row.get("grade_point")));
            return entry;
        }).toList();
        var result = new LinkedHashMap<String, Object>();
        result.put("studentName", string(student.get("full_name")));
        result.put("className", string(student.get("class_name")));
        result.put("recordCount", records.size());
        result.put("records", gradeRows);
        return result;
    }

    private String findVisibleStudentName(CurrentUser actor, String intent) {
        return longestUnique(visibleStudentMatches(actor, intent));
    }

    private Long findVisibleStudentId(CurrentUser actor, String intent) {
        Map<String, String> matches = visibleStudentMatches(actor, intent);
        String longest = longestUnique(matches);
        if (longest == null) return null;
        return matches.entrySet().stream().filter(entry -> entry.getValue().equals(longest))
                .map(entry -> Long.valueOf(entry.getKey())).findFirst().orElse(null);
    }

    private Map<String, String> visibleStudentMatches(CurrentUser actor, String intent) {
        var first = queries.students(actor, null, null, 1, 100);
        int pages = (int) Math.min(10, Math.max(1, (total(first) + 99) / 100));
        Map<String, String> matches = new LinkedHashMap<>();
        for (int page = 1; page <= pages; page++) {
            var current = page == 1 ? first : queries.students(actor, null, null, page, 100);
            for (var item : maps(current.get("items"))) {
                String name = string(item.get("full_name"));
                if (name != null && !name.isBlank() && containsFullName(intent, name)) {
                    matches.put(string(item.get("id")), name);
                }
            }
        }
        return matches;
    }

    private static boolean containsFullName(String intent, String name) {
        int start = 0;
        while (true) {
            int index = intent.indexOf(name, start);
            if (index < 0) return false;
            int end = index + name.length();
            boolean beforeBoundary = index == 0 || !asciiAlphanumeric(intent.codePointBefore(index));
            boolean afterBoundary = end >= intent.length() || !asciiAlphanumeric(intent.codePointAt(end));
            if (beforeBoundary && afterBoundary) return true;
            start = index + 1;
        }
    }

    private static boolean asciiAlphanumeric(int codePoint) {
        return codePoint >= '0' && codePoint <= '9'
                || codePoint >= 'A' && codePoint <= 'Z'
                || codePoint >= 'a' && codePoint <= 'z';
    }

    private String findVisibleOptionName(CurrentUser actor, ScopeResource resource, String intent) {
        var first = queries.options(actor, resource, null, 1, 100);
        int pages = (int) Math.min(10, Math.max(1, (total(first) + 99) / 100));
        Map<String, String> matches = new LinkedHashMap<>();
        for (int page = 1; page <= pages; page++) {
            var current = page == 1 ? first : queries.options(actor, resource, null, page, 100);
            for (var item : maps(current.get("items"))) {
                String name = string(item.get("name"));
                if (name != null && !name.isBlank() && containsFullName(intent, name)) {
                    matches.put(string(item.get("id")), name);
                }
            }
        }
        return longestUnique(matches);
    }

    private static long total(Map<String, Object> page) {
        return page.get("total") instanceof Number number ? number.longValue() : 0;
    }

    private static String longestUnique(Map<String, String> matches) {
        if (matches.isEmpty()) return null;
        String longest = matches.values().stream().max(Comparator.comparingInt(String::length)).orElse(null);
        long count = matches.values().stream().filter(value -> value.equals(longest)).count();
        return count == 1 ? longest : null;
    }

    private Map<String, Object> resolveStudent(CurrentUser actor, Long classId, String requestedName) {
        var page = "STUDENT".equals(actor.role())
                ? queries.students(actor, classId, null, 1, 100)
                : queries.students(actor, classId, requestedName, 1, 100);
        var items = maps(page.get("items"));
        if (requestedName.isBlank()) {
            if ("STUDENT".equals(actor.role()) && items.size() == 1) return items.getFirst();
            throw new ApiException(HttpStatus.BAD_REQUEST, "AI_TARGET_UNAVAILABLE", "请提供学生姓名");
        }
        var exact = items.stream().filter(item -> requestedName.equals(string(item.get("full_name")))).toList();
        if (exact.size() != 1) {
            throw new ApiException(HttpStatus.NOT_FOUND, "AI_TARGET_UNAVAILABLE", "目标不可用或不在当前授权范围");
        }
        return exact.getFirst();
    }

    private Long resolve(CurrentUser actor, ScopeResource resource, String requestedName) {
        if (requestedName == null || requestedName.isBlank()) return null;
        var options = queries.options(actor, resource, requestedName.strip(), 1, 100);
        @SuppressWarnings("unchecked")
        var items = (List<Map<String, Object>>) options.get("items");
        if (!(options.get("total") instanceof Number total) || total.intValue() != 1) {
            throw new ApiException(HttpStatus.NOT_FOUND, "AI_TARGET_UNAVAILABLE", "目标不可用或不在当前授权范围");
        }
        var exact = items.stream().filter(item -> requestedName.strip().equals(item.get("name"))).toList();
        if (exact.size() != 1) {
            throw new ApiException(HttpStatus.NOT_FOUND, "AI_TARGET_UNAVAILABLE", "目标不可用或不在当前授权范围");
        }
        return Long.valueOf(exact.getFirst().get("id").toString());
    }

    private static List<AiGradeOverview.ScoreBucket> buckets(Object value) {
        return maps(value).stream().map(item -> new AiGradeOverview.ScoreBucket(
                string(item.get("range")), integer(item.get("count")))).toList();
    }

    private static List<AiGradeOverview.CourseAggregate> courses(Object value) {
        var rows = maps(value);
        var aliases = new java.util.HashMap<String, String>();
        return rows.stream().map(item -> {
            String name = string(item.get("courseName"));
            String alias = aliases.computeIfAbsent(name, ignored -> "课程" + (aliases.size() + 1));
            return new AiGradeOverview.CourseAggregate(alias, decimal(item.get("averageScore")), integer(item.get("recordCount")));
        }).toList();
    }

    private static List<AiGradeOverview.TermAggregate> terms(Object value) {
        var rows = maps(value);
        var aliases = new java.util.HashMap<String, String>();
        return rows.stream().map(item -> {
            String name = string(item.get("termName"));
            String alias = aliases.computeIfAbsent(name, ignored -> "学期" + (aliases.size() + 1));
            return new AiGradeOverview.TermAggregate(alias, decimal(item.get("averageScore")), decimal(item.get("gpa")));
        }).toList();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> maps(Object value) {
        return value instanceof List<?> list ? (List<Map<String, Object>>) list : List.of();
    }
    private static String string(Object value) { return value == null ? null : value.toString(); }
    private static Integer integer(Object value) { return value instanceof Number number ? number.intValue() : null; }
    private static BigDecimal decimal(Object value) {
        if (value instanceof BigDecimal decimal) return decimal;
        return value instanceof Number number ? new BigDecimal(number.toString()) : null;
    }

    public record GradeOverviewQuery(String termName, String className, String courseName) { }
    public record ToolSession(ToolCallback callback, AtomicInteger callCount) {
        public boolean invoked() { return callCount.get() > 0; }
    }
    public record StudentGradeQuery(String studentName, String className, String termName, String courseName) { }
    public record StudentGradeToolSession(ToolCallback callback, AtomicInteger callCount) {
        public boolean invoked() { return callCount.get() > 0; }
    }
}
