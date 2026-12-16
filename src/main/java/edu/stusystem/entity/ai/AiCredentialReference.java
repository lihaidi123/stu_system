package edu.stusystem.entity.ai;

import edu.stusystem.common.CurrentUser;
import io.jsonwebtoken.Claims;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

public final class AiCredentialReference {
    private final long accountId;
    private final long authVersion;
    private final String role;
    private final String jti;
    private final Instant expiresAt;

    private AiCredentialReference(long accountId, long authVersion, String role, String jti, Instant expiresAt) {
        this.accountId = accountId;
        this.authVersion = authVersion;
        this.role = role;
        this.jti = jti;
        this.expiresAt = expiresAt;
    }

    public static AiCredentialReference fromAuthenticatedClaims(CurrentUser user, Claims claims) {
        if (user == null || claims == null || claims.getId() == null || claims.getExpiration() == null
                || claims.getSubject() == null || !Long.toString(user.id()).equals(claims.getSubject())
                || !user.role().equals(claims.get("role", String.class))
                || !(claims.get("version") instanceof Number version)
                || version.longValue() != user.authVersion()) {
            throw new IllegalArgumentException("Authenticated credential claims are incomplete");
        }
        Instant expiresAt = claims.getExpiration().toInstant();
        if (!expiresAt.isAfter(Instant.now())) throw new IllegalArgumentException("Credential has expired");
        return new AiCredentialReference(user.id(), user.authVersion(), user.role(), claims.getId(), expiresAt);
    }

    public boolean isCurrent(edu.stusystem.service.common.identity.IdentityService identity, Instant now) {
        return expiresAt.isAfter(now)
                && identity.currentCredential(accountId, authVersion, role, jti) != null;
    }

    public long accountId() { return accountId; }
    public long authVersion() { return authVersion; }
    public String role() { return role; }
    public Instant expiresAt() { return expiresAt; }

    public String credentialFingerprint() {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(jti.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }
}
