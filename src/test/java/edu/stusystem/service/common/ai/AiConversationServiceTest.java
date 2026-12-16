package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.ai.AiMessageStatus;
import edu.stusystem.mapper.ai.AiConversationRepository;
import edu.stusystem.service.common.identity.IdentityService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AiConversationServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");
    private static final CurrentUser USER = new CurrentUser(12, "u", "User", "TEACHER", 4, null);
    private final IdentityService identity = mock(IdentityService.class);
    private final AiConversationRepository repository = mock(AiConversationRepository.class);
    private final AiConversationService service = new AiConversationService(identity, repository, Clock.fixed(NOW, ZoneOffset.UTC));
    private final AiCredentialReference credential = mock(AiCredentialReference.class);

    AiConversationServiceTest() {
        when(credential.accountId()).thenReturn(12L);
        when(credential.authVersion()).thenReturn(4L);
        when(credential.role()).thenReturn("TEACHER");
        when(credential.credentialFingerprint()).thenReturn("fingerprint");
        when(credential.isCurrent(identity, NOW)).thenReturn(true);
    }

    @Test
    void createsBoundConversationOnlyAfterRecheckingCredential() {
        when(repository.countActive(12, NOW)).thenReturn(0L);
        when(repository.create(any(), eq(12L), eq(4L), anyString(), eq(NOW), any())).thenAnswer(call ->
                new AiConversationRepository.Conversation(call.getArgument(0), 12, 4,
                        call.getArgument(3), NOW, NOW, call.getArgument(5), 0));
        var created = service.create(USER, credential);
        assertThat(created.ownerAccountId()).isEqualTo(12);
        verify(credential).isCurrent(identity, NOW);
    }

    @Test
    void refusesCreationWhenCredentialIsRevokedOrStateCannotBeRead() {
        when(credential.isCurrent(identity, NOW)).thenReturn(false);
        assertThat(assertThrows(ApiException.class, () -> service.create(USER, credential)).status()).isEqualTo(HttpStatus.UNAUTHORIZED);
        when(credential.isCurrent(identity, NOW)).thenThrow(new DataAccessResourceFailureException("db unavailable"));
        var unavailable = assertThrows(ApiException.class, () -> service.create(USER, credential));
        assertThat(unavailable.code()).isEqualTo("AUTH_STATE_UNAVAILABLE");
        verifyNoInteractions(repository);
    }

    @Test
    void capsActiveSessionsAndHidesForeignOwners() {
        when(repository.countActive(12, NOW)).thenReturn(50L);
        assertThat(assertThrows(ApiException.class, () -> service.create(USER, credential)).code()).isEqualTo("AI_LIMIT_EXCEEDED");
        UUID id = UUID.randomUUID();
        when(repository.findOwned(id, 12)).thenReturn(Optional.empty());
        var missing = assertThrows(ApiException.class, () -> service.get(USER, credential, id));
        assertThat(missing.status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(missing.code()).isEqualTo("AI_CONVERSATION_UNAVAILABLE");
    }

    @Test
    void historyBelongsToTheAccountAcrossLoginCredentials() {
        UUID conversationId = UUID.randomUUID();
        var active = new AiConversationRepository.Conversation(conversationId, 12, 4, "old-fingerprint", "旧标题", NOW,
                NOW.minusSeconds(10), NOW.plusSeconds(1000), 2);
        var newCredential = mock(AiCredentialReference.class);
        when(newCredential.accountId()).thenReturn(12L);
        when(newCredential.authVersion()).thenReturn(4L);
        when(newCredential.role()).thenReturn("TEACHER");
        when(newCredential.credentialFingerprint()).thenReturn("new-fingerprint");
        when(newCredential.isCurrent(identity, NOW)).thenReturn(true);
        when(repository.findActive(12, NOW, 50)).thenReturn(List.of(active));
        when(repository.findOwned(conversationId, 12)).thenReturn(Optional.of(active));

        assertThat(service.list(USER, newCredential)).extracting(AiConversationRepository.Conversation::id)
                .containsExactly(conversationId);
        assertThat(service.get(USER, newCredential, conversationId).title()).isEqualTo("旧标题");
        assertThat(service.hasGeneratedTitle(USER, newCredential, conversationId)).isTrue();
        when(repository.findMessageByRequest(conversationId, "request-new")).thenReturn(Optional.of(
                new AiConversationRepository.Message(UUID.randomUUID(), conversationId, "request-new", "USER",
                        "QUEUED", 3, "继续")));
        assertThat(service.beginMessage(USER, newCredential, conversationId, "request-new", "继续").sequence()).isEqualTo(3);
        verify(repository, atLeastOnce()).findOwned(conversationId, 12);
        verify(repository).findActive(12, NOW, 50);
    }

    @Test
    void continuesHistoryAfterPasswordChangeWithANewCredentialVersion() {
        UUID conversationId = UUID.randomUUID();
        CurrentUser upgraded = new CurrentUser(12, "u", "User", "TEACHER", 5, null);
        var newCredential = mock(AiCredentialReference.class);
        when(newCredential.accountId()).thenReturn(12L);
        when(newCredential.authVersion()).thenReturn(5L);
        when(newCredential.role()).thenReturn("TEACHER");
        when(newCredential.credentialFingerprint()).thenReturn("post-password-fingerprint");
        when(newCredential.isCurrent(identity, NOW)).thenReturn(true);
        var active = new AiConversationRepository.Conversation(conversationId, 12, 4, "old-fingerprint", "旧标题", NOW,
                NOW.minusSeconds(10), NOW.plusSeconds(1000), 1);
        when(repository.findOwned(conversationId, 12)).thenReturn(Optional.of(active));

        assertThat(service.get(upgraded, newCredential, conversationId).title()).isEqualTo("旧标题");
        when(repository.findMessageByRequest(conversationId, "after-password")).thenReturn(Optional.of(
                new AiConversationRepository.Message(UUID.randomUUID(), conversationId, "after-password", "USER",
                        "QUEUED", 2, "继续")));
        assertThat(service.beginMessage(upgraded, newCredential, conversationId, "after-password", "继续").sequence())
                .isEqualTo(2);
    }

    @Test
    void rejectsExpiredConversationAndIsIdempotentForClientRequestId() {
        UUID conversationId = UUID.randomUUID();
        var active = new AiConversationRepository.Conversation(conversationId, 12, 4, "fingerprint", NOW,
                NOW.minusSeconds(1900), NOW.minusSeconds(100), 3);
        when(repository.findOwned(conversationId, 12)).thenReturn(Optional.of(active));
        var expired = assertThrows(ApiException.class, () -> service.beginMessage(USER, credential,
                conversationId, "request-1", "请查成绩"));
        assertThat(expired.status()).isEqualTo(HttpStatus.GONE);
        var recent = new AiConversationRepository.Conversation(conversationId, 12, 4, "fingerprint", NOW,
                NOW.minusSeconds(10), NOW.plusSeconds(1790), 3);
        when(repository.findOwned(conversationId, 12)).thenReturn(Optional.of(recent));
        var message = new AiConversationRepository.Message(UUID.randomUUID(), conversationId, "request-1", "USER", "QUEUED", 1, "查成绩");
        when(repository.findMessageByRequest(conversationId, "request-1")).thenReturn(Optional.of(message));
        assertThat(service.beginMessage(USER, credential, conversationId, "request-1", "查成绩").id()).isEqualTo(message.id());
        verify(repository, never()).insertMessage(any(), any(), any(), any(), anyInt(), anyString(), anyString(), any(), any());
    }

    @Test
    void normalizesGeneratedTitleBeforePersisting() {
        UUID conversationId = UUID.randomUUID();
        var active = new AiConversationRepository.Conversation(conversationId, 12, 4, "fingerprint", NOW,
                NOW, NOW.plusSeconds(1800), 1);
        when(repository.findOwned(conversationId, 12)).thenReturn(Optional.of(active));

        service.updateGeneratedTitle(USER, credential, conversationId, "标题： \"成绩分析\"\n");

        verify(repository).updateTitle(conversationId, 12, "成绩分析");
    }

    @Test
    void expiredConversationCannotBeReadOrRenamedByBackgroundTitleUpdate() {
        UUID conversationId = UUID.randomUUID();
        var expired = new AiConversationRepository.Conversation(conversationId, 12, 4, "fingerprint", NOW,
                NOW.minusSeconds(1900), NOW.minusSeconds(1), 3);
        when(repository.findOwned(conversationId, 12)).thenReturn(Optional.of(expired));

        var readFailure = assertThrows(ApiException.class, () -> service.get(USER, credential, conversationId));
        assertThat(readFailure.status()).isEqualTo(HttpStatus.GONE);
        assertThat(readFailure.code()).isEqualTo("AI_CONVERSATION_EXPIRED");

        var titleFailure = assertThrows(ApiException.class,
                () -> service.updateGeneratedTitle(USER, credential, conversationId, "过期会话标题"));
        assertThat(titleFailure.code()).isEqualTo("AI_CONVERSATION_EXPIRED");
        verify(repository, never()).updateTitle(any(), anyLong(), anyString());
    }

    @Test
    void enforcesRequestMessageBoundsAndConflictingIdempotencyBody() {
        UUID conversationId = UUID.randomUUID();
        var active = new AiConversationRepository.Conversation(conversationId, 12, 4, "fingerprint", NOW,
                NOW, NOW.plusSeconds(1800), 0);
        when(repository.findOwned(conversationId, 12)).thenReturn(Optional.of(active));
        assertThat(assertThrows(ApiException.class, () -> service.beginMessage(USER, credential, conversationId,
                "", "hi")).code()).isEqualTo("AI_LIMIT_EXCEEDED");
        when(repository.findMessageByRequest(conversationId, "request-2")).thenReturn(Optional.of(
                new AiConversationRepository.Message(UUID.randomUUID(), conversationId, "request-2", "USER", "QUEUED", 1, "旧内容")));
        var conflict = assertThrows(ApiException.class, () -> service.beginMessage(USER, credential,
                conversationId, "request-2", "不同内容"));
        assertThat(conflict.status()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void scheduledPurgeRemovesExpiredConversationRowsAndCascadedMessages() {
        when(repository.purgeExpired(NOW)).thenReturn(3);
        service.purgeExpiredConversations();
        verify(repository).purgeExpired(NOW);
    }

    @Test
    void claimsQueuedMessageOnceAndAllowsOnlyTerminalTransitions() {
        UUID conversationId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        var active = new AiConversationRepository.Conversation(conversationId, 12, 4, "fingerprint", NOW,
                NOW, NOW.plusSeconds(1800), 1);
        when(repository.findOwned(conversationId, 12)).thenReturn(Optional.of(active));
        when(repository.claimMessage(conversationId, messageId, 12)).thenReturn(true, false);
        assertThat(service.claimMessage(USER, credential, conversationId, messageId)).isTrue();
        assertThat(service.claimMessage(USER, credential, conversationId, messageId)).isFalse();
        service.finishMessage(credential, conversationId, messageId, AiMessageStatus.COMPLETED);
        verify(repository).transitionMessage(conversationId, messageId, 12,
                AiMessageStatus.RUNNING, AiMessageStatus.COMPLETED);
    }

    @Test
    void persistsOnlyValidatedResponseForTheOwnedRunningMessage() {
        UUID conversationId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        var active = new AiConversationRepository.Conversation(conversationId, 12, 4, "fingerprint", NOW,
                NOW, NOW.plusSeconds(1800), 1);
        when(repository.findOwned(conversationId, 12)).thenReturn(Optional.of(active));
        when(repository.completeMessage(conversationId, messageId, 12, "safe answer", null))
                .thenReturn(true);

        service.completeMessage(USER, credential, conversationId, messageId, "safe answer");

        verify(repository).completeMessage(conversationId, messageId, 12, "safe answer", null);
    }

    @Test
    void persistsScopeFingerprintAlongsideValidatedResponse() {
        UUID conversationId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        String scopeHash = "a".repeat(64);
        var active = new AiConversationRepository.Conversation(conversationId, 12, 4, "fingerprint", NOW,
                NOW, NOW.plusSeconds(1800), 1);
        when(repository.findOwned(conversationId, 12)).thenReturn(Optional.of(active));
        when(repository.completeMessage(conversationId, messageId, 12, "safe answer", scopeHash)).thenReturn(true);

        service.completeMessage(USER, credential, conversationId, messageId, "safe answer", scopeHash);

        verify(repository).completeMessage(conversationId, messageId, 12, "safe answer", scopeHash);
    }

    @Test
    void rejectsInvalidScopeFingerprintBeforePersistence() {
        assertThrows(IllegalArgumentException.class, () -> service.completeMessage(USER, credential,
                UUID.randomUUID(), UUID.randomUUID(), "safe answer", "not-a-scope-hash"));
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsOversizedResponseBeforePersistence() {
        assertThrows(IllegalArgumentException.class, () -> service.completeMessage(USER, credential,
                UUID.randomUUID(), UUID.randomUUID(), "x".repeat(16001)));
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsNonTerminalMessageTransitionRequests() {
        assertThrows(IllegalArgumentException.class, () -> service.finishMessage(credential,
                UUID.randomUUID(), UUID.randomUUID(), AiMessageStatus.RUNNING));
    }
}
