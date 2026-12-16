package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.service.admin.TeachingAdminService;
import edu.stusystem.service.common.scope.ScopedQueryService;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
public class AiAdministrativeWriteTool {
    private static final Logger log = LoggerFactory.getLogger(AiAdministrativeWriteTool.class);
    private static final int PAGE_SIZE = 50;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final AiWriteDraftService drafts;
    private final AiCredentialBoundedExecutor credentials;
    private final ScopedQueryService queries;
    private final TeachingAdminService teaching;

    public AiAdministrativeWriteTool(AiWriteDraftService drafts, AiCredentialBoundedExecutor credentials,
            ScopedQueryService queries, TeachingAdminService teaching) {
        this.drafts = drafts;
        this.credentials = credentials;
        this.queries = queries;
        this.teaching = teaching;
    }

    public AiGradeWriteTool.ToolSession session(CurrentUser actor, AiCredentialReference credential,
            UUID conversationId, AtomicBoolean prepared) {
        return session(actor, credential, conversationId, prepared, new CopyOnWriteArrayList<>());
    }

    public AiGradeWriteTool.ToolSession session(CurrentUser actor, AiCredentialReference credential,
            UUID conversationId, AtomicBoolean prepared, List<UUID> draftIds) {
        if (actor == null || !"ADMIN".equals(actor.role())) return new AiGradeWriteTool.ToolSession(List.of(), draftIds);
        var callbacks = new ArrayList<ToolCallback>();
        callbacks.add(FunctionToolCallback.<AdminOptionsInput, String>builder("list_visible_admin_options", input -> {
            credentials.verifyCurrent(credential);
            try {
                if (input == null || input.resource() == null || input.keyword() == null || input.keyword().length() > 100) {
                    throw invalidInput();
                }
                String keyword = input.keyword().strip();
                if (keyword.isEmpty()) throw invalidInput();
                List<Map<String, Object>> items = switch (resource(input.resource())) {
                    case "students" -> studentOptions(actor, keyword);
                    case "accounts" -> accountOptions(actor, keyword, input.role());
                    case "departments" -> catalogOptions("departments", keyword);
                    case "classes" -> catalogOptions("classes", keyword);
                    case "courses" -> catalogOptions("courses", keyword);
                    default -> throw invalidInput();
                };
                credentials.verifyCurrent(credential);
                return safeJson(items);
            } catch (RuntimeException failure) {
                verifyOrRethrow(failure, credential);
                if (failure instanceof ApiException api && "AI_WRITE_INVALID_DRAFT".equals(api.code())) {
                    return "选项请求无效；resource 必须是 students、accounts、departments、classes 或 courses，keyword 不能为空且不超过 100 个字符。";
                }
                return "无法列出该选项；请稍后重试，或缩小、澄清名称。";
            }
        }).inputType(AdminOptionsInput.class)
                .description("List names only from the authenticated administrator's visible student, account, department, class, or course directory. resource must be one of students, accounts, departments, classes, courses. Never returns IDs, student numbers, usernames, emails, or phone numbers. For accounts provide an exact role.")
                .build());

        callbacks.add(FunctionToolCallback.<StudentCreateInput, String>builder("prepare_student_create", input -> prepare(
                actor, credential, conversationId, prepared, draftIds, "STUDENT_CREATE", () -> {
                    if (input == null) throw invalidInput();
                    var payload = new LinkedHashMap<String, Object>();
                    payload.put("fullName", required(input.fullName()));
                    payload.put("gender", gender(input.gender()));
                    payload.put("departmentId", optionId("departments", input.departmentName()));
                    payload.put("classId", optionId("classes", input.className()));
                    payload.put("major", required(input.major()));
                    return payload;
                })).inputType(StudentCreateInput.class)
                .description("Prepare one student profile only. Resolve the exact department and class names. The major is free text supplied by the user and does not need to match any catalog; do not refuse a draft because of the major's wording. Gender accepts 男/女/其他 or MALE/FEMALE/OTHER. Student number must be left for the administrator to enter in the draft card; never request or include a student number. Preparation does not create a profile.")
                .build());

        callbacks.add(FunctionToolCallback.<StudentUpdateInput, String>builder("prepare_student_update", input -> prepare(
                actor, credential, conversationId, prepared, draftIds, "STUDENT_UPDATE", () -> studentUpdatePayload(actor, input))
                ).inputType(StudentUpdateInput.class)
                .description("Prepare one existing student profile update by exact student and current class names. Update full name, gender, department, class, major, and optionally set updateStudentNumber=true when a student number change is requested. The administrator enters the new number in the draft card; never ask for or provide the number. Preparation does not update a profile.")
                .build());

        callbacks.add(FunctionToolCallback.<StudentDeleteInput, String>builder("prepare_student_delete", input -> prepare(
                actor, credential, conversationId, prepared, draftIds, "STUDENT_DELETE", () -> {
                    long studentId = resolveStudent(actor, input == null ? null : input.studentName(), input == null ? null : input.className());
                    return Map.of("studentId", Long.toString(studentId), "unbindAccount", true);
                })).inputType(StudentDeleteInput.class)
                .description("Prepare one student profile deletion by exact student name and class. If the profile is bound to a STUDENT account, the draft also unbinds that account and revokes its existing sessions; the account itself remains. The server rejects deletion if the profile has grades. Preparation does not delete the profile.")
                .build());

        callbacks.add(FunctionToolCallback.<AccountCreateInput, String>builder("prepare_account_create", input -> prepare(
                actor, credential, conversationId, prepared, draftIds, "ACCOUNT_CREATE", () -> {
                    if (input == null) throw invalidInput();
                    return Map.of("realName", required(input.realName()), "role", staffRole(input.role()),
                            "status", accountStatus(input.status()));
                })).inputType(AccountCreateInput.class)
                .description("Prepare a TEACHER or COUNSELOR staff account only. The administrator enters business number, username, contacts, and a temporary password in separate draft controls; none may be requested from or returned to the model. New accounts require a password change at first login. No ADMIN or STUDENT accounts can be created.")
                .build());

        callbacks.add(FunctionToolCallback.<AccountUpdateInput, String>builder("prepare_account_update", input -> prepare(
                actor, credential, conversationId, prepared, draftIds, "ACCOUNT_UPDATE", () -> {
                    if (input == null) throw invalidInput();
                    long accountId = resolveAccount(actor, input.accountName(), input.role());
                    var fields = new LinkedHashMap<String, Object>();
                    if (input.realName() != null && !input.realName().isBlank()) fields.put("realName", input.realName().strip());
                    if (input.status() != null && !input.status().isBlank()) fields.put("status", accountStatus(input.status()));
                    if (fields.isEmpty()) throw invalidInput();
                    return Map.of("accountId", Long.toString(accountId), "role", staffRole(input.role()), "fields", fields);
                })).inputType(AccountUpdateInput.class)
                .description("Prepare safe profile/contact or enabled-status changes for one exact TEACHER or COUNSELOR account name and role. Email and phone changes are entered separately by the administrator. Role, password, student binding, and login identifier changes are not available through AI.")
                .build());

        callbacks.add(FunctionToolCallback.<AccountDeleteInput, String>builder("prepare_account_delete", input -> prepare(
                actor, credential, conversationId, prepared, draftIds, "ACCOUNT_DELETE", () -> {
                    if (input == null) throw invalidInput();
                    String role = staffRole(input.role());
                    return Map.of("accountId", Long.toString(resolveAccount(actor, input.accountName(), role)), "role", role);
                })).inputType(AccountDeleteInput.class)
                .description("Prepare logical deletion for one exact TEACHER or COUNSELOR account name and role. The review shows grants that will be removed. ADMIN and STUDENT account deletion is unavailable through AI.")
                .build());

        callbacks.add(FunctionToolCallback.<ScopeReplaceInput, String>builder("prepare_course_scope_replace", input -> prepare(
                actor, credential, conversationId, prepared, draftIds, "COURSE_SCOPE_REPLACE", () -> {
                    if (input == null || input.courseNames() == null) throw invalidInput();
                    long accountId = resolveAccount(actor, input.accountName(), "TEACHER");
                    return Map.of("accountId", Long.toString(accountId), "role", "TEACHER",
                            "courseIds", resolveOptions("courses", input.courseNames()));
                })).inputType(ScopeReplaceInput.class)
                .description("Prepare a complete replacement of one exact TEACHER account's course grants using exact visible course names. The preview lists the full old and new sets; an empty list clears all grants. Preparation does not change authorization.")
                .build());

        callbacks.add(FunctionToolCallback.<ScopeReplaceInput, String>builder("prepare_class_scope_replace", input -> prepare(
                actor, credential, conversationId, prepared, draftIds, "CLASS_SCOPE_REPLACE", () -> {
                    if (input == null || input.classNames() == null) throw invalidInput();
                    String role = staffRole(input.role());
                    long accountId = resolveAccount(actor, input.accountName(), role);
                    return Map.of("accountId", Long.toString(accountId), "role", role,
                            "classIds", resolveOptions("classes", input.classNames()));
                })).inputType(ScopeReplaceInput.class)
                .description("Prepare a complete replacement of one exact TEACHER or COUNSELOR account's class grants using exact visible class names. The preview lists the full old and new sets; an empty list clears all grants. Preparation does not change authorization.")
                .build());

        return new AiGradeWriteTool.ToolSession(List.copyOf(callbacks), draftIds);
    }

