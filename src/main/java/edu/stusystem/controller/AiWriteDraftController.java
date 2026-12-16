package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.ai.AiWriteDraftService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/ai/assistant/write-drafts")
public class AiWriteDraftController {
    private final AiWriteDraftService drafts;

    public AiWriteDraftController(AiWriteDraftService drafts) {
        this.drafts = drafts;
    }

    @org.springframework.web.bind.annotation.GetMapping("/{id}")
    public Map<String, Object> get(@AuthenticationPrincipal CurrentUser actor, HttpServletRequest request,
            HttpServletResponse response, @PathVariable UUID id) {
        response.setHeader("Cache-Control", "no-store");
        return Map.of("success", true, "data", drafts.get(actor, credential(request), id));
    }

    @PostMapping("/{id}/confirmations")
    public Map<String, Object> confirm(@AuthenticationPrincipal CurrentUser actor,
            HttpServletRequest request, HttpServletResponse response, @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        response.setHeader("Cache-Control", "no-store");
        AiWriteDraftService.requireGradeWriter(actor);
        if (body == null || !body.keySet().equals(Set.of("currentPassword"))) {
            throw new edu.stusystem.common.ApiException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "AI_WRITE_INVALID_CONFIRMATION", "密码确认请求格式无效");
        }
        Object password = body.get("currentPassword");
        return Map.of("success", true, "data", drafts.confirm(actor, credential(request), id,
                password == null ? null : password.toString()));
    }

    @PostMapping("/{id}/cancel")
    public Map<String, Object> cancel(@AuthenticationPrincipal CurrentUser actor,
            HttpServletRequest request, HttpServletResponse response, @PathVariable UUID id) {
        response.setHeader("Cache-Control", "no-store");
        AiWriteDraftService.requireGradeWriter(actor);
        return Map.of("success", true, "data", drafts.cancel(actor, credential(request), id));
    }

    @PutMapping("/{id}/details")
    public Map<String, Object> completeDetails(@AuthenticationPrincipal CurrentUser actor,
            HttpServletRequest request, HttpServletResponse response, @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        response.setHeader("Cache-Control", "no-store");
        AiWriteDraftService.requireGradeWriter(actor);
        return Map.of("success", true, "data", drafts.completeDetails(actor, credential(request), id, body));
    }

    @PostMapping("/{id}/execute")
    public Map<String, Object> execute(@AuthenticationPrincipal CurrentUser actor,
            HttpServletRequest request, HttpServletResponse response, @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        response.setHeader("Cache-Control", "no-store");
        AiWriteDraftService.requireGradeWriter(actor);
        if (body == null || !(body.keySet().equals(Set.of("confirmationToken", "requestId"))
                || body.keySet().equals(Set.of("confirmationToken", "requestId", "temporaryPassword")))) {
            throw new edu.stusystem.common.ApiException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "AI_WRITE_INVALID_CONFIRMATION", "变更执行请求格式无效");
        }
        Object token = body.get("confirmationToken");
        Object requestId = body.get("requestId");
        return Map.of("success", true, "data", drafts.execute(actor, credential(request), id,
                token == null ? null : token.toString(), requestId == null ? null : requestId.toString(),
                body.get("temporaryPassword") == null ? null : body.get("temporaryPassword").toString()));
    }

    private static AiCredentialReference credential(HttpServletRequest request) {
        Object value = request.getAttribute(AiCredentialReference.class.getName());
        return value instanceof AiCredentialReference reference ? reference : null;
    }
}
