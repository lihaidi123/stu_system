package edu.stusystem.mapper.student;

import java.util.List;
import java.util.Map;

public interface StudentQueryMapper {
    record StudentFilter(String role, long accountId, String keyword, Long classId) { }

    Long countStudents(StudentFilter filter);
    List<Map<String, Object>> findStudents(StudentFilter filter, int limit, long offset);
    Long countAdminStudents(String keyword, Long classId);
    List<Map<String, Object>> findAdminStudents(String keyword, Long classId, int limit, long offset);
}
