package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.mapper.ai.AiConversationRepository;
import edu.stusystem.service.common.ai.AiConversationService;
import edu.stusystem.service.common.ai.AiChartHistoryService;
import edu.stusystem.service.common.ai.AiActiveStreamRegistry;
import edu.stusystem.service.common.ai.AiWriteDraftService;
import edu.stusystem.service.common.ai.AiMessageSafetyGuard;
import edu.stusystem.service.common.ai.AiScopeFingerprint;
import edu.stusystem.service.common.scope.QueryScopeGuard;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/ai/assistant/conversations")
public class AiConversationController {
    private final AiConversationService conversations;
    private final AiChartHistoryService chartHistory;
    private final AiWriteDraftService writeDrafts;
    private final AiActiveStreamRegistry activeStreams;
    private final AiMessageSafetyGuard messageSafety;
    private final QueryScopeGuard queryScopes;
    public AiConversationController(AiConversationService conversations, AiChartHistoryService chartHistory,
                                    AiWriteDraftService writeDrafts, AiActiveStreamRegistry activeStreams,
                                    AiMessageSafetyGuard messageSafety, QueryScopeGuard queryScopes) {
        this.conversations = conversations;
        this.chartHistory = chartHistory;
        this.writeDrafts = writeDrafts;
        this.activeStreams = activeStreams;
        this.messageSafety = messageSafety;
        this.queryScopes = queryScopes;
    }

    @PostMapping
    public Map<String, Object> create(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        return Map.of("success", true, "data", view(conversations.create(user, credential(request))));
    }

    @GetMapping
    public Map<String, Object> list(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        List<Map<String, Object>> items = conversations.list(user, credential(request)).stream().map(AiConversationController::view).toList();
        return Map.of("success", true, "data", Map.of("items", items));
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request, HttpServletResponse response, @PathVariable UUID id) {
        noStore(response);
        var conversation = conversations.get(user, credential(request), id);
        var storedMessages = conversations.messages(user, credential(request), id);
        var charts = chartHistory.findForMessages(user, credential(request), id, storedMessages);
        String currentScopeHash = currentScopeHash(user);
        boolean adminScope = "ADMIN".equals(user.role());
        var messages = storedMessages.stream().map(message -> {
            var messageCharts = charts.stream().filter(block -> block.messageId().equals(message.id())).toList();
            boolean scopedQuery = messageSafety.requiresScopedQuery(message.intentText());
            boolean scopeMatches = currentScopeHash != null
                    && currentScopeHash.equals(message.responseScopeHash());
            boolean replayAllowed = messageCharts.isEmpty() && (!scopedQuery || adminScope || scopeMatches);
            var view = new java.util.LinkedHashMap<String, Object>(messageView(message, replayAllowed));
            if (!replayAllowed && message.responseText() != null && !message.responseText().isBlank()) {
                view.put("responseHidden", true);
            }
            view.put("chartBlocks", messageCharts.stream()
                    .map(block -> Map.of("blockId", block.id().toString(), "blockOrder", block.order())).toList());
            return view;
        }).toList();
        var data = new java.util.LinkedHashMap<String, Object>(view(conversation));
        data.put("messages", messages);
        data.put("writeDrafts", writeDrafts.listForConversation(user, credential(request), id));
        return Map.of("success", true, "data", data);
    }

    @GetMapping("/{id}/charts/{blockId}")
    public Map<String, Object> refreshChart(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request,
            HttpServletResponse response, @PathVariable UUID id, @PathVariable UUID blockId) {
        noStore(response);
        return Map.of("success", true, "data", chartHistory.refresh(user, credential(request), id, blockId, request.getRemoteAddr()));
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request, HttpServletResponse response, @PathVariable UUID id) {
        noStore(response);
        // Verify ownership before using the active-stream registry as a cancellation control.
        conversations.get(user, credential(request), id);
        try (var deletion = activeStreams.beginConversationDeletion(user.id(), id)) {
            conversations.delete(user, credential(request), id);
        }
        return Map.of("success", true, "data", Map.of("deleted", true));
    }

    private static AiCredentialReference credential(HttpServletRequest request) {
        Object value = request.getAttribute(AiCredentialReference.class.getName());
        return value instanceof AiCredentialReference reference ? reference : null;
    }
    private static void noStore(HttpServletResponse response) { response.setHeader("Cache-Control", "no-store"); }
    private String currentScopeHash(CurrentUser user) {
        if (queryScopes == null) return null;
        try {
            var snapshot = queryScopes.open(user);
            return AiScopeFingerprint.of(snapshot.user(), snapshot.keys());
        } catch (RuntimeException unavailable) {
            // Fail closed: if the current scope cannot be read, do not replay scoped answers.
            return null;
        }
    }
    private static Map<String, Object> view(AiConversationRepository.Conversation value) {
        return Map.of("conversationId", value.id().toString(), "title", value.title(), "createdAt", value.createdAt().toString(),
                "lastActivityAt", value.lastActivityAt().toString(), "expiresAt", value.expiresAt().toString(),
                "messageCount", value.version());
    }
    private static Map<String, Object> messageView(AiConversationRepository.Message value, boolean responseReplayAllowed) {
        var view = new java.util.LinkedHashMap<String, Object>();
        view.put("messageId", value.id().toString());
        view.put("role", value.role());
        view.put("status", value.status());
        view.put("sequence", value.sequence());
        view.put("text", value.intentText());
        view.put("responseText", responseReplayAllowed ? value.responseText() : null);
        return view;
    }
}
