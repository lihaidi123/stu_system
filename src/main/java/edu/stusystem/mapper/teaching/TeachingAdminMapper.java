package edu.stusystem.mapper.teaching;

import java.util.List;
import java.util.Map;

public interface TeachingAdminMapper {
    List<Map<String, Object>> listCatalog(String kind);
    List<Map<String, Object>> teacherCourses(long accountId);
    List<Map<String, Object>> assignedClasses(long accountId);
    List<Map<String, Object>> accounts();
    List<Map<String, Object>> accountExportRows(String keyword, String role, String status);
    List<Map<String, Object>> auditEvents(int limit);
    List<Map<String, Object>> classStatistics(Long departmentId, Integer entryYear);
    String accountRole(long accountId);
    String lockAccountRole(long accountId);
    List<String> teacherCourseScopeIds(long accountId);
    List<String> staffClassScopeIds(long accountId);
    boolean allCoursesExist(List<Long> courseIds);
    boolean allClassesExist(List<Long> classIds);
    void replaceTeacherCourses(long accountId, List<Long> courseIds);
    void replaceStaffClasses(long accountId, List<Long> classIds);
    void assignTeacherCourse(long accountId, long courseId);
    void assignStaffClass(long accountId, long classId);
}
