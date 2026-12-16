package edu.stusystem.controller;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.counselor.CounselorService;
import edu.stusystem.service.common.grade.GradeQueryService;
import edu.stusystem.service.student.StudentQueryService;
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
    private final GradeQueryService grades;
    private final StudentQueryService students;
    private final CounselorService counselors;

    public StudentController(GradeQueryService grades, StudentQueryService students, CounselorService counselors) {
        this.grades = grades;
        this.students = students;
        this.counselors = counselors;
    }

    @GetMapping("/students")
    Object students(@AuthenticationPrincipal CurrentUser user,
                    @RequestParam(defaultValue = "1") int page,
                    @RequestParam(defaultValue = "20") int pageSize,
                    @RequestParam(required = false) String keyword,
                    @RequestParam(required = false) Long classId) {
        var result = "COUNSELOR".equals(user.role())
                ? counselors.students(user, page, pageSize, keyword, classId)
                : students.students(user, page, pageSize, keyword, classId);
        return Map.of("success", true, "data", result);
    }

    @GetMapping("/students/{id}/grade-summary")
    Object summary(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id,
                   @RequestParam(required = false) Long termId,
                   @RequestParam(required = false) Long courseId) {
        var result = "COUNSELOR".equals(user.role())
                ? counselors.studentGradeDetail(user, id, termId, courseId)
                : grades.studentGradeDetail(user, id, termId, courseId);
        return Map.of("success", true, "data", result);
    }

    @GetMapping("/me/grades")
    Object myGrades(@AuthenticationPrincipal CurrentUser user,
                    @RequestParam(required = false) Long termId,
                    @RequestParam(defaultValue = "1") int page,
                    @RequestParam(defaultValue = "20") int pageSize) {
        if (!"STUDENT".equals(user.role())) throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅学生可访问");
        return Map.of("success", true, "data", grades.gradePageForStudent(user, termId, page, pageSize));
    }

    @GetMapping("/me/grade-summary")
    Object mySummary(@AuthenticationPrincipal CurrentUser user,
                     @RequestParam(required = false) Long termId,
                     @RequestParam(required = false) Long courseId) {
        if (!"STUDENT".equals(user.role())) throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅学生可访问");
        return Map.of("success", true, "data", grades.studentGradeDetail(user, user.studentId(), termId, courseId));
    }
}