    private String prepare(CurrentUser actor, AiCredentialReference credential, UUID conversationId,
            AtomicBoolean prepared, List<UUID> draftIds, String operation,
            java.util.function.Supplier<Map<String, Object>> payload) {
        credentials.verifyCurrent(credential);
        if (!prepared.compareAndSet(false, true)) return "本轮只允许准备一个单项变更草稿；不要尝试执行或批量修改。";
        try {
            Map<String, Object> result = drafts.prepare(actor, credential, conversationId, operation, payload.get());
            draftIds.add(UUID.fromString(result.get("draftId").toString()));
            credentials.verifyCurrent(credential);
            return "变更草稿已准备，尚未写入任何档案、账户或授权。请提醒管理员在应用内补充必需字段、检查预览并完成独立密码确认。";
        } catch (RuntimeException failure) {
            verifyOrRethrow(failure, credential);
            prepared.set(false);
            log.warn("AI administrative draft prepare failed for {} ({})", operation,
                    failure instanceof ApiException api ? api.code() : failure.getClass().getSimpleName());
            if (failure instanceof ApiException api) {
                if ("STUDENT_ACCOUNT_BOUND".equals(api.code())) {
                    return "无法准备该删除草稿：该学生档案仍绑定账户，需先显式解除学生账户绑定，再重新准备删除。";
                }
                if ("STUDENT_HAS_GRADES".equals(api.code())) {
                    return "无法准备该删除草稿：该学生档案已有成绩，按规则不能删除。";
                }
                if ("AI_WRITE_INVALID_DRAFT".equals(api.code())) {
                    return "无法准备该变更：有字段值无效。学生档案的院系和班级需使用当前可见的准确名称，性别可用男/女/其他，专业可按用户给出的内容填写；其他变更请核对提供的字段后重试。";
                }
                if ("AI_TARGET_UNAVAILABLE".equals(api.code())) {
                    return "无法准备该变更：目标不存在、不唯一或不在当前授权范围内；请核对可见的准确名称。";
                }
            }
            return "无法准备该变更。目标可能不唯一、不存在、受保护或内容无效；请使用准确的可见名称重新描述。";
        }
    }

