package edu.stusystem.mapper.student;

import edu.stusystem.entity.student.StudentProfile;

import java.util.Optional;

public interface StudentProfileRepository {
    Optional<StudentProfile> findById(long id);
    Optional<StudentProfile> findByIdForUpdate(long id);
    java.util.List<StudentProfile> findByIdsForUpdate(java.util.List<Long> ids);
    java.util.List<StudentProfile> findUnboundForUpdate(int limit);
    Optional<StudentProfile> findByStudentNo(String studentNo);
    boolean existsByStudentNo(String studentNo, Long exceptId);
    Long findClassDepartmentId(long classId);
    void lockClass(long classId);
    java.util.List<Long> findGradeTermIds(long studentId);
    void insert(StudentProfile profile);
    int update(StudentProfile profile);
    int updateAccountIdentity(long accountId, String businessNo, String realName);
    int updateProfileAccount(long studentId, Long accountId);
    int delete(long id);
    int countGrades(long studentId);
    void deleteDerivedRows(long studentId);
    void lockAccount(long accountId);
    Optional<AccountBinding> findAccountBinding(long accountId);
    int clearAccountBinding(long accountId, long studentId);
    int bindAccount(long accountId, long studentId);

    record AccountBinding(String role, Long studentId) { }
}
