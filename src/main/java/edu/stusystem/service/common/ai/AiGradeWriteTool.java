package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.service.common.scope.ScopedQueryService;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class AiGradeWriteTool {
    private static final int OPTION_PAGE_SIZE = 50;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final AiWriteDraftService drafts;
    private final AiCredentialBoundedExecutor credentials;
    private final ScopedQueryService queries;
    private final AiMessageSafetyGuard safety;

    public AiGradeWriteTool(AiWriteDraftService drafts, AiCredentialBoundedExecutor credentials,
                            ScopedQueryService queries, AiMessageSafetyGuard safety) {
        this.drafts = drafts;
        this.credentials = credentials;
        this.queries = queries;
        this.safety = safety;
    }

    public ToolSession session(CurrentUser actor, AiCredentialReference credential, UUID conversationId) {
        return session(actor, credential, conversationId, new AtomicBoolean());
    }

    public ToolSession session(CurrentUser actor, AiCredentialReference credential, UUID conversationId,
            AtomicBoolean prepared) {
        return session(actor, credential, conversationId, prepared, new CopyOnWriteArrayList<>());
    }

    public ToolSession session(CurrentUser actor, AiCredentialReference credential, UUID conversationId,
            AtomicBoolean prepared, List<UUID> draftIds) {
        if (actor == null || !List.of("ADMIN", "TEACHER").contains(actor.role())) {
            return new ToolSession(List.of(), draftIds);
        }
        var callbacks = new ArrayList<ToolCallback>();
        callbacks.add(FunctionToolCallback.<VisibleOptionsInput, String>builder("list_visible_options", input -> {
                    credentials.verifyCurrent(credential);
                    try {
                        ScopeResource resource = resource(input == null ? null : input.resource());
                        String keyword = input == null ? null : input.keyword();
                        int page = input == null || input.page() == null ? 1 : input.page();
                        int pageSize = input == null || input.pageSize() == null ? OPTION_PAGE_SIZE : input.pageSize();
                        if (page < 1 || page > 20 || pageSize < 1 || pageSize > OPTION_PAGE_SIZE
                                || (keyword != null && keyword.length() > 100)) throw invalidOptions();
                        Map<String, Object> result = queries.options(actor, resource, keyword, page, pageSize);
                        List<Map<String, Object>> source = maps(result.get("items"));
                        var safeNames = source.stream().map(row -> Map.<String, Object>of("name", row.get("name"))).toList();
                        String json = JSON.writeValueAsString(Map.of("items", safeNames,
                                "hasMore", ((Number) result.get("total")).longValue() > (long) page * pageSize,
                                "page", page, "pageSize", pageSize));
                        credentials.verifyCurrent(credential);
                        return safety.validateOutput(json);
                    } catch (JacksonException failure) {
                        credentials.verifyCurrent(credential);
                        return "选项暂时无法处理，请稍后重试。";
                    } catch (RuntimeException failure) {
                        verifyOrRethrow(credentials, credential, failure);
                        if (failure instanceof ApiException api && "AI_WRITE_INVALID_DRAFT".equals(api.code())) {
                            return "选项请求无效；resource 必须是 STUDENT、CLASS、COURSE 或 TERM，keyword 不能超过 100 个字符。";
                        }
                        return "无法列出该选项；它可能不在当前授权范围内。请缩小或澄清目标。";
                    }
                }).inputType(VisibleOptionsInput.class)
                .description("List only visible names for students, classes, courses, or terms. resource must be one of STUDENT, CLASS, COURSE, TERM (case-insensitive; singular/plural and Chinese aliases accepted). Never returns IDs or student numbers. Use these names as exact targets for grade draft preparation.")
                .build());
        callbacks.add(FunctionToolCallback.<GradeCreateInput, String>builder("prepare_grade_create", input -> {
                    return prepare(actor, credential, conversationId, prepared, draftIds, "GRADE_CREATE",
                            () -> createPayload(actor, input));
                }).inputType(GradeCreateInput.class)
                .description("Prepare one grade creation using exact visible student, optional class, course, and term names. assessmentType must be EXAM (考试) or ASSESSMENT (考查); Chinese and English values are accepted. The server resolves stable IDs inside the current scope. This creates a reviewable draft only; it never writes the grade or confirms it.")
                .build());
        callbacks.add(FunctionToolCallback.<GradeUpdateInput, String>builder("prepare_grade_update", input -> {
                    return prepare(actor, credential, conversationId, prepared, draftIds, "GRADE_UPDATE",
                            () -> updatePayload(actor, input));
                }).inputType(GradeUpdateInput.class)
                .description("Prepare one grade update using exact visible names for the existing grade and optional exact visible destination names. The server resolves the current grade ID and version. It checks both current and destination teacher scopes. assessmentType must be EXAM (考试) or ASSESSMENT (考查); Chinese and English values are accepted. This creates a draft only and cannot execute it.")
                .build());
        callbacks.add(FunctionToolCallback.<GradeDeleteInput, String>builder("prepare_grade_delete", input -> {
                    return prepare(actor, credential, conversationId, prepared, draftIds, "GRADE_DELETE",
                            () -> deletePayload(actor, input));
                }).inputType(GradeDeleteInput.class)
                .description("Prepare one grade deletion using exact visible student, class, course, and term names. The server resolves the current grade ID and version. This creates a draft only and cannot execute it.")
                .build());
        return new ToolSession(List.copyOf(callbacks), draftIds);
    }

    private String prepare(CurrentUser actor, AiCredentialReference credential, UUID conversationId,
            AtomicBoolean prepared, List<UUID> draftIds, String operation,
            java.util.function.Supplier<Map<String, Object>> resolve) {
        credentials.verifyCurrent(credential);
        if (!prepared.compareAndSet(false, true)) return "本轮只允许准备一个单条成绩草稿；不要尝试执行或批量修改。";
        try {
            Map<String, Object> payload = resolve.get();
            Map<String, Object> result = drafts.prepare(actor, credential, conversationId, operation, payload);
            UUID draftId = UUID.fromString(result.get("draftId").toString());
            draftIds.add(draftId);
            credentials.verifyCurrent(credential);
            return "变更草稿已准备，尚未写入任何成绩。请提醒用户检查应用内预览并完成独立密码确认。";
        } catch (RuntimeException failure) {
            verifyOrRethrow(credentials, credential, failure);
            prepared.set(false);
            if (failure instanceof ApiException api) {
                if ("AI_WRITE_INVALID_DRAFT".equals(api.code())) {
                    return "无法准备该变更：提供的字段值无效；考核方式只能为 EXAM（考试）或 ASSESSMENT（考查），成绩需在 0 到 100 之间，学分需为非负数。";
                }
                if ("AI_TARGET_UNAVAILABLE".equals(api.code())) {
                    return "无法准备该变更：目标不存在、不唯一或不在当前授权范围，请核对准确的可见名称。";
                }
            }
            return "无法准备该变更。目标可能不唯一、不在当前授权范围内，或数据版本已变化；请向用户询问准确的可见名称。";
        }
    }

    private Map<String, Object> createPayload(CurrentUser actor, GradeCreateInput input) {
        if (input == null) throw invalidOptions();
        long studentId = resolveStudent(actor, input.studentName(), input.className());
        long courseId = resolveOption(actor, ScopeResource.COURSE, input.courseName());
        long termId = resolveOption(actor, ScopeResource.TERM, input.termName());
        var values = new LinkedHashMap<String, Object>();
        values.put("studentId", Long.toString(studentId));
        values.put("courseId", Long.toString(courseId));
        values.put("termId", Long.toString(termId));
        values.put("score", input.score());
        values.put("assessmentType", input.assessmentType());
        if (input.credits() != null && !input.credits().isBlank()) values.put("credits", input.credits());
        return values;
    }

    private Map<String, Object> updatePayload(CurrentUser actor, GradeUpdateInput input) {
        if (input == null) throw invalidOptions();
        long studentId = resolveStudent(actor, input.studentName(), input.className());
        long courseId = resolveOption(actor, ScopeResource.COURSE, input.courseName());
        long termId = resolveOption(actor, ScopeResource.TERM, input.termName());
        Map<String, Object> existing = resolveGrade(actor, studentId, courseId, termId);
        var fields = new LinkedHashMap<String, Object>();
        fields.put("version", existing.get("version").toString());
        if (input.newStudentName() != null && !input.newStudentName().isBlank()) {
            fields.put("studentId", Long.toString(resolveStudent(actor, input.newStudentName(), input.newClassName())));
        }
        if (input.newCourseName() != null && !input.newCourseName().isBlank()) {
            fields.put("courseId", Long.toString(resolveOption(actor, ScopeResource.COURSE, input.newCourseName())));
        }
        if (input.newTermName() != null && !input.newTermName().isBlank()) {
            fields.put("termId", Long.toString(resolveOption(actor, ScopeResource.TERM, input.newTermName())));
        }
        if (input.score() != null && !input.score().isBlank()) fields.put("score", input.score());
        if (input.assessmentType() != null && !input.assessmentType().isBlank()) fields.put("assessmentType", input.assessmentType());
        if (input.credits() != null && !input.credits().isBlank()) fields.put("credits", input.credits());
        if (fields.size() == 1) throw invalidOptions();
        var payload = new LinkedHashMap<String, Object>();
        payload.put("gradeId", existing.get("id").toString());
        payload.putAll(fields);
        return payload;
    }

    public Map<String, Object> prepareUpdateForIntent(CurrentUser actor, AiCredentialReference credential,
            UUID conversationId, String studentName, String courseName, String termName, String newTermName, String score) {
        if (actor == null || !List.of("ADMIN", "TEACHER").contains(actor.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "AI_OPERATION_DENIED", "当前角色无权修改成绩");
        }
        credentials.verifyCurrent(credential);
        boolean changeScore = score != null && !score.isBlank();
        boolean changeTerm = newTermName != null && !newTermName.isBlank();
        if (!changeScore && !changeTerm) throw invalidOptions();
        long studentId = resolveStudent(actor, studentName, null);
        long courseId = resolveOption(actor, ScopeResource.COURSE, courseName);
        Long termId = termName == null || termName.isBlank() ? null : resolveOption(actor, ScopeResource.TERM, termName);
        Map<String, Object> existing = resolveGrade(actor, studentId, courseId, termId);
        var payload = new LinkedHashMap<String, Object>();
        payload.put("gradeId", existing.get("id").toString());
        payload.put("version", existing.get("version").toString());
        if (changeScore) payload.put("score", score);
        if (changeTerm) payload.put("termId", Long.toString(resolveOption(actor, ScopeResource.TERM, newTermName)));
        Map<String, Object> result = drafts.prepare(actor, credential, conversationId, "GRADE_UPDATE", payload);
        credentials.verifyCurrent(credential);
        return result;
    }

    private Map<String, Object> deletePayload(CurrentUser actor, GradeDeleteInput input) {
        if (input == null) throw invalidOptions();
        long studentId = resolveStudent(actor, input.studentName(), input.className());
        long courseId = resolveOption(actor, ScopeResource.COURSE, input.courseName());
        long termId = resolveOption(actor, ScopeResource.TERM, input.termName());
        Map<String, Object> existing = resolveGrade(actor, studentId, courseId, termId);
        return Map.of("gradeId", existing.get("id").toString(), "version", existing.get("version").toString());
    }

    private long resolveStudent(CurrentUser actor, String studentName, String className) {
        if (studentName == null || studentName.isBlank()) throw unavailableTarget();
        Long classId = className == null || className.isBlank() ? null
                : resolveOption(actor, ScopeResource.CLASS, className);
        Map<String, Object> result = queries.students(actor, classId, studentName.strip(), 1, OPTION_PAGE_SIZE);
        List<Map<String, Object>> items = maps(result.get("items"));
        var exact = items.stream().filter(item -> studentName.strip().equals(item.get("full_name"))).toList();
        if (!(result.get("total") instanceof Number total) || total.longValue() != 1 || exact.size() != 1) {
            throw unavailableTarget();
        }
        return Long.parseLong(exact.getFirst().get("id").toString());
    }

    private long resolveOption(CurrentUser actor, ScopeResource resource, String name) {
        if (name == null || name.isBlank()) throw unavailableTarget();
        Map<String, Object> result = queries.options(actor, resource, name.strip(), 1, OPTION_PAGE_SIZE);
        List<Map<String, Object>> items = maps(result.get("items"));
        var exact = items.stream().filter(item -> name.strip().equals(item.get("name"))).toList();
        if (!(result.get("total") instanceof Number total) || total.longValue() != 1 || exact.size() != 1) {
            throw unavailableTarget();
        }
        return Long.parseLong(exact.getFirst().get("id").toString());
    }

    private Map<String, Object> resolveGrade(CurrentUser actor, long studentId, long courseId, Long termId) {
        Map<String, Object> page = queries.grades(actor, studentId, termId, null, courseId, 1, 2);
        List<Map<String, Object>> items = maps(page.get("items"));
        if (!(page.get("total") instanceof Number total) || total.longValue() != 1 || items.size() != 1) {
            throw unavailableTarget();
        }
        return items.getFirst();
    }

    private static ScopeResource resource(String resource) {
        if (resource == null) throw invalidOptions();
        String key = resource.strip().toLowerCase(java.util.Locale.ROOT)
                .replace("_", "").replace("-", "").replace(" ", "");
        return switch (key) {
            case "student", "students", "学生", "学生档案" -> ScopeResource.STUDENT;
            case "class", "classes", "班级" -> ScopeResource.CLASS;
            case "course", "courses", "课程" -> ScopeResource.COURSE;
            case "term", "terms", "学期" -> ScopeResource.TERM;
            default -> throw invalidOptions();
        };
    }

    private static void verifyOrRethrow(AiCredentialBoundedExecutor credentials, AiCredentialReference credential,
            RuntimeException failure) {
        if (failure instanceof ApiException api && ("INVALID_CREDENTIALS".equals(api.code())
                || "AUTH_STATE_UNAVAILABLE".equals(api.code()))) throw api;
        credentials.verifyCurrent(credential);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> maps(Object value) {
        return value instanceof List<?> list ? (List<Map<String, Object>>) list : List.of();
    }

    private static ApiException unavailableTarget() {
        return new ApiException(HttpStatus.NOT_FOUND, "AI_TARGET_UNAVAILABLE", "目标不可用或不在当前授权范围");
    }

    private static ApiException invalidOptions() {
        return new ApiException(HttpStatus.BAD_REQUEST, "AI_WRITE_INVALID_DRAFT", "变更目标或内容无效");
    }

    public record VisibleOptionsInput(String resource, String keyword, Integer page, Integer pageSize) { }
    public record GradeCreateInput(String studentName, String className, String courseName, String termName,
            String score, String assessmentType, String credits) { }
    public record GradeUpdateInput(String studentName, String className, String courseName, String termName,
            String newStudentName, String newClassName, String newCourseName, String newTermName,
            String score, String assessmentType, String credits) { }
    public record GradeDeleteInput(String studentName, String className, String courseName, String termName) { }
    public record ToolSession(List<ToolCallback> callbacks, List<UUID> draftIds) { }
}
