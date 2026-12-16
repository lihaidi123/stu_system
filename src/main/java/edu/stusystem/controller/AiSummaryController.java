package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.dto.ai.AiSummaryExplanationRequest;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.ai.AiSummarySnapshotService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/ai/assistant")
public class AiSummaryController {
    private final AiSummarySnapshotService snapshots;

    public AiSummaryController(AiSummarySnapshotService snapshots) { this.snapshots = snapshots; }

    @GetMapping("/summary")
    public Map<String, Object> summary(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request,
            HttpServletResponse response, @RequestParam(required = false) Long termId,
            @RequestParam(required = false) Long classId, @RequestParam(required = false) Long courseId) {
        response.setHeader("Cache-Control", "no-store");
        var data = snapshots.create(user, credential(request), termId, classId, courseId);
        return Map.of("success", true, "data", data);
    }

    @PostMapping("/summary/explanation")
    public Map<String, Object> explanation(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request,
            HttpServletResponse response, @Valid @RequestBody AiSummaryExplanationRequest body) {
        response.setHeader("Cache-Control", "no-store");
        String text = snapshots.explain(user, credential(request), body.snapshotId(), request.getRemoteAddr());
        return Map.of("success", true, "data", Map.of("snapshotId", body.snapshotId().toString(), "text", text));
    }

    private static AiCredentialReference credential(HttpServletRequest request) {
        Object value = request.getAttribute(AiCredentialReference.class.getName());
        return value instanceof AiCredentialReference reference ? reference : null;
    }
}
