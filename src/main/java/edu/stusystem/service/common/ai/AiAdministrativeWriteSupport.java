package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiWriteDraft;
import edu.stusystem.service.admin.DomainCreateService;
import edu.stusystem.service.admin.StudentService;
import edu.stusystem.service.admin.TeachingAdminService;
import edu.stusystem.service.common.identity.IdentityService;
import edu.stusystem.service.common.scope.ScopedQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class AiAdministrativeWriteSupport {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final StudentService students;
    private final DomainCreateService creates;
    private final TeachingAdminService teaching;
    private final IdentityService identity;
    private final ScopedQueryService queries;

    public AiAdministrativeWriteSupport(StudentService students, DomainCreateService creates,
            TeachingAdminService teaching, IdentityService identity, ScopedQueryService queries) {
        this.students = students;
        this.creates = creates;
        this.teaching = teaching;
        this.identity = identity;
        this.queries = queries;
    }

    public AiWriteDraftSupport.PreparedChange prepare(CurrentUser actor, String operation, Map<String, ?> supplied) {
        requireAdmin(actor);
        Map<String, Object> payload = normalize(operation, supplied);
        List<String> required = requiredInputs(operation, payload);
        Map<String, Object> preview = preview(actor, operation, payload, required);
        String canonical = write(payload);
        String previewJson = write(preview);
        return new AiWriteDraftSupport.PreparedChange(operation, canonical, previewJson, digest(canonical, previewJson));
    }

    public AiWriteDraftSupport.PreparedChange completeDetails(CurrentUser actor, String operation,
            Map<String, ?> currentPayload, Map<String, ?> details) {
        requireAdmin(actor);
        Map<String, Object> merged = new LinkedHashMap<>(currentPayload);
        merged.remove("operation");
        Map<String, Object> normalizedDetails = normalizeDetails(operation, details);
        mergeDetails(operation, merged, normalizedDetails);
        return prepare(actor, operation, merged);
    }

    public Map<String, Object> revalidate(CurrentUser actor, AiWriteDraft draft) {
        Map<String, Object> payload = read(draft.canonicalPayload());
        payload.remove("operation");
        AiWriteDraftSupport.PreparedChange current;
        try {
            current = prepare(actor, draft.operation(), payload);
        } catch (org.springframework.dao.EmptyResultDataAccessException missingTarget) {
            throw unavailableTarget();
        }
        if (!draft.digest().equals(current.digest()) || !draft.previewPayload().equals(current.previewPayload())) {
            throw staleDraft();
        }
        return read(current.previewPayload());
    }

    public void lockExecutionTarget(CurrentUser actor, AiWriteDraft draft) {
        requireAdmin(actor);
        Map<String, Object> payload = read(draft.canonicalPayload());
        try {
            switch (draft.operation()) {
                case "STUDENT_UPDATE", "STUDENT_DELETE" -> students.lockAiDraftTarget(actor, id(payload, "studentId"));
                case "ACCOUNT_UPDATE" -> identity.lockAiDraftTarget(actor, id(payload, "accountId"),
                        map(payload.get("fields")).containsKey("status"));
                case "ACCOUNT_DELETE" -> identity.lockAiDraftTarget(actor, id(payload, "accountId"), true);
                case "COURSE_SCOPE_REPLACE", "CLASS_SCOPE_REPLACE" ->
                        identity.lockAiDraftTarget(actor, id(payload, "accountId"), false);
                default -> { }
            }
        } catch (org.springframework.dao.EmptyResultDataAccessException missingTarget) {
            throw unavailableTarget();
        } catch (ApiException missingAccount) {
            if ("ACCOUNT_NOT_FOUND".equals(missingAccount.code())) throw unavailableTarget();
            throw missingAccount;
        }
    }

    public Map<String, Object> execute(CurrentUser actor, AiWriteDraft draft, String temporaryPassword) {
        requireAdmin(actor);
        Map<String, Object> payload = read(draft.canonicalPayload());
        payload.remove("operation");
        if (!requiredInputs(draft.operation(), payload).isEmpty()) throw invalidPayload();
        return switch (draft.operation()) {
            case "STUDENT_CREATE" -> {
                yield creates.create(actor, "students", profileFields(payload));
            }
            case "STUDENT_UPDATE" -> {
                Map<String, Object> fields = new LinkedHashMap<>(map(payload.get("fields")));
                fields.remove("requiresStudentNo");
                yield students.updateStudent(actor, id(payload, "studentId"), fields);
            }
            case "STUDENT_DELETE" -> {
                long studentId = id(payload, "studentId");
                if (Boolean.TRUE.equals(payload.get("unbindAccount"))) {
                    Map<String, Object> profile = students.aiSnapshot(actor, studentId);
                    if (Boolean.TRUE.equals(profile.get("accountBound"))) {
                        students.bindStudentAccount(actor, studentId, java.util.Collections.singletonMap("accountId", null));
                    }
                }
                yield students.deleteStudent(actor, studentId);
            }
            case "ACCOUNT_CREATE" -> {
                if (temporaryPassword == null || temporaryPassword.isBlank()) throw invalidPayload();
                Map<String, Object> account = new LinkedHashMap<>(payload);
                account.remove("operation");
                account.put("password", temporaryPassword);
                creates.createTemporaryAccount(actor, account);
                yield Map.of("created", true, "mustChangePassword", true);
            }
            case "ACCOUNT_UPDATE" -> updateAccount(actor, payload);
            case "ACCOUNT_DELETE" -> identity.deleteAdminAccount(actor, id(payload, "accountId"));
            case "COURSE_SCOPE_REPLACE" -> teaching.replaceCourseScope(actor, id(payload, "accountId"), ids(payload.get("courseIds")));
            case "CLASS_SCOPE_REPLACE" -> teaching.replaceClassScope(actor, id(payload, "accountId"), ids(payload.get("classIds")));
            default -> throw unsupportedOperation();
        };
    }

    public static boolean supports(String operation) {
        return operation != null && Set.of("STUDENT_CREATE", "STUDENT_UPDATE", "STUDENT_DELETE",
                "ACCOUNT_CREATE", "ACCOUNT_UPDATE", "ACCOUNT_DELETE",
                "COURSE_SCOPE_REPLACE", "CLASS_SCOPE_REPLACE").contains(operation);
    }

    private Map<String, Object> preview(CurrentUser actor, String operation, Map<String, Object> payload,
            List<String> required) {
        if (!required.isEmpty()) return incompletePreview(actor, operation, payload, required);
        return switch (operation) {
            case "STUDENT_CREATE" -> studentCreatePreview(actor, payload);
            case "STUDENT_UPDATE" -> studentUpdatePreview(actor, payload);
            case "STUDENT_DELETE" -> studentDeletePreview(actor, payload);
            case "ACCOUNT_CREATE" -> accountCreatePreview(payload);
            case "ACCOUNT_UPDATE" -> accountUpdatePreview(actor, payload);
            case "ACCOUNT_DELETE" -> accountDeletePreview(actor, payload);
            case "COURSE_SCOPE_REPLACE", "CLASS_SCOPE_REPLACE" -> scopePreview(actor, operation, payload);
            default -> throw unsupportedOperation();
        };
    }

    private Map<String, Object> studentCreatePreview(CurrentUser actor, Map<String, Object> payload) {
        Map<String, Object> after = students.aiPreviewCreate(actor, profileFields(payload));
        return studentPreview(actor, Map.of(), after);
    }

    private Map<String, Object> studentUpdatePreview(CurrentUser actor, Map<String, Object> payload) {
        long studentId = id(payload, "studentId");
        Map<String, Object> before = students.aiSnapshot(actor, studentId);
        Map<String, Object> fields = new LinkedHashMap<>(map(payload.get("fields")));
        fields.remove("requiresStudentNo");
        Map<String, Object> after = students.aiPreviewUpdate(actor, studentId, fields);
        return studentPreview(actor, before, after);
    }

    private Map<String, Object> studentDeletePreview(CurrentUser actor, Map<String, Object> payload) {
        boolean unbindAccount = Boolean.TRUE.equals(payload.get("unbindAccount"));
        Map<String, Object> before = students.aiPreviewDelete(actor, id(payload, "studentId"), unbindAccount);
        var result = studentPreview(actor, before, Map.of());
        result.put("operation", "STUDENT_DELETE");
        if (unbindAccount && Boolean.TRUE.equals(before.get("accountBound"))) {
            result.put("unbindAccount", true);
        }
        return result;
    }

    private Map<String, Object> studentPreview(CurrentUser actor, Map<String, Object> before, Map<String, Object> after) {
        var result = new LinkedHashMap<String, Object>();
        result.put("targetBefore", before.isEmpty() ? Map.of() : studentTarget(actor, before));
        result.put("targetAfter", after.isEmpty() ? Map.of() : studentTarget(actor, after));
        result.put("before", visibleStudentFields(actor, before));
        result.put("after", visibleStudentFields(actor, after));
        result.put("derivedEffects", List.of("学生人数统计将在确认后重新计算"));
        return result;
    }

    private Map<String, Object> studentTarget(CurrentUser actor, Map<String, Object> profile) {
        var result = new LinkedHashMap<String, Object>();
        result.put("student", Map.of("name", profile.get("fullName")));
        result.put("class", Map.of("name", teaching.aiCatalogItem(actor, "classes", id(profile, "classId")).get("name")));
        result.put("department", Map.of("name", teaching.aiCatalogItem(actor, "departments", id(profile, "departmentId")).get("name")));
        return result;
    }

    private Map<String, Object> visibleStudentFields(CurrentUser actor, Map<String, Object> profile) {
        if (profile.isEmpty()) return Map.of();
        var fields = new LinkedHashMap<String, Object>();
        for (String key : List.of("studentNo", "fullName", "gender", "major")) if (profile.containsKey(key)) fields.put(key, profile.get(key));
        if (profile.containsKey("departmentId")) fields.put("departmentName",
                teaching.aiCatalogItem(actor, "departments", id(profile, "departmentId")).get("name"));
        if (profile.containsKey("classId")) fields.put("className",
                teaching.aiCatalogItem(actor, "classes", id(profile, "classId")).get("name"));
        if (profile.containsKey("accountBound")) fields.put("accountBound", profile.get("accountBound"));
        return fields;
    }

    private Map<String, Object> accountCreatePreview(Map<String, Object> payload) {
        var after = new LinkedHashMap<String, Object>();
        for (String key : List.of("businessNo", "username", "realName", "email", "phone", "role", "status")) {
            if (payload.containsKey(key)) after.put(key, payload.get(key));
        }
        return changePreview(Map.of(), after, "ACCOUNT_CREATE");
    }

    private Map<String, Object> accountUpdatePreview(CurrentUser actor, Map<String, Object> payload) {
        Map<String, Object> before = requireStaffAccount(actor, id(payload, "accountId"), String.valueOf(payload.get("role")));
        Map<String, Object> beforeView = accountFields(before);
        beforeView.put("account", accountLabel(before));
        Map<String, Object> afterView = new LinkedHashMap<>(beforeView);
        afterView.putAll(map(payload.get("fields")));
        return changePreview(beforeView, afterView, "ACCOUNT_UPDATE");
    }

    private Map<String, Object> accountDeletePreview(CurrentUser actor, Map<String, Object> payload) {
        Map<String, Object> before = requireStaffAccount(actor, id(payload, "accountId"), String.valueOf(payload.get("role")));
        Map<String, Object> current = new LinkedHashMap<>(accountFields(before));
        current.put("account", accountLabel(before));
        var result = changePreview(current, Map.of(), "ACCOUNT_DELETE");
        result.put("removedCourseGrants", "TEACHER".equals(before.get("role"))
                ? courseNames(actor, teaching.courseScope(actor, id(payload, "accountId"))) : List.of());
        result.put("removedClassGrants", classNames(actor, teaching.classScope(actor, id(payload, "accountId"))));
        return result;
    }

    private Map<String, Object> scopePreview(CurrentUser actor, String operation, Map<String, Object> payload) {
        long accountId = id(payload, "accountId");
        Map<String, Object> account = requireStaffAccount(actor, accountId, String.valueOf(payload.get("role")));
        boolean course = "COURSE_SCOPE_REPLACE".equals(operation);
        List<String> beforeIds = strings((course ? teaching.courseScope(actor, accountId) : teaching.classScope(actor, accountId))
                .get(course ? "courseIds" : "classIds"));
        List<String> afterIds = strings(payload.get(course ? "courseIds" : "classIds"));
        var before = new LinkedHashMap<String, Object>();
        before.put("account", accountLabel(account));
        before.put("grants", course ? courseNames(actor, Map.of("courseIds", beforeIds))
                : classNames(actor, Map.of("classIds", beforeIds)));
        var after = new LinkedHashMap<String, Object>();
        after.put("account", accountLabel(account));
        after.put("grants", course ? courseNames(actor, Map.of("courseIds", afterIds))
                : classNames(actor, Map.of("classIds", afterIds)));
        return changePreview(before, after, operation);
    }

    private Map<String, Object> incompletePreview(CurrentUser actor, String operation, Map<String, Object> payload,
            List<String> required) {
        var result = new LinkedHashMap<String, Object>();
        result.put("operation", operation);
        Map<String, Object> before = Map.of();
        Map<String, Object> after = Map.of();
        Map<String, Object> targetBefore = Map.of();
        Map<String, Object> targetAfter = incompleteAccountTarget(payload);
        if ("STUDENT_CREATE".equals(operation)) {
            Map<String, Object> profile = profileFields(payload);
            targetAfter = studentTarget(actor, profile);
            after = visibleStudentFields(actor, profile);
        } else if ("STUDENT_UPDATE".equals(operation)) {
            Map<String, Object> profile = students.aiSnapshot(actor, id(payload, "studentId"));
            targetBefore = studentTarget(actor, profile);
            targetAfter = targetBefore;
            before = visibleStudentFields(actor, profile);
            var projected = new LinkedHashMap<>(profile);
            Map<String, Object> fields = new LinkedHashMap<>(map(payload.get("fields")));
            fields.remove("requiresStudentNo");
            fields.remove("studentNo");
            projected.putAll(fields);
            after = visibleStudentFields(actor, projected);
        }
        result.put("targetBefore", targetBefore);
        result.put("targetAfter", targetAfter);
        result.put("before", before);
        result.put("after", after.isEmpty() ? safeIncompleteFields(operation, payload) : after);
        result.put("requiresInput", required);
        result.put("derivedEffects", List.of());
        return result;
    }

    private static Map<String, Object> incompleteAccountTarget(Map<String, Object> payload) {
        if (!"ACCOUNT_CREATE".equals(payload.get("operation")) && !payload.containsKey("realName")) return Map.of();
        var target = new LinkedHashMap<String, Object>();
        if (payload.get("realName") != null) target.put("name", payload.get("realName"));
        if (payload.get("role") != null) target.put("role", payload.get("role"));
        return target;
    }

    private static Map<String, Object> safeIncompleteFields(String operation, Map<String, Object> payload) {
        var result = new LinkedHashMap<String, Object>();
        if (operation.startsWith("STUDENT_")) {
            for (String key : List.of("fullName", "gender", "departmentId", "classId", "major")) {
                if (payload.containsKey(key)) result.put(key, payload.get(key));
            }
        } else if (operation.equals("ACCOUNT_CREATE")) {
            for (String key : List.of("realName", "role", "status")) {
                if (payload.containsKey(key)) result.put(key, payload.get(key));
            }
        }
        return result;
    }

    private Map<String, Object> changePreview(Map<String, Object> before, Map<String, Object> after, String operation) {
        var result = new LinkedHashMap<String, Object>();
        Map<String, Object> beforeTarget = before.containsKey("account") ? map(before.get("account")) : Map.of();
        Map<String, Object> afterTarget = after.containsKey("account") ? map(after.get("account")) : accountLabelFromFields(after);
        var beforeFields = new LinkedHashMap<>(before);
        var afterFields = new LinkedHashMap<>(after);
        beforeFields.remove("account");
        afterFields.remove("account");
        result.put("targetBefore", beforeTarget);
        result.put("targetAfter", afterTarget);
        result.put("before", beforeFields);
        result.put("after", afterFields);
        result.put("operation", operation);
        if (operation.contains("SCOPE")) result.put("derivedEffects", List.of("目标账户授权集合将整体替换"));
        else result.put("derivedEffects", List.of());
        return result;
    }

    private static Map<String, Object> accountLabelFromFields(Map<String, Object> fields) {
        if (!fields.containsKey("realName") && !fields.containsKey("role")) return Map.of();
        var label = new LinkedHashMap<String, Object>();
        if (fields.containsKey("realName")) label.put("name", fields.get("realName"));
        if (fields.containsKey("role")) label.put("role", fields.get("role"));
        return label;
    }

    private Map<String, Object> updateAccount(CurrentUser actor, Map<String, Object> payload) {
        long accountId = id(payload, "accountId");
        Map<String, Object> fields = map(payload.get("fields"));
        var profile = new LinkedHashMap<String, Object>();
        for (String key : List.of("realName", "email", "phone")) if (fields.containsKey(key)) profile.put(key, fields.get(key));
        if (!profile.isEmpty()) identity.updateAdminAccountProfile(actor, accountId, profile);
        if (fields.containsKey("status")) identity.changeStatus(actor, accountId, String.valueOf(fields.get("status")));
        return Map.of("updated", true);
    }

    private Map<String, Object> requireStaffAccount(CurrentUser actor, long accountId, String expectedRole) {
        Map<String, Object> account;
        try {
            account = identity.adminAccount(actor, accountId);
        } catch (ApiException unavailable) {
            if ("ACCOUNT_NOT_FOUND".equals(unavailable.code())) throw unavailableTarget();
            throw unavailable;
        }
        String role = String.valueOf(account.get("role"));
        if (!List.of("TEACHER", "COUNSELOR").contains(role) || !role.equals(expectedRole)) throw unavailableTarget();
        return account;
    }

    private List<String> courseNames(CurrentUser actor, Map<String, Object> scope) {
        return catalogNames(actor, "courses", strings(scope.get("courseIds")));
    }

    private List<String> classNames(CurrentUser actor, Map<String, Object> scope) {
        return catalogNames(actor, "classes", strings(scope.get("classIds")));
    }

    private List<String> catalogNames(CurrentUser actor, String kind, List<String> ids) {
        return ids.stream().map(value -> teaching.aiCatalogItem(actor, kind, Long.parseLong(value)))
                .map(item -> String.valueOf(item.get("name"))).toList();
    }

    private static Map<String, Object> accountFields(Map<String, Object> account) {
        var result = new LinkedHashMap<String, Object>();
        for (String key : List.of("businessNo", "username", "realName", "email", "phone", "role", "status")) {
            if (account.containsKey(key)) result.put(key, account.get(key));
        }
        return result;
    }

    private static Map<String, Object> accountLabel(Map<String, Object> account) {
        var result = new LinkedHashMap<String, Object>();
        result.put("name", account.get("realName"));
        result.put("role", account.get("role"));
        return result;
    }

    private static Map<String, Object> normalize(String operation, Map<String, ?> supplied) {
        Map<String, ?> input = supplied == null ? Map.of() : supplied;
        var result = new LinkedHashMap<String, Object>();
        switch (operation == null ? "" : operation) {
            case "STUDENT_CREATE" -> {
                requireOnly(input, Set.of("studentNo", "fullName", "gender", "departmentId", "classId", "major"));
                if (input.containsKey("studentNo")) result.put("studentNo", text(input, "studentNo", false));
                result.put("fullName", text(input, "fullName", true));
                result.put("gender", gender(input.get("gender")));
                result.put("departmentId", idText(input, "departmentId"));
                result.put("classId", idText(input, "classId"));
                result.put("major", text(input, "major", true));
            }
            case "STUDENT_UPDATE" -> {
                requireOnly(input, Set.of("studentId", "fields"));
                result.put("studentId", idText(input, "studentId"));
                Map<String, Object> suppliedFields = new LinkedHashMap<>(map(input.get("fields")));
                Object requiresStudentNo = suppliedFields.remove("requiresStudentNo");
                Map<String, Object> fields = normalizeStudentFields(suppliedFields, true);
                if (Boolean.TRUE.equals(requiresStudentNo)) fields.put("requiresStudentNo", true);
                else if (requiresStudentNo != null) throw invalidPayload();
                result.put("fields", fields);
            }
            case "STUDENT_DELETE" -> {
                requireOnly(input, Set.of("studentId", "unbindAccount"));
                result.put("studentId", idText(input, "studentId"));
                if (input.containsKey("unbindAccount")) {
                    if (!(input.get("unbindAccount") instanceof Boolean unbind)) throw invalidPayload();
                    if (unbind) result.put("unbindAccount", true);
                }
            }
            case "ACCOUNT_CREATE" -> {
                requireOnly(input, Set.of("businessNo", "username", "realName", "email", "phone", "role", "status"));
                if (input.containsKey("businessNo")) result.put("businessNo", text(input, "businessNo", true));
                if (input.containsKey("username")) result.put("username", text(input, "username", true).toLowerCase(java.util.Locale.ROOT));
                result.put("realName", text(input, "realName", true));
                result.put("role", staffRole(input.get("role")));
                result.put("status", status(input.get("status")));
                if (input.containsKey("email")) result.put("email", contact(input.get("email"), false));
                if (input.containsKey("phone")) result.put("phone", contact(input.get("phone"), true));
            }
            case "ACCOUNT_UPDATE" -> {
                requireOnly(input, Set.of("accountId", "role", "fields"));
                result.put("accountId", idText(input, "accountId"));
                result.put("role", staffRole(input.get("role")));
                result.put("fields", normalizeAccountFields(map(input.get("fields")), false));
            }
            case "ACCOUNT_DELETE" -> {
                requireOnly(input, Set.of("accountId", "role"));
                result.put("accountId", idText(input, "accountId"));
                result.put("role", staffRole(input.get("role")));
            }
            case "COURSE_SCOPE_REPLACE", "CLASS_SCOPE_REPLACE" -> {
                boolean course = "COURSE_SCOPE_REPLACE".equals(operation);
                requireOnly(input, Set.of("accountId", "role", course ? "courseIds" : "classIds"));
                result.put("accountId", idText(input, "accountId"));
                result.put("role", staffRole(input.get("role")));
                result.put(course ? "courseIds" : "classIds", idList(input.get(course ? "courseIds" : "classIds")));
            }
            default -> throw unsupportedOperation();
        }
        return result;
    }

    private static Map<String, Object> normalizeDetails(String operation, Map<String, ?> details) {
        Map<String, ?> input = details == null ? Map.of() : details;
        Set<String> allowed = switch (operation) {
            case "STUDENT_CREATE", "STUDENT_UPDATE" -> Set.of("studentNo");
            case "ACCOUNT_CREATE" -> Set.of("businessNo", "username", "email", "phone");
            case "ACCOUNT_UPDATE" -> Set.of("email", "phone");
            default -> Set.of();
        };
        requireOnly(input, allowed);
        var result = new LinkedHashMap<String, Object>();
        for (String key : input.keySet()) {
            Object value = input.get(key);
            result.put(key, "email".equals(key) ? contact(value, false)
                    : "phone".equals(key) ? contact(value, true) : text(input, key, true));
        }
        return result;
    }

    private static void mergeDetails(String operation, Map<String, Object> payload, Map<String, Object> details) {
        if (operation.equals("STUDENT_CREATE") || operation.equals("ACCOUNT_CREATE")) payload.putAll(details);
        else if (operation.equals("STUDENT_UPDATE") || operation.equals("ACCOUNT_UPDATE")) {
            var fields = new LinkedHashMap<>(map(payload.get("fields")));
            if ("STUDENT_UPDATE".equals(operation)) fields.remove("requiresStudentNo");
            fields.putAll(details);
            payload.put("fields", fields);
        }
    }

    private static Map<String, Object> normalizeStudentFields(Map<String, Object> fields, boolean update) {
        requireOnly(fields, Set.of("studentNo", "fullName", "gender", "departmentId", "classId", "major"));
        var result = new LinkedHashMap<String, Object>();
        for (String key : List.of("studentNo", "fullName", "gender", "departmentId", "classId", "major")) {
            if (!fields.containsKey(key)) continue;
            Object value = fields.get(key);
            result.put(key, switch (key) {
                case "gender" -> gender(value);
                case "departmentId", "classId" -> idText(Map.of(key, value), key);
                default -> text(Map.of(key, value), key, true);
            });
        }
        if (update && result.isEmpty()) throw invalidPayload();
        return result;
    }

    private static Map<String, Object> normalizeAccountFields(Map<String, Object> fields, boolean create) {
        requireOnly(fields, Set.of("realName", "email", "phone", "status"));
        var result = new LinkedHashMap<String, Object>();
        for (String key : fields.keySet()) result.put(key, switch (key) {
            case "realName" -> text(fields, key, true);
            case "email" -> contact(fields.get(key), false);
            case "phone" -> contact(fields.get(key), true);
            case "status" -> status(fields.get(key));
            default -> throw invalidPayload();
        });
        if (!create && result.isEmpty()) throw invalidPayload();
        return result;
    }

    private static List<String> requiredInputs(String operation, Map<String, Object> payload) {
        return switch (operation) {
            case "STUDENT_CREATE" -> payload.containsKey("studentNo") ? List.of() : List.of("studentNo");
            case "STUDENT_UPDATE" -> {
                Map<String, Object> fields = map(payload.get("fields"));
                yield Boolean.TRUE.equals(fields.get("requiresStudentNo")) && !fields.containsKey("studentNo")
                        ? List.of("studentNo") : List.of();
            }
            case "ACCOUNT_CREATE" -> {
                var required = new ArrayList<String>();
                if (!payload.containsKey("businessNo")) required.add("businessNo");
                if (!payload.containsKey("username")) required.add("username");
                yield List.copyOf(required);
            }
            default -> List.of();
        };
    }

    private static Map<String, Object> profileFields(Map<String, Object> payload) {
        var result = new LinkedHashMap<>(payload);
        result.remove("operation");
        return result;
    }

    private static long id(Map<String, ?> input, String key) { return Long.parseLong(String.valueOf(input.get(key))); }
    private static String idText(Map<String, ?> input, String key) {
        try {
            long id = Long.parseLong(String.valueOf(input.get(key)));
            if (id < 1) throw invalidPayload();
            return Long.toString(id);
        } catch (NumberFormatException failure) { throw invalidPayload(); }
    }
    private static List<String> idList(Object value) {
        if (!(value instanceof List<?> items)) throw invalidPayload();
        return items.stream().map(item -> idText(Map.of("id", item), "id")).distinct().sorted().toList();
    }
    private static List<Long> ids(Object value) { return strings(value).stream().map(Long::parseLong).toList(); }
    private static List<String> strings(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        return list.stream().map(String::valueOf).toList();
    }
    private static String text(Map<String, ?> input, String key, boolean required) {
        Object value = input.get(key);
        if (value == null) {
            if (required) throw invalidPayload();
            return null;
        }
        String text = value.toString().trim();
        if (text.isEmpty() && required) throw invalidPayload();
        return text;
    }
    private static String gender(Object value) {
        if (value == null) return null;
        return switch (value.toString().strip().toUpperCase(java.util.Locale.ROOT)) {
            case "MALE", "M", "男", "男性" -> "MALE";
            case "FEMALE", "F", "女", "女性" -> "FEMALE";
            case "OTHER", "O", "其他", "未知" -> "OTHER";
            default -> throw invalidPayload();
        };
    }
    private static String staffRole(Object value) {
        String role = value == null ? "" : value.toString();
        if (!List.of("TEACHER", "COUNSELOR").contains(role)) throw unsupportedOperation();
        return role;
    }
    private static String status(Object value) {
        String status = value == null ? "ACTIVE" : value.toString();
        if (!List.of("ACTIVE", "DISABLED").contains(status)) throw invalidPayload();
        return status;
    }
    private static String contact(Object value, boolean phone) {
        if (value == null) return null;
        String text = value.toString().trim();
        if (text.isEmpty()) return null;
        if (phone ? !text.matches("^1[3-9]\\d{9}$")
                : text.length() > 254 || !text.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) throw invalidPayload();
        return phone ? text : text.toLowerCase(java.util.Locale.ROOT);
    }
    private static void requireOnly(Map<String, ?> input, Set<String> allowed) {
        if (!allowed.containsAll(input.keySet())) throw invalidPayload();
    }
    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        if (!(value instanceof Map<?, ?> source)) throw invalidPayload();
        var result = new LinkedHashMap<String, Object>();
        source.forEach((key, item) -> {
            if (!(key instanceof String name)) throw invalidPayload();
            result.put(name, item);
        });
        return result;
    }

    private static String write(Object value) {
        try { return JSON.writeValueAsString(value); }
        catch (JacksonException failure) { throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_WRITE_UNAVAILABLE", "变更草稿暂时无法处理"); }
    }
    private static Map<String, Object> read(String value) {
        try { return JSON.readValue(value, Map.class); }
        catch (JacksonException failure) { throw staleDraft(); }
    }
    private static String digest(String canonical, String preview) {
        try {
            byte[] value = MessageDigest.getInstance("SHA-256").digest((canonical + "\n" + preview).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(value);
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static void requireAdmin(CurrentUser actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "AI_OPERATION_DENIED", "仅管理员可准备档案、账户和授权变更");
    }
    private static ApiException invalidPayload() {
        return new ApiException(HttpStatus.BAD_REQUEST, "AI_WRITE_INVALID_DRAFT", "变更内容无效，请重新描述后再试");
    }
    private static ApiException unsupportedOperation() {
        return new ApiException(HttpStatus.FORBIDDEN, "AI_OPERATION_DENIED", "当前操作不在 AI 变更白名单内");
    }
    private static ApiException staleDraft() {
        return new ApiException(HttpStatus.CONFLICT, "AI_WRITE_DRAFT_STALE", "变更对象或版本已变化，请重新准备草稿");
    }
    private static ApiException unavailableTarget() {
        return new ApiException(HttpStatus.NOT_FOUND, "AI_TARGET_UNAVAILABLE", "目标不可用或不在当前授权范围");
    }
}
