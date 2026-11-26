package edu.stusystem.controller;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.DomainService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class StudentController {
    private final DomainService domain;

    public StudentController(DomainService domain) {
        this.domain = domain;
    }

    @GetMapping("/students")
    Object students(@AuthenticationPrincipal CurrentUser user,
                    @RequestParam(defaultValue = "1") int page,
                    @RequestParam(defaultValue = "20") int pageSize,
                    @RequestParam(required = false) String keyword,
                    @RequestParam(required = false) Long classId) {
        return Map.of("success", true, "data", domain.students(user, page, pageSize, keyword, classId));
    }

    @GetMapping("/students/{id}/grade-summary")
    Object summary(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id,
                   @RequestParam(required = false) Long termId,
                   @RequestParam(required = false) Long courseId) {
        return Map.of("success", true, "data", domain.studentGradeDetail(user, id, termId, courseId));
    }

    @GetMapping("/me/grades")
    Object myGrades(@AuthenticationPrincipal CurrentUser user,
                    @RequestParam(required = false) Long termId,
                    @RequestParam(defaultValue = "1") int page,
                    @RequestParam(defaultValue = "20") int pageSize) {
        if (!"STUDENT".equals(user.role())) throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅学生可访问");
        return Map.of("success", true, "data", domain.gradePageForStudent(user, termId, page, pageSize));
    }

    @GetMapping("/me/grade-summary")
    Object mySummary(@AuthenticationPrincipal CurrentUser user,
                     @RequestParam(required = false) Long termId,
                     @RequestParam(required = false) Long courseId) {
        return Map.of("success", true, "data", domain.studentGradeDetail(user, user.studentId(), termId, courseId));
    }
}
