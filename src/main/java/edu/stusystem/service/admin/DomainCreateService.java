package edu.stusystem.service.admin;

import edu.stusystem.service.common.identity.PasswordPolicy;
import edu.stusystem.aop.Audited;
import edu.stusystem.common.ApiException;
import edu.stusystem.common.AccountContactConflictException;
import edu.stusystem.mapper.identity.IdentityRepository;
import edu.stusystem.mapper.student.StudentProfileRepository;
import edu.stusystem.mapper.teaching.TeachingDataMapper;
import edu.stusystem.common.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
            case "departments" -> createDepartment(body);
            case "classes" -> createClass(body);
            case "terms" -> createTerm(body);
            case "courses" -> createCourse(body);
            case "students" -> students.createStudent(body);
            case "accounts" -> createAccount(body, false);
            case "scopes" -> createScope(body);
            default -> throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "资源不存在");
        }
        return Map.of("created", true);
    }

    @Transactional
    public Map<String, Object> createTemporaryAccount(CurrentUser actor, Map<String, Object> body) {
        requireAdmin(actor);
        createAccount(body, true);
        return Map.of("created", true);
    }

    private void createAccount(Map<String, Object> body, boolean mustChangePassword) {
        String role = required(body, "role");
        if (!List.of("ADMIN", "TEACHER", "COUNSELOR", "STUDENT").contains(role)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ROLE", "账户角色无效");
        String username = required(body, "username").toLowerCase(java.util.Locale.ROOT);
        String password = rawRequired(body, "password");
        PasswordPolicy.validate(password, username);
        String businessNo = required(body, "businessNo");
        if (identities.identityExists(businessNo, username)) throw loginIdentifierTaken();
        String realName = required(body, "realName");
        String email = optional(body, "email");
        String phone = optional(body, "phone");
        if (email != null) {
            email = email.toLowerCase(java.util.Locale.ROOT);
            if (email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EMAIL", "邮箱格式无效");
            if (identities.emailTaken(-1, email)) throw emailTaken();
        }
        if (phone != null) {
            if (!phone.matches("^1[3-9]\\d{9}$")) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "手机号格式无效");
            if (identities.phoneTaken(-1, phone)) throw phoneTaken();
        }
        String status = body.get("status") == null ? "ACTIVE" : body.get("status").toString();
        if (!List.of("ACTIVE", "DISABLED").contains(status)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "账户状态无效");
        if (role.equals("STUDENT")) {
            Long profileId = Long.parseLong(required(body, "studentId"));
            var profile = profiles.findByIdForUpdate(profileId).orElseThrow(() -> new org.springframework.dao.EmptyResultDataAccessException(1));
            if (profile.accountId() != null) throw new ApiException(HttpStatus.CONFLICT, "STUDENT_ALREADY_BOUND", "学生档案已绑定账户");
            if (!businessNo.equals(profile.studentNo())) throw new ApiException(HttpStatus.BAD_REQUEST, "STUDENT_NUMBER_MISMATCH", "学生账户业务号必须与档案学号一致");
            long accountId = insertAccount(new IdentityRepository.NewAccount(
                    businessNo, username, passwords.encode(password), profile.fullName(), role, status, email, phone, profileId, mustChangePassword));
            profiles.updateProfileAccount(profileId, accountId);
        } else {
            insertAccount(new IdentityRepository.NewAccount(
                    businessNo, username, passwords.encode(password), realName, role, status, email, phone, null, mustChangePassword));
        }
    }

    private void createTerm(Map<String, Object> body) {
        String code = required(body, "code");
        if ("ALL".equalsIgnoreCase(code.trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TERM_CODE_RESERVED", "学期编码 ALL 为系统汇总保留值");
        }
        String name = required(body, "name");
        String academicYear = required(body, "academicYear");
        if (!academicYear.matches("^[0-9]{4}-[0-9]{4}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ACADEMIC_YEAR", "学年格式应为 YYYY-YYYY");
        }
        int termOrder = integer(body.get("termOrder"), "INVALID_TERM_ORDER");
        if (termOrder < 1 || termOrder > 3) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TERM_ORDER", "学期顺序必须为1到3");
        }
        if (teachingData.termCodeExists(code)) {
            throw new ApiException(HttpStatus.CONFLICT, "TERM_CODE_TAKEN", "学期编码已被使用");
        }
        if (teachingData.termOrderExists(academicYear, termOrder)) {
            throw new ApiException(HttpStatus.CONFLICT, "TERM_ORDER_TAKEN", "该学年学期顺序已被使用");
        }
        try {
            teachingData.insertTerm(code, name, academicYear, termOrder);
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            String constraint = duplicateConstraint(duplicate);
            if ("code".equals(constraint)) {
                throw new ApiException(HttpStatus.CONFLICT, "TERM_CODE_TAKEN", "学期编码已被使用");
            }
            if ("uk_term_year_order".equals(constraint)) {
                throw new ApiException(HttpStatus.CONFLICT, "TERM_ORDER_TAKEN", "该学年学期顺序已被使用");
            }
            throw duplicate;
        }
    }

    private static String duplicateConstraint(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.sql.SQLException sql && sql.getErrorCode() == 1062) {
                String message = sql.getMessage();
                if (message == null) return "";
                String lower = message.toLowerCase(java.util.Locale.ROOT);
                int marker = lower.lastIndexOf("for key '");
                if (marker < 0) return "";
                String key = lower.substring(marker + 9).replace("'", "").replace("`", "");
                int qualifier = key.lastIndexOf('.');
                return qualifier < 0 ? key : key.substring(qualifier + 1);
            }
        }
        return "";
    }

    private void createClass(Map<String, Object> body) {
        String name = required(body, "name");
        int entryYear = integer(body.get("entryYear"), "INVALID_ENTRY_YEAR");
        if (entryYear < 1900 || entryYear > 2200) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ENTRY_YEAR", "入学年份无效");
        }
        long departmentId = id(body.get("departmentId"), "INVALID_DEPARTMENT");
        if (!teachingData.departmentExists(departmentId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DEPARTMENT_NOT_FOUND", "学院不存在");
        }
        if (teachingData.classNameExists(name)) {
            throw new ApiException(HttpStatus.CONFLICT, "CLASS_NAME_TAKEN", "班级名称已存在");
        }
        try {
            teachingData.insertClass(name, entryYear, departmentId);
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            throw new ApiException(HttpStatus.CONFLICT, "CLASS_NAME_TAKEN", "班级名称已存在");
        } catch (org.springframework.dao.DataIntegrityViolationException conflict) {
            if (!teachingData.departmentExists(departmentId)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "DEPARTMENT_NOT_FOUND", "学院不存在");
            }
            throw conflict;
        }
    }

    private void createCourse(Map<String, Object> body) {
        String name = required(body, "name");
        BigDecimal credits = decimal(body.get("defaultCredits"), "INVALID_CREDITS");
        if (credits.signum() < 0 || credits.scale() > 2 || credits.compareTo(new BigDecimal("999.99")) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CREDITS", "默认学分必须在0到999.99之间且最多两位小数");
        }
        long departmentId = id(body.get("departmentId"), "INVALID_DEPARTMENT");
        if (!teachingData.departmentExists(departmentId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DEPARTMENT_NOT_FOUND", "学院不存在");
        }
        if (teachingData.courseNameExists(name)) {
            throw new ApiException(HttpStatus.CONFLICT, "COURSE_NAME_TAKEN", "课程名称已存在");
        }
        try {
            teachingData.insertCourse(name, credits, departmentId);
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            throw new ApiException(HttpStatus.CONFLICT, "COURSE_NAME_TAKEN", "课程名称已存在");
        } catch (org.springframework.dao.DataIntegrityViolationException conflict) {
            if (!teachingData.departmentExists(departmentId)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "DEPARTMENT_NOT_FOUND", "学院不存在");
            }
            throw conflict;
        }
    }

    private void createDepartment(Map<String, Object> body) {
        String name = required(body, "name");
        if (teachingData.departmentNameExists(name)) {
            throw new ApiException(HttpStatus.CONFLICT, "DEPARTMENT_NAME_TAKEN", "学院名称已存在");
        }
        try {
            teachingData.insertDepartment(name);
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            throw new ApiException(HttpStatus.CONFLICT, "DEPARTMENT_NAME_TAKEN", "学院名称已存在");
        } catch (org.springframework.dao.DataIntegrityViolationException conflict) {
            throw conflict;
        }
    }

    private long insertAccount(IdentityRepository.NewAccount account) {
        try {
            return identities.insertAccount(account);
        } catch (AccountContactConflictException conflict) {
            if (conflict.field() == AccountContactConflictException.Field.EMAIL) throw emailTaken();
            throw phoneTaken();
        } catch (org.springframework.dao.DataIntegrityViolationException conflict) {
            if (identities.loginIdentifierExistsCurrent(account.businessNo(), account.username())) throw loginIdentifierTaken();
            throw conflict;
        }
    }

    private static ApiException loginIdentifierTaken() {
        return new ApiException(HttpStatus.CONFLICT, "LOGIN_IDENTIFIER_TAKEN", "用户名或学号/工号已被其他账户使用");
    }

    private static ApiException emailTaken() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "邮箱已被其他账户使用");
    }

    private static ApiException phoneTaken() {
        return new ApiException(HttpStatus.CONFLICT, "PHONE_TAKEN", "手机号已被其他账户使用");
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

    private static int integer(Object value, String errorCode) {
        try {
            return new BigDecimal(value.toString()).intValueExact();
        } catch (RuntimeException failure) {
            throw new ApiException(HttpStatus.BAD_REQUEST, errorCode, "整数值无效");
        }
    }

    private static BigDecimal decimal(Object value, String errorCode) {
        try {
            return new BigDecimal(value.toString());
        } catch (RuntimeException failure) {
            throw new ApiException(HttpStatus.BAD_REQUEST, errorCode, "数字值无效");
        }
    }

    private static long id(Object value, String errorCode) {
        try {
            long id = Long.parseLong(value.toString());
            if (id < 1) throw new NumberFormatException();
            return id;
        } catch (RuntimeException failure) {
            throw new ApiException(HttpStatus.BAD_REQUEST, errorCode, "资源 ID 无效");
        }
    }

    private static String optional(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null || value.toString().isBlank() ? null : value.toString().trim();
    }

    private static void requireAdmin(CurrentUser actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅管理员可执行该操作");
    }
}
