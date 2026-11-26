package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.DomainService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {
    private final DomainService domain;

    public AnalyticsController(DomainService domain) {
        this.domain = domain;
    }

    @GetMapping("/overview")
    Object overview(@AuthenticationPrincipal CurrentUser user,
                    @RequestParam(required = false) Long termId,
                    @RequestParam(required = false) Long classId,
                    @RequestParam(required = false) Long courseId) {
        return Map.of("success", true, "data", domain.analyticsOverview(user, termId, classId, courseId));
    }
}
