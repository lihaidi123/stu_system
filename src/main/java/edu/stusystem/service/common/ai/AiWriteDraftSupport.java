package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiWriteDraft;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.service.common.scope.ScopedQueryService;
import edu.stusystem.service.teacher.GradeMutationPreview;
import edu.stusystem.service.teacher.GradeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class AiWriteDraftSupport {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final GradeService grades;
    private final ScopedQueryService queries;
    private final AiAdministrativeWriteSupport administration;

    public AiWriteDraftSupport(GradeService grades, ScopedQueryService queries,
            AiAdministrativeWriteSupport administration) {
        this.grades = grades;
        this.queries = queries;
        this.administration = administration;
    }

    public PreparedChange prepare(CurrentUser actor, String operation, Map<String, ?> supplied) {
        if (AiAdministrativeWriteSupport.supports(operation)) return administration.prepare(actor, operation, supplied);
        Map<String, Object> payload = normalize(operation, supplied);
        GradeMutationPreview change = switch (operation) {
            case "GRADE_CREATE" -> grades.previewAddGrade(actor, gradeFields(payload));
            case "GRADE_UPDATE" -> grades.previewUpdateGrade(actor, longValue(payload, "gradeId"), objectMap(payload.get("fields")));
            case "GRADE_DELETE" -> grades.previewDeleteGrade(actor, longValue(payload, "gradeId"), longValue(payload, "version"));
            default -> throw unsupportedOperation();
        };
        Map<String, Object> preview = preview(actor, change);
        String canonicalJson = write(payload);
        String previewJson = write(preview);
        return new PreparedChange(operation, canonicalJson, previewJson, digest(canonicalJson, previewJson));
    }

    public Map<String, Object> revalidate(CurrentUser actor, AiWriteDraft draft) {
        if (AiAdministrativeWriteSupport.supports(draft.operation())) return administration.revalidate(actor, draft);
        Map<String, Object> stored = objectMap(read(draft.canonicalPayload()));
        String operation = String.valueOf(stored.remove("operation"));
        if ("GRADE_UPDATE".equals(operation)) {
            Map<String, Object> fields = objectMap(stored.remove("fields"));
            stored.putAll(fields);
        }
        PreparedChange current = prepare(actor, operation, stored);
        if (!draft.digest().equals(current.digest()) || !draft.previewPayload().equals(current.previewPayload())) {
            throw staleDraft();
        }
        return read(current.previewPayload());
    }

    public void lockExecutionTarget(CurrentUser actor, AiWriteDraft draft) {
        if (AiAdministrativeWriteSupport.supports(draft.operation())) administration.lockExecutionTarget(actor, draft);
    }

    public Map<String, Object> execute(CurrentUser actor, AiWriteDraft draft) {
        return execute(actor, draft, null);
    }

    public Map<String, Object> execute(CurrentUser actor, AiWriteDraft draft, String temporaryPassword) {
        if (AiAdministrativeWriteSupport.supports(draft.operation())) {
            return administration.execute(actor, draft, temporaryPassword);
        }
        Map<String, Object> payload = objectMap(read(draft.canonicalPayload()));
        return switch (draft.operation()) {
            case "GRADE_CREATE" -> grades.addGrade(actor, gradeFields(payload));
            case "GRADE_UPDATE" -> grades.updateGrade(actor, longValue(payload, "gradeId"), objectMap(payload.get("fields")));
            case "GRADE_DELETE" -> grades.deleteGrade(actor, longValue(payload, "gradeId"), longValue(payload, "version"));
            default -> throw unsupportedOperation();
        };
    }

    public PreparedChange completeDetails(CurrentUser actor, AiWriteDraft draft, Map<String, ?> details) {
        if (!AiAdministrativeWriteSupport.supports(draft.operation())) throw unsupportedOperation();
        return administration.completeDetails(actor, draft.operation(), objectMap(read(draft.canonicalPayload())), details);
    }

    public String serializeResult(Map<String, Object> result) {
        return write(result);
    }

    public Map<String, Object> result(String json) {
        return objectMap(read(json));
    }

    public Map<String, Object> preview(AiWriteDraft draft) {
        Map<String, Object> result = new LinkedHashMap<>(objectMap(read(draft.previewPayload())));
        result.put("draftId", draft.id().toString());
        result.put("operation", draft.operation());
        result.put("expiresAt", draft.expiresAt().toString());
        result.put("state", draft.state());
        return result;
    }

    private Map<String, Object> preview(CurrentUser actor, GradeMutationPreview change) {
        var result = new LinkedHashMap<String, Object>();
        result.put("targetBefore", target(actor, change.before()));
        result.put("targetAfter", target(actor, change.after()));
        result.put("before", change.before());
        result.put("after", change.after());
        var affectedClasses = new ArrayList<Map<String, Object>>();
        if (change.oldClassId() != null) affectedClasses.add(describe(actor, ScopeResource.CLASS, change.oldClassId()));
        if (change.newClassId() != null && !change.newClassId().equals(change.oldClassId())) {
            affectedClasses.add(describe(actor, ScopeResource.CLASS, change.newClassId()));
        }
        result.put("affectedClasses", List.copyOf(affectedClasses));
        result.put("affectedTermIds", java.util.stream.Stream.of(change.oldTermId(), change.newTermId())
                .filter(java.util.Objects::nonNull).distinct().map(String::valueOf).toList());
        result.put("derivedEffects", List.of("学生学期汇总与 GPA 会重新计算", "受影响班级的学期排名会重新计算"));
        return result;
    }

    private Map<String, Object> target(CurrentUser actor, Map<String, Object> record) {
        if (record.isEmpty()) return Map.of();
        var target = new LinkedHashMap<String, Object>();
        target.put("student", describe(actor, ScopeResource.STUDENT, id(record, "studentId")));
        target.put("course", describe(actor, ScopeResource.COURSE, id(record, "courseId")));
        target.put("term", describe(actor, ScopeResource.TERM, id(record, "termId")));
        return target;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> describe(CurrentUser actor, ScopeResource resource, long id) {
        return queries.describeVisibleOption(actor, resource, id);
    }

    private static Map<String, Object> normalize(String operation, Map<String, ?> supplied) {
        Map<String, ?> input = supplied == null ? Map.of() : supplied;
        var normalized = new LinkedHashMap<String, Object>();
        normalized.put("operation", operation);
        switch (operation == null ? "" : operation) {
            case "GRADE_CREATE" -> {
                requireOnly(input, Set.of("studentId", "courseId", "termId", "score", "assessmentType", "credits"));
                normalized.put("studentId", idText(input, "studentId"));
                normalized.put("courseId", idText(input, "courseId"));
                normalized.put("termId", idText(input, "termId"));
                normalized.put("score", decimalText(input, "score"));
                normalized.put("assessmentType", assessment(input, "assessmentType"));
                if (input.containsKey("credits")) normalized.put("credits", decimalText(input, "credits"));
            }
            case "GRADE_UPDATE" -> {
                requireOnly(input, Set.of("gradeId", "version", "studentId", "courseId", "termId", "score", "assessmentType", "credits"));
                normalized.put("gradeId", idText(input, "gradeId"));
                var fields = new LinkedHashMap<String, Object>();
                fields.put("version", nonNegativeLong(input, "version"));
                for (String key : List.of("studentId", "courseId", "termId")) {
                    if (input.containsKey(key)) fields.put(key, idText(input, key));
                }
                if (input.containsKey("score")) fields.put("score", decimalText(input, "score"));
                if (input.containsKey("credits")) fields.put("credits", decimalText(input, "credits"));
                if (input.containsKey("assessmentType")) fields.put("assessmentType", assessment(input, "assessmentType"));
                if (fields.size() == 1) throw invalidPayload();
                normalized.put("fields", fields);
            }
            case "GRADE_DELETE" -> {
                requireOnly(input, Set.of("gradeId", "version"));
                normalized.put("gradeId", idText(input, "gradeId"));
                normalized.put("version", nonNegativeLong(input, "version"));
            }
            default -> throw unsupportedOperation();
        }
        return normalized;
    }

    private static Map<String, Object> gradeFields(Map<String, Object> payload) {
        var result = new LinkedHashMap<String, Object>(payload);
        result.remove("operation");
        return result;
    }

    private static void requireOnly(Map<String, ?> input, Set<String> allowed) {
        if (!allowed.containsAll(input.keySet())) throw invalidPayload();
    }

    private static String idText(Map<String, ?> input, String key) {
        long value = nonNegativeLong(input, key);
        if (value == 0) throw invalidPayload();
        return Long.toString(value);
    }

    private static long id(Map<String, Object> map, String key) {
        return longValue(map, key);
    }

    private static long longValue(Map<String, ?> input, String key) {
        try { return Long.parseLong(String.valueOf(input.get(key))); }
        catch (RuntimeException invalid) { throw invalidPayload(); }
    }

    private static long nonNegativeLong(Map<String, ?> input, String key) {
        long value = longValue(input, key);
        if (value < 0) throw invalidPayload();
        return value;
    }

    private static String decimalText(Map<String, ?> input, String key) {
        try { return new BigDecimal(String.valueOf(input.get(key))).toPlainString(); }
        catch (RuntimeException invalid) { throw invalidPayload(); }
    }

    private static String assessment(Map<String, ?> input, String key) {
        Object raw = input.get(key);
        String value = raw == null ? "" : raw.toString().strip().toUpperCase(java.util.Locale.ROOT);
        return switch (value) {
            case "EXAM", "考试" -> "EXAM";
            case "ASSESSMENT", "考查", "考察" -> "ASSESSMENT";
            default -> throw invalidPayload();
        };
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> objectMap(Object value) {
        if (!(value instanceof Map<?, ?> map)) throw invalidPayload();
        var result = new LinkedHashMap<String, Object>();
        map.forEach((key, item) -> {
            if (!(key instanceof String name)) throw invalidPayload();
            result.put(name, item);
        });
        return result;
    }

    private static Map<String, Object> read(String json) {
        try { return JSON.readValue(json, Map.class); }
        catch (JacksonException invalid) { throw staleDraft(); }
    }

    private static String write(Object value) {
        try { return JSON.writeValueAsString(value); }
        catch (JacksonException failure) { throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_WRITE_UNAVAILABLE", "变更草稿暂时无法处理"); }
    }

    private static String digest(String canonical, String preview) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest((canonical + "\n" + preview).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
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

    public record PreparedChange(String operation, String canonicalPayload, String previewPayload, String digest) { }
}
