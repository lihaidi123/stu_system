package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.dto.ai.AiChartIntent;
import edu.stusystem.dto.ai.AiChartSpec;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.mapper.ai.AiChartBlockRepository;
import edu.stusystem.mapper.ai.AiConversationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AiChartHistoryService {
    private final AiChartBlockRepository blocks;
    private final AiConversationService conversationService;
    private final AiChartService charts;

    public AiChartHistoryService(AiChartBlockRepository blocks, AiConversationService conversationService,
            AiChartService charts) {
        this.blocks = blocks;
        this.conversationService = conversationService;
        this.charts = charts;
    }

    @Transactional
    public void save(CurrentUser actor, AiCredentialReference credential, UUID conversationId, UUID messageId,
            AiChartSpec spec, AiChartIntent intent) {
        save(actor, credential, conversationId, messageId, spec, intent, null);
    }

    @Transactional
    public void save(CurrentUser actor, AiCredentialReference credential, UUID conversationId, UUID messageId,
            AiChartSpec spec, AiChartIntent intent, Long studentId) {
        conversationService.verifyConversation(actor, credential, conversationId);
        if (intent == null || !blocks.insert(spec.chartId(), conversationId, messageId, 1,
                intent.chartType(), intent.metric(), intent.groupBy(), studentId)) {
            throw new ApiException(HttpStatus.CONFLICT, "AI_REQUEST_CONFLICT", "图表结果无法关联到当前会话");
        }
    }

    public List<AiChartBlockRepository.Block> findForMessages(CurrentUser actor, AiCredentialReference credential,
            UUID conversationId, List<AiConversationRepository.Message> messages) {
        conversationService.verifyConversation(actor, credential, conversationId);
        return blocks.findForMessages(messages.stream().map(AiConversationRepository.Message::id).toList());
    }

    public AiChartSpec refresh(CurrentUser actor, AiCredentialReference credential, UUID conversationId,
            UUID blockId, String clientAddress) {
        conversationService.get(actor, credential, conversationId);
        var block = blocks.findOwned(conversationId, blockId, actor.id())
                .orElseThrow(AiChartHistoryService::unavailable);
        if (block.studentId() != null) {
            return charts.createForHistory(actor, credential, conversationId, clientAddress,
                    block.studentId(), block.type(), block.metric(), block.groupBy());
        }
        return charts.createForHistory(actor, credential, conversationId, clientAddress,
                block.type(), block.metric(), block.groupBy());
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.NOT_FOUND, "AI_TARGET_UNAVAILABLE", "图表不存在或已失效");
    }
}
