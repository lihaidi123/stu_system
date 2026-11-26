package edu.stusystem.mapper.student;

import edu.stusystem.entity.student.StudentProfile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class JdbcStudentProfileRepository implements StudentProfileRepository {
    private static final String PROFILE_COLUMNS = "id,student_no,full_name,gender,department_id,class_id,major,account_id";
    private final JdbcTemplate jdbc;

    public JdbcStudentProfileRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<StudentProfile> findById(long id) {
        return jdbc.query("SELECT " + PROFILE_COLUMNS + " FROM student_profile WHERE id=?", this::map, id)
                .stream().findFirst();
    }

    @Override
    public Optional<StudentProfile> findByIdForUpdate(long id) {
        return jdbc.query("SELECT " + PROFILE_COLUMNS + " FROM student_profile WHERE id=? FOR UPDATE", this::map, id)
                .stream().findFirst();
    }

    @Override
    public Optional<StudentProfile> findByStudentNo(String studentNo) {
        return jdbc.query("SELECT " + PROFILE_COLUMNS + " FROM student_profile WHERE student_no=?", this::map, studentNo)
                .stream().findFirst();
    }

    @Override
    public boolean existsByStudentNo(String studentNo, Long exceptId) {
        Integer count = exceptId == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no=?", Integer.class, studentNo)
                : jdbc.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no=? AND id<>?", Integer.class, studentNo, exceptId);
        return count != null && count > 0;
    }

    @Override
    public Long findClassDepartmentId(long classId) {
        return jdbc.query("SELECT department_id FROM academic_class WHERE id=?", rs -> rs.next() ? rs.getLong(1) : null, classId);
    }

    @Override
    public void lockClass(long classId) {
        jdbc.queryForObject("SELECT id FROM academic_class WHERE id=? FOR UPDATE", Long.class, classId);
    }

    @Override
    public java.util.List<Long> findGradeTermIds(long studentId) {
        return jdbc.queryForList("SELECT DISTINCT term_id FROM grade_record WHERE student_id=? ORDER BY term_id", Long.class, studentId);
    }

    @Override
    public void insert(StudentProfile profile) {
        jdbc.update("INSERT INTO student_profile(student_no,full_name,gender,department_id,class_id,major) VALUES(?,?,?,?,?,?)",
                profile.studentNo(), profile.fullName(), profile.gender(), profile.departmentId(), profile.classId(), profile.major());
    }

    @Override
    public int update(StudentProfile profile) {
        return jdbc.update("UPDATE student_profile SET student_no=?,full_name=?,gender=?,department_id=?,class_id=?,major=? WHERE id=?",
                profile.studentNo(), profile.fullName(), profile.gender(), profile.departmentId(), profile.classId(), profile.major(), profile.id());
    }

    @Override
    public int updateAccountIdentity(long accountId, String businessNo, String realName) {
        return jdbc.update("UPDATE iam_account SET business_no=?,real_name=?,auth_version=auth_version+1 WHERE id=? AND role='STUDENT'",
                businessNo, realName, accountId);
    }

    @Override
    public int updateProfileAccount(long studentId, Long accountId) {
        return jdbc.update("UPDATE student_profile SET account_id=? WHERE id=?", accountId, studentId);
    }

    @Override
    public int delete(long id) {
        return jdbc.update("DELETE FROM student_profile WHERE id=?", id);
    }

    @Override
    public int countGrades(long studentId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=?", Integer.class, studentId);
    }

    @Override
    public void deleteDerivedRows(long studentId) {
        jdbc.update("DELETE FROM student_term_summary WHERE student_id=?", studentId);
        jdbc.update("DELETE FROM class_term_ranking WHERE student_id=?", studentId);
    }

    @Override
    public void lockAccount(long accountId) {
        jdbc.queryForObject("SELECT id FROM iam_account WHERE id=? FOR UPDATE", Long.class, accountId);
    }

    @Override
    public Optional<AccountBinding> findAccountBinding(long accountId) {
        return jdbc.query("SELECT role,student_id FROM iam_account WHERE id=?",
                (rs, rowNum) -> new AccountBinding(rs.getString("role"), rs.getObject("student_id", Long.class)), accountId)
                .stream().findFirst();
    }

    @Override
    public int clearAccountBinding(long accountId, long studentId) {
        return jdbc.update("UPDATE iam_account SET student_id=NULL,auth_version=auth_version+1 WHERE id=? AND student_id=?", accountId, studentId);
    }

    @Override
    public int bindAccount(long accountId, long studentId) {
        return jdbc.update("UPDATE iam_account SET student_id=?,auth_version=auth_version+1 WHERE id=?", studentId, accountId);
    }

    private StudentProfile map(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new StudentProfile(rs.getLong("id"), rs.getString("student_no"), rs.getString("full_name"),
                rs.getString("gender"), rs.getLong("department_id"), rs.getLong("class_id"),
                rs.getString("major"), rs.getObject("account_id", Long.class));
    }
}
