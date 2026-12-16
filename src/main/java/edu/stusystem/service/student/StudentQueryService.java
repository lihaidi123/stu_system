package edu.stusystem.service.student;
import edu.stusystem.common.ApiException;
import edu.stusystem.mapper.student.StudentQueryMapper;
import edu.stusystem.common.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class StudentQueryService {
    private final StudentQueryMapper students;

    public StudentQueryService(StudentQueryMapper students) {
        this.students = students;
    }

    public Map<String, Object> students(CurrentUser user, int page, int pageSize, String keyword, Long classId) {
        validatePage(page, pageSize);
        var filter = new StudentQueryMapper.StudentFilter(user.role(), user.id(), keyword, classId);
        Long total = students.countStudents(filter);
        var items = students.findStudents(filter, pageSize, (long) (page - 1) * pageSize);
        return pageResult(items, total == null ? 0 : total, page, pageSize);
    }

    public Map<String, Object> studentAdminList(int page, int pageSize, String keyword, Long classId) {
        validatePage(page, pageSize);
        Long total = students.countAdminStudents(keyword, classId);
        var items = students.findAdminStudents(keyword, classId, pageSize, (long) (page - 1) * pageSize);
        return pageResult(items, total == null ? 0 : total, page, pageSize);
    }

    private static void validatePage(int page, int pageSize) {
        if (page < 1 || pageSize < 1 || pageSize > 100) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "page 必须大于0，pageSize 必须在1到100之间");
    }

    private static Map<String, Object> pageResult(List<?> items, long total, int page, int pageSize) {
        return Map.of("items", items, "total", total, "page", page, "pageSize", pageSize);
    }
}
