package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.dto.ai.AiChatRequest;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.ai.AiChatService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/ai/assistant")
public class AiChatController {
    private final AiChatService chat;
    public AiChatController(AiChatService chat) { this.chat = chat; }

    @PostMapping(value = "/stream", produces = "text/event-stream")
    public SseEmitter stream(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request,
            HttpServletResponse response, @Valid @RequestBody AiChatRequest body) {
        response.setHeader("Cache-Control", "no-store");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("text/event-stream;charset=UTF-8");
        return chat.stream(user, credential(request), body, request.getRemoteAddr());
    }

    @PostMapping("/requests/{clientRequestId}/cancel")
    public Map<String, Object> cancel(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request,
            HttpServletResponse response, @PathVariable String clientRequestId) {
        response.setHeader("Cache-Control", "no-store");
        return Map.of("success", true, "data", Map.of("cancelled", chat.cancel(user, credential(request), clientRequestId)));
    }

    private static AiCredentialReference credential(HttpServletRequest request) {
        Object value = request.getAttribute(AiCredentialReference.class.getName());
        return value instanceof AiCredentialReference reference ? reference : null;
    }
}