    public Map<String, Object> prepareVisibleStudentDelete(CurrentUser actor, AiCredentialReference credential,
            UUID conversationId, String studentName) {
        credentials.verifyCurrent(credential);
        if (actor == null || !"ADMIN".equals(actor.role())) {
            return outcome(false, null, "仅管理员可以准备学生档案删除草稿。");
        }
        try {
            long studentId = resolveVisibleStudent(actor, required(studentName));
            Map<String, Object> result = drafts.prepare(actor, credential, conversationId, "STUDENT_DELETE",
                    Map.of("studentId", Long.toString(studentId), "unbindAccount", true));
            credentials.verifyCurrent(credential);
            return outcome(true, result.get("draftId"), null);
        } catch (RuntimeException failure) {
            if (failure instanceof ApiException api && ("INVALID_CREDENTIALS".equals(api.code())
                    || "AUTH_STATE_UNAVAILABLE".equals(api.code()))) throw api;
            credentials.verifyCurrent(credential);
            if (failure instanceof ApiException api) {
                if ("STUDENT_ACCOUNT_BOUND".equals(api.code())) {
                    return outcome(false, null, "该学生档案仍绑定账户，按规则不能删除。请先在学生管理页面显式解除学生账户绑定，再让助手准备删除草稿。");
                }
                if ("STUDENT_HAS_GRADES".equals(api.code())) {
                    return outcome(false, null, "该学生档案已有成绩，按规则不能删除。");
                }
                if ("AI_TARGET_UNAVAILABLE".equals(api.code())) {
                    return outcome(false, null, "在当前授权范围内未找到唯一对应的学生，请提供完整姓名和所在班级。");
                }
            }
            return outcome(false, null, "未能准备删除草稿，请稍后重试或提供完整姓名和所在班级。");
        }
    }

