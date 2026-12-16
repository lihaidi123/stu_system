package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.dto.ai.AiChartIntent;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.ai.AiChartService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/ai/assistant/charts")
public class AiChartController {
    private final AiChartService charts;

    public AiChartController(AiChartService charts) { this.charts = charts; }

    @PostMapping
    public Map<String, Object> create(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request,
            HttpServletResponse response, @Valid @RequestBody AiChartIntent intent) {
        response.setHeader("Cache-Control", "no-store");
        return Map.of("success", true, "data", charts.create(user, credential(request), intent, request.getRemoteAddr()));
    }

    @GetMapping("/{chartId}")
    public Map<String, Object> refresh(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request,
            HttpServletResponse response, @PathVariable UUID chartId) {
        response.setHeader("Cache-Control", "no-store");
        return Map.of("success", true, "data", charts.refresh(user, credential(request), chartId, request.getRemoteAddr()));
    }

    private static AiCredentialReference credential(HttpServletRequest request) {
        Object value = request.getAttribute(AiCredentialReference.class.getName());
        return value instanceof AiCredentialReference reference ? reference : null;
    }
}
