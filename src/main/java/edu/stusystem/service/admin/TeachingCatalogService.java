package edu.stusystem.service.admin;

import edu.stusystem.aop.Audited;
import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.mapper.teaching.TeachingAdminMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class TeachingCatalogService {
    private static final List<String> KINDS = List.of("departments", "classes", "courses", "terms");
    private final TeachingAdminMapper mapper;

    public TeachingCatalogService(TeachingAdminMapper mapper) { this.mapper = mapper; }

    public Map<String, Object> get(CurrentUser actor, String kind, long id) {
        requireAdmin(actor);
        requireKind(kind);
        Map<String, Object> item = mapper.catalogItem(kind, id, false);
        if (item == null) throw notFound(kind);
        return item;
    }

    @Transactional
    @Audited(action = "DOMAIN_UPDATE", targetType = "catalog", targetIdArgument = 2)
    public Map<String, Object> update(CurrentUser actor, String kind, long id, Map<String, Object> body) {
        requireAdmin(actor);
        requireKind(kind);
        if (body == null || body.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "至少提供一个可修改字段");
        Map<String, Object> current = mapper.catalogItem(kind, id, true);
        if (current == null) throw notFound(kind);
        try {
            switch (kind) {
                case "departments" -> updateDepartment(id, current, body);
                case "classes" -> updateClass(id, current, body);
                case "courses" -> updateCourse(id, current, body);
                case "terms" -> updateTerm(id, current, body);
                default -> throw new IllegalStateException("Unsupported catalog kind");
            }
        } catch (DataIntegrityViolationException conflict) {
            throw new ApiException(HttpStatus.CONFLICT, duplicateCode(kind), duplicateMessage(kind));
        }
        return Map.of("updated", true);
    }

    @Transactional
    @Audited(action = "DOMAIN_DELETE", targetType = "catalog", targetIdArgument = 2)
    public Map<String, Object> delete(CurrentUser actor, String kind, long id) {
        requireAdmin(actor);
        requireKind(kind);
        if (mapper.catalogItem(kind, id, true) == null) throw notFound(kind);
        if (mapper.catalogReferenceCount(kind, id) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, inUseCode(kind), inUseMessage(kind));
        }
        try {
            if (mapper.deleteCatalog(kind, id) != 1) throw notFound(kind);
        } catch (DataIntegrityViolationException concurrentReference) {
            throw new ApiException(HttpStatus.CONFLICT, inUseCode(kind), inUseMessage(kind));
        }
        return Map.of("deleted", true);
    }

    private void updateDepartment(long id, Map<String, Object> current, Map<String, Object> body) {
        String name = optionalName(body, current.get("name").toString(), 100);
        if (mapper.catalogNameTaken("departments", id, name)) throw duplicate("departments");
        mapper.updateCatalogDepartment(id, name);
    }

    private void updateClass(long id, Map<String, Object> current, Map<String, Object> body) {
        String name = optionalName(body, current.get("name").toString(), 100);
        int entryYear = body.containsKey("entryYear") ? integer(body.get("entryYear"), "INVALID_ENTRY_YEAR") : ((Number) current.get("entry_year")).intValue();
        if (entryYear < 1900 || entryYear > 2200) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ENTRY_YEAR", "入学年份无效");
        long departmentId = body.containsKey("departmentId") ? id(body.get("departmentId"), "INVALID_DEPARTMENT") : Long.parseLong(current.get("department_id").toString());
        if (!mapper.catalogDepartmentExists(departmentId)) throw new ApiException(HttpStatus.BAD_REQUEST, "DEPARTMENT_NOT_FOUND", "学院不存在");
        if (mapper.studentsWithDifferentDepartment(id, departmentId) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CLASS_HAS_STUDENTS", "班级内已有学生，不能修改为不一致的学院");
        }
        if (mapper.catalogNameTaken("classes", id, name)) throw duplicate("classes");
        mapper.updateCatalogClass(id, name, entryYear, departmentId);
    }

    private void updateCourse(long id, Map<String, Object> current, Map<String, Object> body) {
        String name = optionalName(body, current.get("name").toString(), 120);
        BigDecimal credits = body.containsKey("defaultCredits")
                ? decimal(body.get("defaultCredits"), "INVALID_CREDITS")
                : (BigDecimal) current.get("default_credits");
        if (credits.signum() < 0 || credits.scale() > 2 || credits.compareTo(new BigDecimal("999.99")) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CREDITS", "默认学分必须在0到999.99之间且最多两位小数");
        }
        long departmentId = body.containsKey("departmentId") ? id(body.get("departmentId"), "INVALID_DEPARTMENT") : Long.parseLong(current.get("department_id").toString());
        if (!mapper.catalogDepartmentExists(departmentId)) throw new ApiException(HttpStatus.BAD_REQUEST, "DEPARTMENT_NOT_FOUND", "学院不存在");
        if (mapper.catalogNameTaken("courses", id, name)) throw duplicate("courses");
        mapper.updateCatalogCourse(id, name, credits, departmentId);
    }

    private void updateTerm(long id, Map<String, Object> current, Map<String, Object> body) {
        if (body.containsKey("code")) throw new ApiException(HttpStatus.BAD_REQUEST, "TERM_CODE_IMMUTABLE", "学期编码创建后不可修改");
        String name = optionalName(body, current.get("name").toString(), 100);
        String year = body.containsKey("academicYear") ? requiredText(body.get("academicYear"), "INVALID_ACADEMIC_YEAR") : current.get("academic_year").toString();
        if (!year.matches("^[0-9]{4}-[0-9]{4}$")) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ACADEMIC_YEAR", "学年格式应为 YYYY-YYYY");
        int order = body.containsKey("termOrder") ? integer(body.get("termOrder"), "INVALID_TERM_ORDER") : ((Number) current.get("term_order")).intValue();
        if (order < 1 || order > 3) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TERM_ORDER", "学期顺序必须为1到3");
        try {
            mapper.updateCatalogTerm(id, name, year, order);
        } catch (DataIntegrityViolationException duplicate) {
            throw new ApiException(HttpStatus.CONFLICT, "TERM_ORDER_TAKEN", "该学年学期顺序已被使用");
        }
    }

    private static String optionalName(Map<String, Object> body, String oldName, int maxLength) {
        if (!body.containsKey("name")) return oldName;
        String name = requiredText(body.get("name"), "INVALID_NAME");
        if (name.length() > maxLength) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_NAME", "名称长度超出限制");
        return name;
    }
    private static String requiredText(Object value, String code) {
        if (!(value instanceof String text) || text.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, code, "名称或字段值不能为空");
        return text.trim();
    }
    private static int integer(Object value, String code) {
        try { return new BigDecimal(value.toString()).intValueExact(); }
        catch (RuntimeException failure) { throw new ApiException(HttpStatus.BAD_REQUEST, code, "整数值无效"); }
    }
    private static long id(Object value, String code) {
        try {
            long parsed = Long.parseLong(value.toString());
            if (parsed < 1) throw new NumberFormatException();
            return parsed;
        } catch (RuntimeException failure) {
            throw new ApiException(HttpStatus.BAD_REQUEST, code, "资源 ID 无效");
        }
    }
    private static BigDecimal decimal(Object value, String code) {
        try { return new BigDecimal(value.toString()); }
        catch (RuntimeException failure) { throw new ApiException(HttpStatus.BAD_REQUEST, code, "数字值无效"); }
    }
    private static void requireAdmin(CurrentUser actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "仅管理员可维护教学资料");
    }
    private static void requireKind(String kind) {
        if (!KINDS.contains(kind)) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "资源不存在");
    }
    private static ApiException notFound(String kind) {
        String resource = switch (kind) { case "departments" -> "DEPARTMENT"; case "classes" -> "CLASS"; case "courses" -> "COURSE"; default -> "TERM"; };
        return new ApiException(HttpStatus.NOT_FOUND, resource + "_NOT_FOUND", "资源不存在");
    }
    private static ApiException duplicate(String kind) {
        return new ApiException(HttpStatus.CONFLICT, duplicateCode(kind), duplicateMessage(kind));
    }
    private static String duplicateCode(String kind) {
        return switch (kind) { case "departments" -> "DEPARTMENT_NAME_TAKEN"; case "classes" -> "CLASS_NAME_TAKEN"; case "courses" -> "COURSE_NAME_TAKEN"; default -> "TERM_ORDER_TAKEN"; };
    }
    private static String duplicateMessage(String kind) {
        return switch (kind) { case "departments" -> "学院名称已存在"; case "classes" -> "班级名称已存在"; case "courses" -> "课程名称已存在"; default -> "学年学期顺序已存在"; };
    }
    private static String inUseCode(String kind) {
        return switch (kind) { case "departments" -> "DEPARTMENT_IN_USE"; case "classes" -> "CLASS_IN_USE"; case "courses" -> "COURSE_IN_USE"; default -> "TERM_IN_USE"; };
    }
    private static String inUseMessage(String kind) {
        return switch (kind) { case "departments" -> "学院仍被班级、课程或学生引用"; case "classes" -> "班级仍有学生引用"; case "courses" -> "课程仍有成绩或教师授权引用"; default -> "学期仍有成绩引用"; };
    }
}