    private long resolveVisibleStudent(CurrentUser actor, String name) {
        var result = queries.students(actor, null, name, 1, PAGE_SIZE);
        List<Map<String, Object>> items = maps(result.get("items")).stream()
                .filter(row -> name.equals(row.get("full_name"))).toList();
        if (!(result.get("total") instanceof Number total) || total.longValue() > PAGE_SIZE || items.size() != 1) {
            throw unavailableTarget();
        }
        return Long.parseLong(items.getFirst().get("id").toString());
    }

    private static Map<String, Object> outcome(boolean prepared, Object draftId, String message) {
        var result = new LinkedHashMap<String, Object>();
        result.put("prepared", prepared);
        if (draftId != null) result.put("draftId", draftId);
        if (message != null) result.put("message", message);
        return result;
    }

    private static String resource(String value) {
        if (value == null) throw invalidInput();
        String key = value.strip().toLowerCase(java.util.Locale.ROOT)
                .replace("_", "").replace("-", "").replace(" ", "");
        return switch (key) {
            case "student", "students", "studentprofile", "studentprofiles", "学生", "学生档案" -> "students";
            case "account", "accounts", "账户", "账号" -> "accounts";
            case "department", "departments", "院系", "学院", "系" -> "departments";
            case "class", "classes", "班级" -> "classes";
            case "course", "courses", "课程" -> "courses";
            default -> throw invalidInput();
        };
    }

    private List<Map<String, Object>> studentOptions(CurrentUser actor, String keyword) {
        var result = queries.students(actor, null, keyword, 1, PAGE_SIZE);
        return maps(result.get("items")).stream().map(row -> {
            var option = new LinkedHashMap<String, Object>();
            option.put("name", row.get("full_name"));
            if (row.get("class_name") != null) option.put("class", row.get("class_name"));
            return Map.copyOf(option);
        }).toList();
    }

    private List<Map<String, Object>> accountOptions(CurrentUser actor, String keyword, String role) {
        String safeRole = staffRole(role);
        var page = teaching.accountPage(actor, keyword, safeRole, null, 1, PAGE_SIZE);
        return maps(page.get("items")).stream().filter(row -> safeRole.equals(row.get("role")))
                .map(row -> Map.<String, Object>of("name", row.get("real_name"), "role", row.get("role"))).toList();
    }

    private List<Map<String, Object>> catalogOptions(String kind, String keyword) {
        return teaching.list(kind).stream().filter(row -> row.get("name") != null
                        && row.get("name").toString().contains(keyword))
                .limit(PAGE_SIZE).map(row -> Map.<String, Object>of("name", row.get("name"))).toList();
    }

    private Map<String, Object> studentUpdatePayload(CurrentUser actor, StudentUpdateInput input) {
        if (input == null) throw invalidInput();
        long studentId = resolveStudent(actor, input.studentName(), input.currentClassName());
        var fields = new LinkedHashMap<String, Object>();
        if (input.fullName() != null && !input.fullName().isBlank()) fields.put("fullName", input.fullName().strip());
        if (input.gender() != null && !input.gender().isBlank()) fields.put("gender", gender(input.gender()));
        if (input.departmentName() != null && !input.departmentName().isBlank()) {
            fields.put("departmentId", optionId("departments", input.departmentName()));
        }
        if (input.newClassName() != null && !input.newClassName().isBlank()) {
            fields.put("classId", optionId("classes", input.newClassName()));
        }
        if (input.major() != null && !input.major().isBlank()) fields.put("major", input.major().strip());
        if (input.updateStudentNumber()) fields.put("requiresStudentNo", true);
        if (fields.isEmpty()) throw invalidInput();
        return Map.of("studentId", Long.toString(studentId), "fields", fields);
    }

