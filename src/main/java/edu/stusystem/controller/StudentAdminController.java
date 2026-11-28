package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.student.StudentQueryService;
import edu.stusystem.service.admin.StudentService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/students")
@PreAuthorize("hasRole('ADMIN')")
public class StudentAdminController {
    private final StudentQueryService studentQueries;
    private final StudentService students;

    public StudentAdminController(StudentQueryService studentQueries, StudentService students) {
        this.studentQueries = studentQueries;
        this.students = students;
    }

    @GetMapping
    Object list(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize,
                @RequestParam(required = false) String keyword, @RequestParam(required = false) Long classId) {
        return envelope(studentQueries.studentAdminList(page, pageSize, keyword, classId));
    }

    @PostMapping("/batch")
    Object createBatch(@AuthenticationPrincipal CurrentUser user, @RequestBody List<Map<String,Object>> items) {
        return envelope(students.addStudentsBatch(user, items));
    }

    @PatchMapping("/{id}")
    Object update(@AuthenticationPrincipal CurrentUser user, @PathVariable long id, @RequestBody Map<String,Object> body) {
        return envelope(students.updateStudent(user, id, body));
    }

    @DeleteMapping("/{id}")
    Object delete(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) { return envelope(students.deleteStudent(user, id)); }

    @PutMapping("/{id}/account")
    Object bindAccount(@AuthenticationPrincipal CurrentUser user, @PathVariable long id, @RequestBody Map<String,Object> body) {
        return envelope(students.bindStudentAccount(user, id, body));
    }

    private static Object envelope(Object data) { return Map.of("success", true, "data", data); }
}
