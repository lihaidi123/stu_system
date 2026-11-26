package edu.stusystem.mapper.teaching;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Repository
public class JdbcTeachingAdminMapper implements TeachingAdminMapper {
    private final JdbcTemplate jdbc;

    public JdbcTeachingAdminMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Map<String, Object>> listCatalog(String kind) {
        String sql = switch (kind) {
            case "departments" -> "SELECT id,name FROM academic_department ORDER BY name";
            case "classes" -> "SELECT id,name,entry_year,department_id,student_count FROM academic_class ORDER BY entry_year DESC,name";
            case "terms" -> "SELECT id,code,name,academic_year,term_order FROM academic_term ORDER BY academic_year DESC,term_order";
            case "courses" -> "SELECT id,name,default_credits,department_id FROM course_catalog ORDER BY name";
            default -> throw new IllegalArgumentException("Unsupported catalog kind: " + kind);
        };
        return jdbc.query(sql, (rs, rowNum) -> {
            var row = new java.util.LinkedHashMap<String, Object>();
            for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
                String label = rs.getMetaData().getColumnLabel(i);
                Object value = rs.getObject(i);
                row.put(label, value instanceof Number && label.equals("id") ? value.toString() : value);
            }
            return row;
        });
    }

    @Override
    public List<Map<String, Object>> teacherCourses(long accountId) {
        return jdbc.queryForList("SELECT c.id,c.name,c.default_credits,c.department_id FROM course_catalog c JOIN teacher_course_scope x ON x.course_id=c.id WHERE x.teacher_account_id=? ORDER BY c.name", accountId);
    }

    @Override
    public List<Map<String, Object>> assignedClasses(long accountId) {
        return jdbc.queryForList("SELECT c.id,c.name,c.entry_year,c.department_id,c.student_count FROM academic_class c JOIN staff_class_scope x ON x.class_id=c.id WHERE x.staff_account_id=? ORDER BY c.entry_year DESC,c.name", accountId);
    }

    @Override
    public List<Map<String, Object>> accounts() {
        return jdbc.queryForList("SELECT id,business_no,username,real_name,email,phone,role,status FROM iam_account ORDER BY id DESC");
    }

    @Override
    public List<Map<String, Object>> accountExportRows(String keyword, String role, String status) {
        var conditions = new ArrayList<String>();
        var args = new ArrayList<Object>();
        if (keyword != null && !keyword.isBlank()) {
            conditions.add("(business_no LIKE ? OR username LIKE ? OR real_name LIKE ? OR email LIKE ?)");
            String match = "%" + keyword.trim() + "%";
            args.add(match); args.add(match); args.add(match); args.add(match);
        }
        if (role != null && !role.isBlank()) { conditions.add("role=?"); args.add(role); }
        if (status != null && !status.isBlank()) { conditions.add("status=?"); args.add(status); }
        String where = conditions.isEmpty() ? "1=1" : String.join(" AND ", conditions);
        return jdbc.queryForList("SELECT business_no,username,real_name,email,phone,role,status FROM iam_account WHERE " + where + " ORDER BY id DESC LIMIT 10001", args.toArray());
    }

    @Override
    public List<Map<String, Object>> auditEvents(int limit) {
        return jdbc.queryForList("SELECT id,actor_id,actor_name,role,action,target_type,target_id,outcome,error_code,trace_id,created_at FROM audit_event ORDER BY id DESC LIMIT ?", limit);
    }

    @Override
    public List<Map<String, Object>> classStatistics(Long departmentId, Integer entryYear) {
        var conditions = new ArrayList<String>();
        var args = new ArrayList<Object>();
        if (departmentId != null) { conditions.add("c.department_id=?"); args.add(departmentId); }
        if (entryYear != null) { conditions.add("c.entry_year=?"); args.add(entryYear); }
        String where = conditions.isEmpty() ? "1=1" : String.join(" AND ", conditions);
        return jdbc.queryForList("SELECT CAST(c.id AS CHAR) class_id,c.name class_name,c.entry_year,CAST(c.department_id AS CHAR) department_id,COUNT(s.id) student_count FROM academic_class c LEFT JOIN student_profile s ON s.class_id=c.id WHERE " + where + " GROUP BY c.id,c.name,c.entry_year,c.department_id ORDER BY c.entry_year DESC,c.name", args.toArray());
    }

    @Override
    public String accountRole(long accountId) {
        return jdbc.queryForObject("SELECT role FROM iam_account WHERE id=?", String.class, accountId);
    }

    @Override
    public void assignTeacherCourse(long accountId, long courseId) {
        jdbc.update("INSERT IGNORE INTO teacher_course_scope(teacher_account_id,course_id) VALUES(?,?)", accountId, courseId);
    }

    @Override
    public void assignStaffClass(long accountId, long classId) {
        jdbc.update("INSERT IGNORE INTO staff_class_scope(staff_account_id,class_id) VALUES(?,?)", accountId, classId);
    }
}
