package edu.stusystem.entity.ai;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.common.identity.IdentityService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AiCredentialReferenceTest {
    private static final CurrentUser USER = new CurrentUser(12, "u", "User", "TEACHER", 4, null);

    @Test
    void capturesOnlyAuthenticatedIdentityAndFingerprintAndRechecksCredential() {
        var ref = AiCredentialReference.fromAuthenticatedClaims(USER, claims("jti-secret"));
        assertThat(ref.accountId()).isEqualTo(12);
        assertThat(ref.credentialFingerprint()).hasSize(64).doesNotContain("jti-secret");
        assertThat(ref.toString()).doesNotContain("jti-secret");
        IdentityService identity = mock(IdentityService.class);
        when(identity.currentCredential(12, 4, "TEACHER", "jti-secret")).thenReturn(USER);
        assertThat(ref.isCurrent(identity, Instant.now())).isTrue();
        when(identity.currentCredential(12, 4, "TEACHER", "jti-secret")).thenReturn(null);
        assertThat(ref.isCurrent(identity, Instant.now())).isFalse();
    }

    @Test
    void expiryAndClaimsMismatchAreRejected() {
        var ref = AiCredentialReference.fromAuthenticatedClaims(USER, claims("jti-secret"));
        IdentityService identity = mock(IdentityService.class);
        assertThat(ref.isCurrent(identity, ref.expiresAt())).isFalse();
        assertThrows(IllegalArgumentException.class, () -> AiCredentialReference.fromAuthenticatedClaims(
                USER, Jwts.claims().subject("99").id("jti").issuedAt(new Date()).expiration(Date.from(Instant.now().plusSeconds(90)))
                        .add("role", "TEACHER").add("version", 4).build()));
    }

    private static io.jsonwebtoken.Claims claims(String jti) {
        return Jwts.claims().subject("12").id(jti).issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(3600))).add("role", "TEACHER")
                .add("version", 4).build();
    }
}
