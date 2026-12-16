package edu.stusystem.service.admin;

import edu.stusystem.aop.Audited;
import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.student.StudentProfile;
import edu.stusystem.mapper.identity.IdentityRepository;
import edu.stusystem.mapper.student.StudentProfileRepository;
import edu.stusystem.service.common.identity.PasswordPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class StudentAccountBatchService {
    private static final int MAX_BATCH = 1000;

    private final StudentProfileRepository students;
    private final IdentityRepository identities;
    private final DomainCreateService domainCreate;

    public StudentAccountBatchService(StudentProfileRepository students, IdentityRepository identities,
                                      DomainCreateService domainCreate) {
        this.students = students;
        this.identities = identities;
        this.domainCreate = domainCreate;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "STUDENT_ACCOUNT_GENERATE", targetType = "student_account_batch")
    public Map<String, Object> generate(CurrentUser actor, Map<String, Object> body) {
        requireAdmin(actor);
        Selection selection = selection(body);
        String temporaryPassword = requiredPassword(body.get("temporaryPassword"));
        PasswordPolicy.validate(temporaryPassword, null);

        List<StudentProfile> profiles;
        List<Long> missingIds = List.of();
        if (selection.allUnbound()) {
            profiles = students.findUnboundForUpdate(MAX_BATCH + 1);
            if (profiles.size() > MAX_BATCH) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "BATCH_TOO_LARGE", "单批最多生成1000个学生账户");
            }
        } else {
            profiles = students.findByIdsForUpdate(selection.studentIds());
            Set<Long> found = profiles.stream().map(StudentProfile::id).collect(java.util.stream.Collectors.toSet());
            missingIds = selection.studentIds().stream().filter(id -> !found.contains(id)).toList();
        }

        Map<Long, RowResult> preflight = new LinkedHashMap<>();
        int skipped = 0;
        for (long missingId : missingIds) {
            preflight.put(missingId, new RowResult(missingId, "STUDENT_PROFILE_NOT_FOUND", "学生档案不存在", false));
        }
        for (StudentProfile profile : profiles) {
            if (profile.accountId() != null) {
                preflight.put(profile.id(), new RowResult(profile.id(), "STUDENT_ALREADY_BOUND", "学生档案已绑定账户，已跳过", true));
                skipped++;
                continue;
            }
            RowResult invalid = validateProfile(profile, temporaryPassword);
            if (invalid != null) preflight.put(profile.id(), invalid);
        }

        int total = selection.allUnbound() ? profiles.size() : selection.studentIds().size();
        List<RowResult> failures = preflight.values().stream().filter(row -> !row.skipped()).toList();
        if (!failures.isEmpty()) {
            var rows = new ArrayList<Map<String, Object>>();
            for (long missingId : missingIds) rows.add(preflight.get(missingId).toMap());
            for (StudentProfile profile : profiles) {
                RowResult result = preflight.get(profile.id());
                if (result != null && result.skipped()) rows.add(result.toMap());
                else if (result != null) rows.add(result.toMap());
                else rows.add(new RowResult(profile.id(), "BATCH_ABORTED", "批次含无效档案，未创建任何账户", false).toMap());
            }
            return report(total, 0, skipped, total - skipped, rows);
        }

        var rows = new ArrayList<Map<String, Object>>();
        for (StudentProfile profile : profiles.stream().sorted(Comparator.comparingLong(StudentProfile::id)).toList()) {
            if (profile.accountId() != null) {
                rows.add(preflight.get(profile.id()).toMap());
                continue;
            }
            String studentNo = profile.studentNo().trim();
            var account = new HashMap<String, Object>();
            account.put("businessNo", studentNo);
            account.put("username", studentNo);
            account.put("realName", profile.fullName());
            account.put("role", "STUDENT");
            account.put("status", "ACTIVE");
            account.put("studentId", Long.toString(profile.id()));
            account.put("password", temporaryPassword);
            domainCreate.createTemporaryAccount(actor, account);
            rows.add(new RowResult(profile.id(), "CREATED", "学生账户已创建，请首次登录后修改密码", false).toMap());
        }
        return report(total, profiles.size() - skipped, skipped, 0, rows);
    }

    private RowResult validateProfile(StudentProfile profile, String password) {
        String studentNo = profile.studentNo() == null ? "" : profile.studentNo().trim();
        if (studentNo.isEmpty() || studentNo.length() > 32 || studentNo.length() > 30
                || profile.fullName() == null || profile.fullName().isBlank() || profile.fullName().length() > 80) {
            return new RowResult(profile.id(), "STUDENT_IDENTITY_INVALID", "学号或姓名不符合账户字段限制", false);
        }
        try {
            PasswordPolicy.validate(password, studentNo.toLowerCase(java.util.Locale.ROOT));
        } catch (ApiException invalidPasswordForUsername) {
            return new RowResult(profile.id(), "TEMPORARY_PASSWORD_INVALID", "临时密码不能与该学生的登录名相同", false);
        }
        if (identities.loginIdentifierExistsCurrent(studentNo, studentNo.toLowerCase(java.util.Locale.ROOT))) {
            return new RowResult(profile.id(), "LOGIN_IDENTIFIER_TAKEN", "学号已被其他账户占用", false);
        }
        return null;
    }

    private static Selection selection(Map<String, Object> body) {
        if (body == null || !body.keySet().stream().allMatch(Set.of("studentIds", "allUnbound", "temporaryPassword")::contains)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "请求字段不符合要求");
        }
        boolean hasIds = body.containsKey("studentIds");
        boolean hasAll = body.containsKey("allUnbound");
        if (hasIds == hasAll) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SELECTION", "请选择学生档案或指定生成全部未绑定档案");
        if (hasAll) {
            if (!Boolean.TRUE.equals(body.get("allUnbound"))) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SELECTION", "allUnbound 必须为 true");
            return new Selection(true, List.of());
        }
        if (!(body.get("studentIds") instanceof List<?> rawIds) || rawIds.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_BATCH", "学生档案列表不能为空");
        }
        if (rawIds.size() > MAX_BATCH) throw new ApiException(HttpStatus.BAD_REQUEST, "BATCH_TOO_LARGE", "单批最多生成1000个学生账户");
        var unique = new LinkedHashSet<Long>();
        for (Object raw : rawIds) {
            try {
                long id = Long.parseLong(raw.toString());
                if (id < 1) throw new NumberFormatException();
                unique.add(id);
            } catch (RuntimeException invalid) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STUDENT_ID", "学生档案 ID 无效");
            }
        }
        return new Selection(false, unique.stream().sorted().toList());
    }

    private static String requiredPassword(Object value) {
        if (!(value instanceof String password) || password.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TEMPORARY_PASSWORD_REQUIRED", "临时密码不能为空");
        }
        return password;
    }

    private static Map<String, Object> report(int total, int created, int skipped, int failed, List<Map<String, Object>> rows) {
        return Map.of("total", total, "created", created, "skipped", skipped, "failed", failed, "rows", List.copyOf(rows));
    }

    private static void requireAdmin(CurrentUser actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "仅管理员可生成学生账户");
    }

    private record Selection(boolean allUnbound, List<Long> studentIds) { }
    private record RowResult(long studentId, String code, String message, boolean skipped) {
        Map<String, Object> toMap() {
            return Map.of("studentId", Long.toString(studentId), "code", code, "message", message);
        }
    }
}
