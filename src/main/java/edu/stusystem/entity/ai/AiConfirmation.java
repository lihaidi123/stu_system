package edu.stusystem.entity.ai;

import java.time.Instant;
import java.util.UUID;

public record AiConfirmation(UUID id, UUID draftId, long ownerAccountId, long authVersion,
        String credentialFingerprint, String digest, String tokenHash, String state,
        Instant createdAt, Instant expiresAt, String executionRequestId, String resultJson) {
}
