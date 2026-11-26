package edu.stusystem.mapper.grade;

import edu.stusystem.entity.grade.GradeRecord;
import edu.stusystem.entity.grade.GradeRecordWrite;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcGradeRecordRepository implements GradeRecordRepository {
    private static final String FIND_BY_ID_FOR_UPDATE = """
            SELECT id, student_id, course_id, term_id, credits_snapshot,
                   assessment_type, score_value, grade_point, version
            FROM grade_record
            WHERE id = ?
            FOR UPDATE
            """;
    private static final String INSERT_GRADE = """
            INSERT INTO grade_record(student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by)
            VALUES(?,?,?,?,?,?,?,?)
            """;
    private static final String UPDATE_GRADE_IF_VERSION = """
            UPDATE grade_record
            SET student_id=?,course_id=?,term_id=?,credits_snapshot=?,assessment_type=?,score_value=?,grade_point=?,version=version+1
            WHERE id=? AND version=?
            """;
    private static final String DELETE_GRADE_IF_VERSION = "DELETE FROM grade_record WHERE id=? AND version=?";
    private static final String EXISTS_BY_KEY = "SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?";

    private final JdbcTemplate jdbc;

    public JdbcGradeRecordRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long classIdForStudent(long studentId) {
        return jdbc.queryForObject("SELECT class_id FROM student_profile WHERE id=?", Long.class, studentId);
    }

    @Override
    public void lockStudentProfiles(List<Long> studentIds) {
        for (long studentId : studentIds.stream().distinct().sorted().toList()) {
            jdbc.queryForObject("SELECT id FROM student_profile WHERE id=? FOR UPDATE", Long.class, studentId);
        }
    }

    @Override
    public void lockClasses(List<Long> classIds) {
        for (long classId : classIds.stream().distinct().sorted().toList()) {
            jdbc.queryForObject("SELECT id FROM academic_class WHERE id=? FOR UPDATE", Long.class, classId);
        }
    }

    @Override
    public void requireCourseExists(long courseId) {
        jdbc.queryForObject("SELECT id FROM course_catalog WHERE id=?", Long.class, courseId);
    }

    @Override
    public BigDecimal defaultCreditsForCourse(long courseId) {
        return jdbc.queryForObject("SELECT default_credits FROM course_catalog WHERE id=?", BigDecimal.class, courseId);
    }

    @Override
    public void requireTermExists(long termId) {
        jdbc.queryForObject("SELECT id FROM academic_term WHERE id=?", Long.class, termId);
    }

    @Override
    public boolean hasTeacherGradeScope(long teacherAccountId, long studentId, long courseId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM teacher_course_scope tc JOIN staff_class_scope sc ON sc.staff_account_id=tc.teacher_account_id JOIN student_profile s ON s.class_id=sc.class_id WHERE tc.teacher_account_id=? AND tc.course_id=? AND s.id=?",
                Integer.class, teacherAccountId, courseId, studentId);
        return count != null && count > 0;
    }

    @Override
    public boolean existsByStudentCourseTerm(long studentId, long courseId, long termId) {
        Integer count = jdbc.queryForObject(EXISTS_BY_KEY, Integer.class, studentId, courseId, termId);
        return count != null && count > 0;
    }

    @Override
    public boolean insert(GradeRecordWrite grade, long createdBy) {
        try {
            return jdbc.update(INSERT_GRADE, grade.studentId(), grade.courseId(), grade.termId(), grade.creditsSnapshot(),
                    grade.assessmentType(), grade.score(), grade.gradePoint(), createdBy) == 1;
        } catch (DuplicateKeyException duplicate) {
            return false;
        }
    }

    @Override
    public boolean updateIfVersionMatches(long id, long expectedVersion, GradeRecordWrite grade) {
        return jdbc.update(UPDATE_GRADE_IF_VERSION, grade.studentId(), grade.courseId(), grade.termId(), grade.creditsSnapshot(),
                grade.assessmentType(), grade.score(), grade.gradePoint(), id, expectedVersion) == 1;
    }

    @Override
    public boolean deleteIfVersionMatches(long id, long expectedVersion) {
        return jdbc.update(DELETE_GRADE_IF_VERSION, id, expectedVersion) == 1;
    }

    @Override
    public Optional<GradeRecord> findByIdForUpdate(long id) {
        return jdbc.query(FIND_BY_ID_FOR_UPDATE, (rs, rowNum) -> new GradeRecord(
                rs.getLong("id"),
                rs.getLong("student_id"),
                rs.getLong("course_id"),
                rs.getLong("term_id"),
                rs.getBigDecimal("credits_snapshot"),
                rs.getString("assessment_type"),
                rs.getBigDecimal("score_value"),
                rs.getBigDecimal("grade_point"),
                rs.getLong("version")), id).stream().findFirst();
    }

    @Override public Optional<Long> findStudentIdByNumber(String studentNo) {
        try { return Optional.ofNullable(jdbc.queryForObject("SELECT id FROM student_profile WHERE student_no=?", Long.class, studentNo)); }
        catch (EmptyResultDataAccessException missing) { return Optional.empty(); }
    }

    @Override public Optional<Long> findCourseIdByName(String courseName) {
        try { return Optional.ofNullable(jdbc.queryForObject("SELECT id FROM course_catalog WHERE name=?", Long.class, courseName)); }
        catch (EmptyResultDataAccessException missing) { return Optional.empty(); }
    }

    @Override public Optional<Long> findTermIdByCode(String termCode) {
        try { return Optional.ofNullable(jdbc.queryForObject("SELECT id FROM academic_term WHERE code=?", Long.class, termCode)); }
        catch (EmptyResultDataAccessException missing) { return Optional.empty(); }
    }
}
