package edu.stusystem.mapper.teaching;

public interface TeachingDataMapper {
    boolean departmentNameExists(String name);
    void insertDepartment(String name);
    boolean departmentExists(long departmentId);
    boolean classNameExists(String name);
    boolean courseNameExists(String name);
    void insertClass(String name, Object entryYear, Object departmentId);
    boolean termCodeExists(String code);
    boolean termOrderExists(String academicYear, int termOrder);
    void insertTerm(String code, String name, String academicYear, Object termOrder);
    void insertCourse(String name, Object defaultCredits, Object departmentId);
    void insertTeacherCourseScope(long accountId, Object courseId);
    void insertStaffClassScope(long accountId, Object classId);
}
