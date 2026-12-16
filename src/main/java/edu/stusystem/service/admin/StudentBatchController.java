package edu.stusystem.service.admin;

import edu.stusystem.common.CurrentUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/students")
@PreAuthorize("hasRole('ADMIN')")
public class StudentBatchController {
    private final StudentService students;

    public StudentBatchController(StudentService students) {
        this.students = students;
    }

    @PostMapping("/batch")
    Object createBatch(@AuthenticationPrincipal CurrentUser user, @RequestBody List<Map<String,Object>> items) {
        return Map.of("success", true, "data", students.addStudentsBatch(user, items));
    }
}
