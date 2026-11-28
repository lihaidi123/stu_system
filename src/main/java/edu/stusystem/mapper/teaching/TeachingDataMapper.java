package edu.stusystem.mapper.teaching;

public interface TeachingDataMapper {
    void insertDepartment(String name);
    void insertClass(String name, Object entryYear, Object departmentId);
    void insertTerm(String code, String name, String academicYear, Object termOrder);
    void insertCourse(String name, Object defaultCredits, Object departmentId);
    void insertTeacherCourseScope(long accountId, Object courseId);
    void insertStaffClassScope(long accountId, Object classId);
}
