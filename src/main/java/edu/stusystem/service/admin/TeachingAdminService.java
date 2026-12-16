package edu.stusystem.service.admin;
import edu.stusystem.aop.Audited;
import edu.stusystem.common.ApiException;
import edu.stusystem.mapper.teaching.TeachingAdminMapper;
import edu.stusystem.common.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class TeachingAdminService {
    private final TeachingAdminMapper mapper;

    public TeachingAdminService(TeachingAdminMapper mapper) {
        this.mapper = mapper;
    }

    public List<Map<String, Object>> list(String kind) {
        if (!List.of("departments", "classes", "courses", "terms").contains(kind)) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "资源不存在");
        return mapper.listCatalog(kind);
    }

    public Map<String, Object> catalogPage(String kind, String keyword, Long departmentId, Integer entryYear,
                                           String academicYear, int page, int pageSize) {
        if (!List.of("departments", "classes", "courses", "terms").contains(kind)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "资源不存在");
        }
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "分页参数不符合要求");
        }
        if (departmentId != null && (departmentId < 1 || !List.of("classes", "courses").contains(kind))) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    departmentId < 1 ? "INVALID_DEPARTMENT" : "INVALID_FILTER", "学院筛选条件不符合要求");
        }
        if (entryYear != null && (entryYear < 1900 || entryYear > 2200)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ENTRY_YEAR", "入学年份无效");
        }
        if (entryYear != null && !"classes".equals(kind)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FILTER", "该目录不支持入学年份筛选");
        }
        String normalizedKeyword = keyword == null ? null : keyword.strip();
        if (normalizedKeyword != null && normalizedKeyword.isEmpty()) normalizedKeyword = null;
        if (normalizedKeyword != null && normalizedKeyword.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "搜索关键词过长");
        }
        String normalizedAcademicYear = academicYear == null ? null : academicYear.strip();
        if (normalizedAcademicYear != null && normalizedAcademicYear.isEmpty()) normalizedAcademicYear = null;
        if (normalizedAcademicYear != null && (!"terms".equals(kind) || normalizedAcademicYear.length() > 40)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FILTER", "学年筛选条件不符合要求");
        }
        long offset = (long) (page - 1) * pageSize;
        long total = mapper.countCatalog(kind, normalizedKeyword, departmentId, entryYear, normalizedAcademicYear);
        return Map.of("items", mapper.catalogPage(kind, normalizedKeyword, departmentId, entryYear,
                        normalizedAcademicYear, pageSize, offset),
                "total", total, "page", page, "pageSize", pageSize);
    }

    @Transactional
    public Map<String, Object> options(CurrentUser user) {
        if (user == null) throw unauthenticated();
        var account = mapper.lockScopeOptionsAccount(user.id());
        if (account == null || !account.role().equals(user.role())
                || account.authVersion() != user.authVersion()
                || !java.util.Objects.equals(account.studentId(), user.studentId())) {
            throw unauthenticated();
        }
        var result = new java.util.LinkedHashMap<String, Object>();
        if (user.role().equals("ADMIN")) {
            result.put("departments", list("departments"));
            result.put("classes", list("classes"));
            result.put("courses", list("courses"));
            result.put("terms", list("terms"));
            return result;
        }
        if (user.role().equals("TEACHER")) {
            result.put("courses", mapper.teacherCourses(user.id()));
            result.put("classes", mapper.assignedClasses(user.id()));
        } else if (user.role().equals("COUNSELOR")) {
            result.put("courses", List.of());
            result.put("classes", mapper.assignedClasses(user.id()));
        } else {
            result.put("courses", List.of());
            result.put("classes", List.of());
        }
        result.put("terms", list("terms"));
        return result;
    }

    public Map<String, Object> accountPage(CurrentUser actor, String keyword, String role, String status, int page, int pageSize) {
        requireAdmin(actor);
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "分页参数不符合要求");
        }
        validateAccountFilters(role, status);
        long offset = (long) (page - 1) * pageSize;
        long total = mapper.countAccounts(keyword, role, status);
        return Map.of("items", mapper.accountPage(keyword, role, status, pageSize, offset),
                "total", total, "page", page, "pageSize", pageSize);
    }

    /** Compatibility for the inactive legacy service facade; the active API uses accountPage. */
    public List<Map<String, Object>> accounts() {
        return mapper.accountPage(null, null, null, 100, 0);
    }

    public List<Map<String, Object>> accountExportRows(CurrentUser actor, String keyword, String role, String status) {
        requireAdmin(actor);
        if (role != null && !role.isBlank()) {
            if (!List.of("ADMIN", "TEACHER", "COUNSELOR", "STUDENT").contains(role)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ROLE", "账户角色筛选无效");
        }
        if (status != null && !status.isBlank()) {
            if (!List.of("ACTIVE", "DISABLED").contains(status)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "账户状态筛选无效");
        }
        var rows = mapper.accountExportRows(keyword, role, status);
        if (rows.size() > 10_000) throw new ApiException(HttpStatus.BAD_REQUEST, "EXPORT_TOO_MANY_ROWS", "筛选结果超过单个 XLSX 文件的行数限制，请缩小筛选范围");
        return rows;
    }

    public List<Map<String, Object>> auditEvents(int limit) {
        return mapper.auditEvents(Math.max(1, Math.min(limit, 500)));
    }

    public List<Map<String, Object>> classStatistics(Long departmentId, Integer entryYear) {
        return mapper.classStatistics(departmentId, entryYear);
    }

    public Map<String, Object> aiCatalogItem(CurrentUser actor, String kind, long id) {
        requireAdmin(actor);
        if (!List.of("departments", "classes", "courses", "terms").contains(kind) || id < 1) {
            throw new ApiException(HttpStatus.NOT_FOUND, "AI_TARGET_UNAVAILABLE", "目标不可用或不在当前授权范围");
        }
        Map<String, Object> item = mapper.catalogItem(kind, id, false);
        if (item == null) throw new ApiException(HttpStatus.NOT_FOUND, "AI_TARGET_UNAVAILABLE", "目标不可用或不在当前授权范围");
        return item;
    }

    @Transactional
    @Audited(action = "SCOPE_ASSIGN", targetType = "account", targetIdArgument = 1)
    public void assign(CurrentUser actor, long accountId, String scopeType, long targetId) {
        if (!"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅管理员可维护授权");
        String role = mapper.lockAccountRole(accountId);
        if ("course".equals(scopeType)) {
            if (role == null) throw accountNotFound();
            if (!"TEACHER".equals(role)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCOPE", "课程授权对象必须是教师");
            if (!mapper.allCoursesExist(List.of(targetId))) throw missingScopeTarget();
            mapper.assignTeacherCourse(accountId, targetId);
        } else if ("class".equals(scopeType)) {
            if (role == null) throw accountNotFound();
            if (!List.of("TEACHER", "COUNSELOR").contains(role)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCOPE", "班级授权对象角色无效");
            if (!mapper.allClassesExist(List.of(targetId))) throw missingScopeTarget();
            mapper.assignStaffClass(accountId, targetId);
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCOPE", "授权类型无效");
        }
    }

    public Map<String, Object> courseScope(CurrentUser actor, long accountId) {
        requireAdmin(actor);
        requireScopeRole(mapper.accountRole(accountId), "course");
        return Map.of("courseIds", mapper.teacherCourseScopeIds(accountId));
    }

    public Map<String, Object> classScope(CurrentUser actor, long accountId) {
        requireAdmin(actor);
        requireScopeRole(mapper.accountRole(accountId), "class");
        return Map.of("classIds", mapper.staffClassScopeIds(accountId));
    }

    @Transactional
    @Audited(action = "SCOPE_REPLACE", targetType = "account", targetIdArgument = 1)
    public Map<String, Object> replaceCourseScope(CurrentUser actor, long accountId, List<Long> courseIds) {
        requireAdmin(actor);
        String role = mapper.lockAccountRole(accountId);
        requireScopeRole(role, "course");
        List<Long> normalized = normalizeScopeIds(courseIds);
        if (!mapper.allCoursesExist(normalized)) throw missingScopeTarget();
        mapper.replaceTeacherCourses(accountId);
        for (long courseId : normalized) mapper.assignTeacherCourse(accountId, courseId);
        return Map.of("courseIds", mapper.teacherCourseScopeIds(accountId));
    }

    @Transactional
    @Audited(action = "SCOPE_REPLACE", targetType = "account", targetIdArgument = 1)
    public Map<String, Object> replaceClassScope(CurrentUser actor, long accountId, List<Long> classIds) {
        requireAdmin(actor);
        String role = mapper.lockAccountRole(accountId);
        requireScopeRole(role, "class");
        List<Long> normalized = normalizeScopeIds(classIds);
        if (!mapper.allClassesExist(normalized)) throw missingScopeTarget();
        mapper.replaceStaffClasses(accountId);
        for (long classId : normalized) mapper.assignStaffClass(accountId, classId);
        return Map.of("classIds", mapper.staffClassScopeIds(accountId));
    }

    private static void requireScopeRole(String role, String scopeType) {
        if (role == null) throw accountNotFound();
        boolean valid = "course".equals(scopeType) ? "TEACHER".equals(role)
                : List.of("TEACHER", "COUNSELOR").contains(role);
        if (!valid) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCOPE", "授权对象角色与授权类型不匹配");
    }

    private static List<Long> normalizeScopeIds(List<Long> ids) {
        if (ids == null || ids.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCOPE", "授权 ID 列表无效");
        }
        return ids.stream().distinct().sorted().toList();
    }

    private static ApiException missingScopeTarget() {
        return new ApiException(HttpStatus.BAD_REQUEST, "SCOPE_TARGET_NOT_FOUND", "一个或多个授权目标不存在");
    }

    private static void requireAdmin(CurrentUser actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅管理员可执行该操作");
    }

    private static void validateAccountFilters(String role, String status) {
        if (role != null && !role.isBlank() && !List.of("ADMIN", "TEACHER", "COUNSELOR", "STUDENT").contains(role)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ROLE", "账户角色筛选无效");
        }
        if (status != null && !status.isBlank() && !List.of("ACTIVE", "DISABLED").contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "账户状态筛选无效");
        }
    }

    private static ApiException accountNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "账户不存在");
    }

    private static ApiException unauthenticated() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "登录状态无效");
    }

}