    private long resolveStudent(CurrentUser actor, String name, String className) {
        long classId = Long.parseLong(optionId("classes", className));
        var result = queries.students(actor, classId, required(name), 1, PAGE_SIZE);
        List<Map<String, Object>> items = maps(result.get("items")).stream()
                .filter(row -> name.strip().equals(row.get("full_name"))).toList();
        if (!(result.get("total") instanceof Number total) || total.longValue() > PAGE_SIZE || items.size() != 1) throw unavailableTarget();
        return Long.parseLong(items.getFirst().get("id").toString());
    }

    private long resolveAccount(CurrentUser actor, String name, String role) {
        String safeRole = staffRole(role);
        String exactName = required(name);
        var result = teaching.accountPage(actor, exactName, safeRole, null, 1, PAGE_SIZE);
        List<Map<String, Object>> items = maps(result.get("items")).stream()
                .filter(row -> exactName.equals(row.get("real_name")) && safeRole.equals(row.get("role"))).toList();
        if (!(result.get("total") instanceof Number total) || total.longValue() > PAGE_SIZE || items.size() != 1) throw unavailableTarget();
        return Long.parseLong(items.getFirst().get("id").toString());
    }

    private String optionId(String kind, String name) {
        String exactName = required(name);
        List<Map<String, Object>> matches = teaching.list(kind).stream()
                .filter(row -> exactName.equals(row.get("name"))).toList();
        if (matches.size() != 1) throw unavailableTarget();
        return matches.getFirst().get("id").toString();
    }

    private List<String> resolveOptions(String kind, List<String> names) {
        if (names.size() > 100 || names.stream().anyMatch(name -> name == null || name.isBlank())) throw invalidInput();
        return names.stream().map(name -> optionId(kind, name)).distinct().toList();
    }

    private static String required(String value) {
        if (value == null || value.isBlank() || value.length() > 120) throw invalidInput();
        return value.strip();
    }

    private static String gender(String value) {
        if (value == null || value.isBlank()) return null;
        return switch (value.strip().toUpperCase(java.util.Locale.ROOT)) {
            case "MALE", "M", "男", "男性" -> "MALE";
            case "FEMALE", "F", "女", "女性" -> "FEMALE";
            case "OTHER", "O", "其他", "未知" -> "OTHER";
            default -> throw invalidInput();
        };
    }

    private static String staffRole(String value) {
        if (value == null || !List.of("TEACHER", "COUNSELOR").contains(value)) throw invalidInput();
        return value;
    }

    private static String accountStatus(String value) {
        if (value == null || value.isBlank()) return "ACTIVE";
        if (!List.of("ACTIVE", "DISABLED").contains(value)) throw invalidInput();
        return value;
    }

    private static String safeJson(List<Map<String, Object>> items) {
        try { return JSON.writeValueAsString(Map.of("items", items)); }
        catch (JacksonException failure) { throw invalidInput(); }
    }

    private void verifyOrRethrow(RuntimeException failure, AiCredentialReference credential) {
        if (failure instanceof ApiException api && ("INVALID_CREDENTIALS".equals(api.code())
                || "AUTH_STATE_UNAVAILABLE".equals(api.code()))) throw api;
        credentials.verifyCurrent(credential);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> maps(Object value) {
        return value instanceof List<?> list ? (List<Map<String, Object>>) list : List.of();
    }

    private static ApiException invalidInput() {
        return new ApiException(HttpStatus.BAD_REQUEST, "AI_WRITE_INVALID_DRAFT", "变更目标或内容无效");
    }

    private static ApiException unavailableTarget() {
        return new ApiException(HttpStatus.NOT_FOUND, "AI_TARGET_UNAVAILABLE", "目标不可用或不在当前授权范围");
    }

    public record AdminOptionsInput(String resource, String keyword, String role) { }
    public record StudentCreateInput(String fullName, String gender, String departmentName, String className, String major) { }
    public record StudentUpdateInput(String studentName, String currentClassName, String fullName, String gender,
            String departmentName, String newClassName, String major, boolean updateStudentNumber) { }
    public record StudentDeleteInput(String studentName, String className) { }
    public record AccountCreateInput(String realName, String role, String status) { }
    public record AccountUpdateInput(String accountName, String role, String realName, String status) { }
    public record AccountDeleteInput(String accountName, String role) { }
    public record ScopeReplaceInput(String accountName, String role, List<String> courseNames, List<String> classNames) { }
}
