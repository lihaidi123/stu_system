package edu.stusystem.mapper.ai;

import edu.stusystem.entity.ai.AiConfirmation;
import edu.stusystem.entity.ai.AiWriteDraft;

import java.time.Instant;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface AiWriteDraftRepository {
    void insertDraft(AiWriteDraft draft);
    Optional<AiWriteDraft> findOwnedDraft(UUID id, long ownerAccountId);
    Optional<AiWriteDraft> lockOwnedDraft(UUID id, long ownerAccountId);
    List<AiWriteDraft> findActiveDrafts(UUID conversationId, long ownerAccountId, Instant now);
    int setDraftState(UUID id, String fromState, String toState);
    boolean cancelDraft(UUID id, long ownerAccountId);
    int updatePreparedDraft(UUID id, String canonicalPayload, String previewPayload, String digest);
    void invalidateActiveConfirmations(UUID draftId);
    void insertConfirmation(AiConfirmation confirmation);
    Optional<AiConfirmation> lockConfirmationByTokenHash(String tokenHash);
    Optional<AiConfirmation> findConsumedByRequestId(long ownerAccountId, String requestId);
    int consumeConfirmation(UUID id, String requestId, String resultJson);
    int invalidateConfirmation(UUID id);
    int purgeExpiredDrafts(Instant now);
}
