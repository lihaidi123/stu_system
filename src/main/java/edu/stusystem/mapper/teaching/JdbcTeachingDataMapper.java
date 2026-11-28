package edu.stusystem.mapper.teaching;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcTeachingDataMapper implements TeachingDataMapper {
    private final JdbcTemplate jdbc;

    public JdbcTeachingDataMapper(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override public void insertDepartment(String name) { jdbc.update("INSERT INTO academic_department(name) VALUES(?)", name); }
    @Override public void insertClass(String name, Object entryYear, Object departmentId) {
        jdbc.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES(?,?,?)", name, entryYear, departmentId);
    }
    @Override public void insertTerm(String code, String name, String academicYear, Object termOrder) {
        jdbc.update("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES(?,?,?,?)", code, name, academicYear, termOrder);
    }
    @Override public void insertCourse(String name, Object defaultCredits, Object departmentId) {
        jdbc.update("INSERT INTO course_catalog(name,default_credits,department_id) VALUES(?,?,?)", name, defaultCredits, departmentId);
    }
    @Override public void insertTeacherCourseScope(long accountId, Object courseId) {
        jdbc.update("INSERT IGNORE INTO teacher_course_scope(teacher_account_id,course_id) VALUES(?,?)", accountId, courseId);
    }
    @Override public void insertStaffClassScope(long accountId, Object classId) {
        jdbc.update("INSERT IGNORE INTO staff_class_scope(staff_account_id,class_id) VALUES(?,?)", accountId, classId);
    }
}
