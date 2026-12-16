package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.ai.AiWriteDraft;
import edu.stusystem.mapper.ai.AiWriteDraftRepository;
import edu.stusystem.service.common.identity.SensitivePasswordVerificationService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AiWriteDraftServiceCancelTest {
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final CurrentUser TEACHER = new CurrentUser(12, "teacher", "Teacher", "TEACHER", 4, null);
    private final AiCredentialBoundedExecutor credentials = mock(AiCredentialBoundedExecutor.class);
    private final SensitivePasswordVerificationService passwords = mock(SensitivePasswordVerificationService.class);
    private final AiWriteDraftRepository repository = mock(AiWriteDraftRepository.class);
    private final AiConversationService conversations = mock(AiConversationService.class);
    private final AiWriteDraftSupport support = mock(AiWriteDraftSupport.class);
    private final AiWriteExecutionTransaction executions = mock(AiWriteExecutionTransaction.class);
    private final AiWriteDraftService service = new AiWriteDraftService(credentials, passwords, repository,
            conversations, support, executions, Clock.fixed(NOW, ZoneOffset.UTC));
    private final AiCredentialReference credential = mock(AiCredentialReference.class);

    @Test
    void cancelsActiveDraftAndInvalidatesConfirmations() {
        UUID draftId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        when(repository.lockOwnedDraft(draftId, 12)).thenReturn(Optional.of(draft(draftId, conversationId, "CONFIRMED")));
        when(repository.cancelDraft(draftId, 12)).thenReturn(true);

        var result = service.cancel(TEACHER, credential, draftId);

        assertThat(result).containsEntry("draftId", draftId.toString())
                .containsEntry("state", "CANCELLED").containsEntry("cancelled", true);
        verify(repository).cancelDraft(draftId, 12);
        verify(repository).invalidateActiveConfirmations(draftId);
        verify(conversations).verifyConversation(TEACHER, credential, conversationId);
        verify(credentials, atLeastOnce()).verifyCurrent(credential);
    }

    @Test
    void cancellingAnAlreadyCancelledDraftIsIdempotent() {
        UUID draftId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        when(repository.lockOwnedDraft(draftId, 12)).thenReturn(Optional.of(draft(draftId, conversationId, "CANCELLED")));

        var result = service.cancel(TEACHER, credential, draftId);

        assertThat(result).containsEntry("state", "CANCELLED").containsEntry("cancelled", true);
        verify(repository, never()).cancelDraft(any(), anyLong());
        verify(repository, never()).invalidateActiveConfirmations(any());
    }

    @Test
    void refusesToCancelExecutedDraft() {
        UUID draftId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        when(repository.lockOwnedDraft(draftId, 12)).thenReturn(Optional.of(draft(draftId, conversationId, "EXECUTED")));

        var failure = assertThrows(ApiException.class, () -> service.cancel(TEACHER, credential, draftId));

        assertThat(failure.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(failure.code()).isEqualTo("AI_WRITE_DRAFT_NOT_CANCELLABLE");
        verify(repository, never()).cancelDraft(any(), anyLong());
        verify(repository, never()).invalidateActiveConfirmations(any());
    }

    @Test
    void hidesForeignOrMissingDraft() {
        UUID draftId = UUID.randomUUID();
        when(repository.lockOwnedDraft(draftId, 12)).thenReturn(Optional.empty());

        var failure = assertThrows(ApiException.class, () -> service.cancel(TEACHER, credential, draftId));

        assertThat(failure.status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(failure.code()).isEqualTo("AI_WRITE_DRAFT_UNAVAILABLE");
        verifyNoInteractions(conversations);
    }

    private static AiWriteDraft draft(UUID draftId, UUID conversationId, String state) {
        return new AiWriteDraft(draftId, 12, 4, "fingerprint", conversationId, "GRADE_UPDATE",
                "{}", "{}", "digest", state, NOW, NOW.plusSeconds(300));
    }
}
