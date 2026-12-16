package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.dto.ai.AiChartIntent;
import edu.stusystem.mapper.ai.AiChartBlockRepository;
import edu.stusystem.mapper.ai.AiConversationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AiChartHistoryServiceTest {
    private final AiChartBlockRepository blocks = mock(AiChartBlockRepository.class);
    private final AiConversationService conversations = mock(AiConversationService.class);
    private final AiChartService charts = mock(AiChartService.class);
    private final AiChartHistoryService service = new AiChartHistoryService(blocks, conversations, charts);
    private final CurrentUser actor = new CurrentUser(12, "u", "User", "TEACHER", 4, null);
    private final AiCredentialReference credential = mock(AiCredentialReference.class);

    @Test
    void refusesExpiredConversationBeforeLookingUpOrRecreatingChart() {
        UUID conversationId = UUID.randomUUID();
        UUID blockId = UUID.randomUUID();
        doThrow(new ApiException(HttpStatus.GONE, "AI_CONVERSATION_EXPIRED", "会话已过期"))
                .when(conversations).get(actor, credential, conversationId);

        var failure = assertThrows(ApiException.class,
                () -> service.refresh(actor, credential, conversationId, blockId, "127.0.0.1"));

        assertThat(failure.status()).isEqualTo(HttpStatus.GONE);
        assertThat(failure.code()).isEqualTo("AI_CONVERSATION_EXPIRED");
        verifyNoInteractions(blocks, charts);
    }

    @Test
    void hidesMissingOrForeignChartBlockAndDoesNotQueryFacts() {
        UUID conversationId = UUID.randomUUID();
        UUID blockId = UUID.randomUUID();
        when(credential.credentialFingerprint()).thenReturn("fingerprint");
        when(credential.authVersion()).thenReturn(4L);
        when(conversations.get(actor, credential, conversationId)).thenReturn(
                new AiConversationRepository.Conversation(conversationId, 12, 4, "fingerprint",
                        java.time.Instant.now(), java.time.Instant.now(), java.time.Instant.now().plusSeconds(300), 0));
        when(blocks.findOwned(conversationId, blockId, 12)).thenReturn(Optional.empty());

        var failure = assertThrows(ApiException.class,
                () -> service.refresh(actor, credential, conversationId, blockId, "127.0.0.1"));

        assertThat(failure.status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(failure.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        verifyNoInteractions(charts);
    }

    @Test
    void propagatesRefreshFailureWithoutReturningOrReusingAChart() {
        UUID conversationId = UUID.randomUUID();
        UUID blockId = UUID.randomUUID();
        when(credential.credentialFingerprint()).thenReturn("fingerprint");
        when(credential.authVersion()).thenReturn(4L);
        when(conversations.get(actor, credential, conversationId)).thenReturn(
                new AiConversationRepository.Conversation(conversationId, 12, 4, "fingerprint",
                        java.time.Instant.now(), java.time.Instant.now(), java.time.Instant.now().plusSeconds(300), 0));
        when(blocks.findOwned(conversationId, blockId, 12)).thenReturn(Optional.of(
                new AiChartBlockRepository.Block(blockId, conversationId, UUID.randomUUID(), 1,
                        AiChartIntent.ChartType.BAR,
                        AiChartIntent.ChartMetric.RECORD_COUNT,
                        AiChartIntent.ChartGroup.TERM)));
        var unavailable = new ApiException(HttpStatus.CONFLICT, "AI_CHART_INSUFFICIENT_DATA", "当前数据不足");
        when(charts.createForHistory(actor, credential, conversationId, "127.0.0.1",
                AiChartIntent.ChartType.BAR,
                AiChartIntent.ChartMetric.RECORD_COUNT,
                AiChartIntent.ChartGroup.TERM)).thenThrow(unavailable);

        var failure = assertThrows(ApiException.class,
                () -> service.refresh(actor, credential, conversationId, blockId, "127.0.0.1"));

        assertThat(failure).isSameAs(unavailable);
        verify(charts).createForHistory(actor, credential, conversationId, "127.0.0.1",
                AiChartIntent.ChartType.BAR,
                AiChartIntent.ChartMetric.RECORD_COUNT,
                AiChartIntent.ChartGroup.TERM);
        verifyNoMoreInteractions(charts);
    }
}
