package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.scope.QueryScopeGuard;
import edu.stusystem.service.common.scope.ScopedQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AiSummarySnapshotServiceTest {
    private final ScopedQueryService queries = mock(ScopedQueryService.class);
    private final QueryScopeGuard scopes = mock(QueryScopeGuard.class);
    private final AiCredentialBoundedExecutor credentials = mock(AiCredentialBoundedExecutor.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<ChatModel> models = mock(ObjectProvider.class);
    private final AiRateLimitService limits = mock(AiRateLimitService.class);
    private final AiSummarySnapshotService service = new AiSummarySnapshotService(queries, scopes, credentials,
            new ObjectMapper(), models, mock(AiMessageSafetyGuard.class), limits);
    private final CurrentUser actor = new CurrentUser(12, "u", "User", "TEACHER", 4, null);
    private final AiCredentialReference credential = mock(AiCredentialReference.class);

    AiSummarySnapshotServiceTest() {
        when(credential.accountId()).thenReturn(12L);
        when(credential.authVersion()).thenReturn(4L);
        when(credential.role()).thenReturn("TEACHER");
        when(credential.credentialFingerprint()).thenReturn("credential-fingerprint");
    }

    @Test
    void rejectsSnapshotWhenAuthorizedScopeChanges() {
        when(scopes.open(actor)).thenReturn(new QueryScopeGuard.Snapshot(actor, List.of("grant-a")),
                new QueryScopeGuard.Snapshot(actor, List.of("grant-b")));
        when(queries.overview(actor, null, null, null)).thenReturn(Map.of("recordCount", 2));
        var snapshot = service.create(actor, credential, null, null, null);

        var failure = assertThrows(ApiException.class,
                () -> service.revalidate(actor, credential, snapshot.snapshotId()));

        assertThat(failure.code()).isEqualTo("AI_SNAPSHOT_STALE");
        verify(queries, times(1)).overview(actor, null, null, null);
    }

    @Test
    void rejectsSnapshotWhenVisibleFactsChange() {
        var scope = new QueryScopeGuard.Snapshot(actor, List.of("grant-a"));
        when(scopes.open(actor)).thenReturn(scope, scope);
        when(queries.overview(actor, null, null, null)).thenReturn(Map.of("recordCount", 2),
                Map.of("recordCount", 3));
        var snapshot = service.create(actor, credential, null, null, null);

        var failure = assertThrows(ApiException.class,
                () -> service.revalidate(actor, credential, snapshot.snapshotId()));

        assertThat(failure.code()).isEqualTo("AI_SNAPSHOT_STALE");
        verify(scopes, times(2)).finish(scope);
    }
}
