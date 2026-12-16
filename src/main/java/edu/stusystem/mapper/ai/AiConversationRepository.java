package edu.stusystem.mapper.ai;

import edu.stusystem.entity.ai.AiMessageStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiConversationRepository {
    void lockOwner(long accountId);
    long countActive(long accountId, Instant now);
    Conversation create(UUID id, long accountId, long authVersion, String credentialFingerprint, Instant now, Instant expiresAt);
    List<Conversation> findActive(long accountId, Instant now, int limit);
    Optional<Conversation> findOwned(UUID id, long accountId);
    boolean updateTitle(UUID id, long accountId, String title);
    void delete(UUID id, long accountId);
    int purgeExpired(Instant now);
    Optional<Message> findMessageByRequest(UUID conversationId, String clientRequestId);
    List<Message> findMessages(UUID conversationId);
    Message insertMessage(UUID id, UUID conversationId, String clientRequestId, String role, int sequence, String safeIntent, String requestDigest, Instant now, Instant expiresAt);
    boolean claimMessage(UUID conversationId, UUID messageId, long accountId);
    boolean transitionMessage(UUID conversationId, UUID messageId, long accountId,
                             AiMessageStatus from, AiMessageStatus to);
    boolean completeMessage(UUID conversationId, UUID messageId, long accountId, String responseText,
                            String responseScopeHash);

    record Conversation(UUID id, long ownerAccountId, long authVersion, String credentialFingerprint, String title,
                        Instant createdAt, Instant lastActivityAt, Instant expiresAt, long version) {
        public Conversation(UUID id, long ownerAccountId, long authVersion, String credentialFingerprint,
                Instant createdAt, Instant lastActivityAt, Instant expiresAt, long version) {
            this(id, ownerAccountId, authVersion, credentialFingerprint, "新会话", createdAt, lastActivityAt, expiresAt, version);
        }
    }
    record Message(UUID id, UUID conversationId, String clientRequestId, String role, String status,
                   int sequence, String intentText, String responseText, String responseScopeHash) {
        public Message(UUID id, UUID conversationId, String clientRequestId, String role, String status,
                       int sequence, String intentText, String responseText) {
            this(id, conversationId, clientRequestId, role, status, sequence, intentText, responseText, null);
        }
        public Message(UUID id, UUID conversationId, String clientRequestId, String role, String status,
                int sequence, String intentText) {
            this(id, conversationId, clientRequestId, role, status, sequence, intentText, null, null);
        }
    }
}
