package edu.stusystem.mapper.grade;

import edu.stusystem.entity.grade.GradeRecord;
import edu.stusystem.entity.grade.GradeRecordWrite;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface GradeRecordRepository {
    boolean lockActiveTeacherAccount(long teacherAccountId);
    long classIdForStudent(long studentId);
    void lockStudentProfiles(List<Long> studentIds);
    void lockClasses(List<Long> classIds);
    void requireCourseExists(long courseId);
    BigDecimal defaultCreditsForCourse(long courseId);
    void requireTermExists(long termId);
    boolean hasTeacherGradeScope(long teacherAccountId, long studentId, long courseId);
    boolean existsByStudentCourseTerm(long studentId, long courseId, long termId);
    boolean insert(GradeRecordWrite grade, long createdBy);
    boolean updateIfVersionMatches(long id, long expectedVersion, GradeRecordWrite grade);
    boolean deleteIfVersionMatches(long id, long expectedVersion);
    Optional<GradeRecord> findByIdForUpdate(long id);
    Optional<Long> findStudentIdByNumber(String studentNo);
    Optional<Long> findCourseIdByName(String courseName);
    Optional<Long> findTermIdByCode(String termCode);
}
