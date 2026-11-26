package edu.stusystem.mapper.student;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Repository
public class JdbcStudentQueryMapper implements StudentQueryMapper {
    private final JdbcTemplate jdbc;

    public JdbcStudentQueryMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Long countStudents(StudentFilter filter) {
        QueryParts query = studentWhere(filter);
        return jdbc.queryForObject("SELECT COUNT(DISTINCT s.id) FROM student_profile s WHERE " + query.where(), Long.class, query.args().toArray());
    }

    @Override
    public List<Map<String, Object>> findStudents(StudentFilter filter, int limit, long offset) {
        QueryParts query = studentWhere(filter);
        var args = new ArrayList<>(query.args());
        args.add(limit);
        args.add(offset);
        return jdbc.queryForList("SELECT CAST(s.id AS CHAR) id,s.student_no,s.full_name,CAST(s.class_id AS CHAR) class_id,c.name class_name FROM student_profile s JOIN academic_class c ON c.id=s.class_id WHERE " + query.where() + " ORDER BY s.student_no LIMIT ? OFFSET ?", args.toArray());
    }

    private QueryParts studentWhere(StudentFilter filter) {
        var conditions = new ArrayList<String>();
        var args = new ArrayList<Object>();
        switch (filter.role()) {
            case "ADMIN" -> conditions.add("1=1");
            case "TEACHER" -> {
                conditions.add("EXISTS (SELECT 1 FROM staff_class_scope sc WHERE sc.class_id=s.class_id AND sc.staff_account_id=?)");
                args.add(filter.accountId());
                conditions.add("EXISTS (SELECT 1 FROM grade_record g JOIN teacher_course_scope tc ON tc.course_id=g.course_id WHERE g.student_id=s.id AND tc.teacher_account_id=?)");
                args.add(filter.accountId());
            }
            case "COUNSELOR" -> {
                conditions.add("EXISTS (SELECT 1 FROM staff_class_scope sc WHERE sc.class_id=s.class_id AND sc.staff_account_id=?)");
                args.add(filter.accountId());
            }
            default -> conditions.add("1=0");
        }
        if (filter.classId() != null) { conditions.add("s.class_id=?"); args.add(filter.classId()); }
        if (filter.keyword() != null && !filter.keyword().isBlank()) {
            conditions.add("(LOWER(s.student_no) LIKE ? OR LOWER(s.full_name) LIKE ?)");
            String pattern = "%" + filter.keyword().trim().toLowerCase() + "%";
            args.add(pattern); args.add(pattern);
        }
        return new QueryParts(String.join(" AND ", conditions), args);
    }

    @Override
    public Long countAdminStudents(String keyword, Long classId) {
        QueryParts query = adminWhere(keyword, classId);
        return jdbc.queryForObject("SELECT COUNT(*) FROM student_profile s WHERE " + query.where(), Long.class, query.args().toArray());
    }

    @Override
    public List<Map<String, Object>> findAdminStudents(String keyword, Long classId, int limit, long offset) {
        QueryParts query = adminWhere(keyword, classId);
        var args = new ArrayList<>(query.args());
        args.add(limit); args.add(offset);
        return jdbc.queryForList("SELECT CAST(s.id AS CHAR) id,s.student_no,s.full_name,s.gender,CAST(s.department_id AS CHAR) department_id,CAST(s.class_id AS CHAR) class_id,s.major,CAST(s.account_id AS CHAR) account_id,c.name class_name FROM student_profile s JOIN academic_class c ON c.id=s.class_id WHERE " + query.where() + " ORDER BY s.student_no LIMIT ? OFFSET ?", args.toArray());
    }

    private QueryParts adminWhere(String keyword, Long classId) {
        var conditions = new ArrayList<String>();
        var args = new ArrayList<Object>();
        if (classId != null) { conditions.add("s.class_id=?"); args.add(classId); }
        if (keyword != null && !keyword.isBlank()) {
            conditions.add("(LOWER(s.student_no) LIKE ? OR LOWER(s.full_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern); args.add(pattern);
        }
        return new QueryParts(conditions.isEmpty() ? "1=1" : String.join(" AND ", conditions), args);
    }

    private record QueryParts(String where, List<Object> args) { }
}
