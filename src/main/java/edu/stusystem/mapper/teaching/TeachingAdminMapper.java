package edu.stusystem.mapper.teaching;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

public interface TeachingAdminMapper {
    record ScopeOptionsAccount(String role, long authVersion, Long studentId) { }

    List<Map<String, Object>> listCatalog(@Param("kind") String kind);
    long countCatalog(@Param("kind") String kind, @Param("keyword") String keyword, @Param("departmentId") Long departmentId,
                      @Param("entryYear") Integer entryYear, @Param("academicYear") String academicYear);
    List<Map<String, Object>> catalogPage(@Param("kind") String kind, @Param("keyword") String keyword,
                                          @Param("departmentId") Long departmentId, @Param("entryYear") Integer entryYear,
                                          @Param("academicYear") String academicYear, @Param("limit") int limit,
                                          @Param("offset") long offset);
    Map<String, Object> catalogItem(@Param("kind") String kind, @Param("id") long id, @Param("lock") boolean lock);
    boolean catalogNameTaken(@Param("kind") String kind, @Param("id") long id, @Param("name") String name);
    boolean catalogDepartmentExists(long id);
    int catalogReferenceCount(@Param("kind") String kind, @Param("id") long id);
    int studentsWithDifferentDepartment(@Param("classId") long classId, @Param("departmentId") long departmentId);
    void updateCatalogDepartment(@Param("id") long id, @Param("name") String name);
    void updateCatalogClass(@Param("id") long id, @Param("name") String name, @Param("entryYear") int entryYear, @Param("departmentId") long departmentId);
    void updateCatalogCourse(@Param("id") long id, @Param("name") String name, @Param("credits") java.math.BigDecimal credits, @Param("departmentId") long departmentId);
    void updateCatalogTerm(@Param("id") long id, @Param("name") String name, @Param("academicYear") String academicYear, @Param("termOrder") int termOrder);
    int deleteCatalog(@Param("kind") String kind, @Param("id") long id);
    List<Map<String, Object>> teacherCourses(long accountId);
    List<Map<String, Object>> assignedClasses(long accountId);
    ScopeOptionsAccount lockScopeOptionsAccount(long accountId);
    long countAccounts(@Param("keyword") String keyword, @Param("role") String role, @Param("status") String status);
    List<Map<String, Object>> accountPage(@Param("keyword") String keyword, @Param("role") String role, @Param("status") String status, @Param("limit") int limit, @Param("offset") long offset);
    List<Map<String, Object>> accountExportRows(@Param("keyword") String keyword, @Param("role") String role, @Param("status") String status);
    List<Map<String, Object>> auditEvents(int limit);
    List<Map<String, Object>> classStatistics(@Param("departmentId") Long departmentId, @Param("entryYear") Integer entryYear);
    String accountRole(long accountId);
    String lockAccountRole(long accountId);
    List<String> teacherCourseScopeIds(long accountId);
    List<String> staffClassScopeIds(long accountId);
    boolean allCoursesExist(List<Long> courseIds);
    boolean allClassesExist(List<Long> classIds);
    Long lockCourseId(long id);
    Long lockClassId(long id);
    void replaceTeacherCourses(long accountId);
    void replaceStaffClasses(long accountId);
    void assignTeacherCourse(long accountId, long courseId);
    void assignStaffClass(long accountId, long classId);
}
