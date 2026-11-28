package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.counselor.CounselorService;
import edu.stusystem.service.common.grade.GradeQueryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {
    private final GradeQueryService grades;
    private final CounselorService counselors;

    public AnalyticsController(GradeQueryService grades, CounselorService counselors) {
        this.grades = grades;
        this.counselors = counselors;
    }

    @GetMapping("/overview")
    Object overview(@AuthenticationPrincipal CurrentUser user,
                    @RequestParam(required = false) Long termId,
                    @RequestParam(required = false) Long classId,
                    @RequestParam(required = false) Long courseId) {
        var result = "COUNSELOR".equals(user.role())
                ? counselors.analyticsOverview(user, termId, classId, courseId)
                : grades.analyticsOverview(user, termId, classId, courseId);
        return Map.of("success", true, "data", result);
    }
}
