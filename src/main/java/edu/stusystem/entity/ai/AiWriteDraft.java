package edu.stusystem.entity.ai;

import java.time.Instant;
import java.util.UUID;

public record AiWriteDraft(UUID id, long ownerAccountId, long authVersion, String credentialFingerprint,
        UUID conversationId, String operation, String canonicalPayload, String previewPayload, String digest,
        String state, Instant createdAt, Instant expiresAt) {
}
