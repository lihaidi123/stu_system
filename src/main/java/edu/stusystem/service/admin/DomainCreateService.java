package edu.stusystem.service.admin;

import edu.stusystem.service.common.identity.PasswordPolicy;
import edu.stusystem.aop.Audited;
import edu.stusystem.common.ApiException;
import edu.stusystem.mapper.identity.IdentityRepository;
import edu.stusystem.mapper.student.StudentProfileRepository;
import edu.stusystem.mapper.teaching.TeachingDataMapper;
import edu.stusystem.common.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class DomainCreateService {
    private final TeachingDataMapper teachingData;
    private final IdentityRepository identities;
    private final StudentProfileRepository profiles;
    private final PasswordEncoder passwords;
    private final StudentService students;

    public DomainCreateService(TeachingDataMapper teachingData, IdentityRepository identities,
                               StudentProfileRepository profiles, PasswordEncoder passwords, StudentService students) {
        this.teachingData = teachingData;
        this.identities = identities;
        this.profiles = profiles;
        this.passwords = passwords;
        this.students = students;
    }

    @Transactional
    @Audited(action = "DOMAIN_CREATE", targetType = "domain", targetIdArgument = 1)
    public Map<String, Object> create(CurrentUser actor, String kind, Map<String, Object> body) {
        requireAdmin(actor);
        switch (kind) {
            case "departments" -> teachingData.insertDepartment(required(body, "name"));
            case "classes" -> teachingData.insertClass(required(body, "name"), body.get("entryYear"), body.get("departmentId"));
            case "terms" -> teachingData.insertTerm(required(body, "code"), required(body, "name"), required(body, "academicYear"), body.get("termOrder"));
            case "courses" -> teachingData.insertCourse(required(body, "name"), body.get("defaultCredits"), body.get("departmentId"));
            case "students" -> students.createStudent(body);
            case "accounts" -> createAccount(body);
            case "scopes" -> createScope(body);
            default -> throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "资源不存在");
        }
        return Map.of("created", true);
    }

    private void createAccount(Map<String, Object> body) {
        String role = required(body, "role");
        if (!List.of("ADMIN", "TEACHER", "COUNSELOR", "STUDENT").contains(role)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ROLE", "账户角色无效");
        String username = required(body, "username").toLowerCase(java.util.Locale.ROOT);
        String password = rawRequired(body, "password");
        PasswordPolicy.validate(password, username);
        String businessNo = required(body, "businessNo");
        String realName = required(body, "realName");
        String email = optional(body, "email");
        String phone = optional(body, "phone");
        if (email != null) {
            email = email.toLowerCase(java.util.Locale.ROOT);
            if (email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EMAIL", "邮箱格式无效");
        }
        if (phone != null && !phone.matches("^1[3-9]\\d{9}$")) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "手机号格式无效");
        String status = body.get("status") == null ? "ACTIVE" : body.get("status").toString();
        if (!List.of("ACTIVE", "DISABLED").contains(status)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "账户状态无效");
        if (role.equals("STUDENT")) {
            Long profileId = Long.parseLong(required(body, "studentId"));
            var profile = profiles.findByIdForUpdate(profileId).orElseThrow(() -> new org.springframework.dao.EmptyResultDataAccessException(1));
            if (profile.accountId() != null) throw new ApiException(HttpStatus.CONFLICT, "STUDENT_ALREADY_BOUND", "学生档案已绑定账户");
            if (!businessNo.equals(profile.studentNo())) throw new ApiException(HttpStatus.BAD_REQUEST, "STUDENT_NUMBER_MISMATCH", "学生账户业务号必须与档案学号一致");
            long accountId = identities.insertAccount(new IdentityRepository.NewAccount(
                    businessNo, username, passwords.encode(password), profile.fullName(), role, status, email, phone, profileId));
            profiles.updateProfileAccount(profileId, accountId);
        } else {
            identities.insertAccount(new IdentityRepository.NewAccount(
                    businessNo, username, passwords.encode(password), realName, role, status, email, phone, null));
        }
    }

    private void createScope(Map<String, Object> body) {
        long accountId = Long.parseLong(required(body, "accountId"));
        String role = identities.findRole(accountId);
        if ("course".equals(required(body, "scopeType"))) {
            if (!"TEACHER".equals(role)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCOPE", "课程授权对象必须是教师");
            teachingData.insertTeacherCourseScope(accountId, body.get("targetId"));
        } else {
            if (!List.of("TEACHER", "COUNSELOR").contains(role)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCOPE", "班级授权对象角色无效");
            teachingData.insertStaffClassScope(accountId, body.get("targetId"));
        }
    }

    private static String required(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (value == null || value.toString().isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "缺少必要字段: " + key);
        return value.toString().trim();
    }

    private static String rawRequired(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (!(value instanceof String text) || text.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "缺少必要字段: " + key);
        return text;
    }

    private static String optional(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null || value.toString().isBlank() ? null : value.toString().trim();
    }

    private static void requireAdmin(CurrentUser actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅管理员可执行该操作");
    }
}
