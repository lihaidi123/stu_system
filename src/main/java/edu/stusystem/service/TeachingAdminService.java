package edu.stusystem.service;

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

    public Map<String, Object> options(CurrentUser user) {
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

    public List<Map<String, Object>> accounts() {
        return mapper.accounts();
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

    @Transactional
    @Audited(action = "SCOPE_ASSIGN", targetType = "account", targetIdArgument = 1)
    public void assign(CurrentUser actor, long accountId, String scopeType, long targetId) {
        if (!"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅管理员可维护授权");
        String role = mapper.accountRole(accountId);
        if ("course".equals(scopeType)) {
            if (!"TEACHER".equals(role)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCOPE", "课程授权对象必须是教师");
            mapper.assignTeacherCourse(accountId, targetId);
        } else if ("class".equals(scopeType)) {
            if (!List.of("TEACHER", "COUNSELOR").contains(role)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCOPE", "班级授权对象角色无效");
            mapper.assignStaffClass(accountId, targetId);
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCOPE", "授权类型无效");
        }
    }

    private static void requireAdmin(CurrentUser actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅管理员可执行该操作");
    }
}
