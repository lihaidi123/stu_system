package edu.stusystem.service.common.scope;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.common.identity.IdentityService;
import edu.stusystem.service.common.identity.SensitivePasswordVerificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Opt-in full-duration check of the sensitive password confirmation lock. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@EnabledIfEnvironmentVariable(named = "AI_WRITE_LOCK_EXPIRY_ACCEPTANCE", matches = "true")
@EnabledIfEnvironmentVariable(named = "AI_MYSQL_TEST_URL", matches = "jdbc:mysql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/stu_ai_test_[A-Za-z0-9_]+(?:\\?.*)?")
class AiWriteLockExpiryMySqlAcceptanceTest {
    private static final String MYSQL_GUARD = "jdbc:mysql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/stu_ai_test_[A-Za-z0-9_]+(?:\\?.*)?";
    private static final long LOCK_MILLIS = Duration.ofMinutes(5).toMillis();
    private static final long MAX_WAIT_MILLIS = Duration.ofMinutes(5).plusSeconds(15).toMillis();
    private static final String FAILURE_KEY = "auth:sensitive:account:991:failures";
    private static final String LOCK_KEY = "auth:sensitive:account:991:locked";
    private static final String CORRECT_PASSWORD = "Synthetic-Correct-Password-991";

    private static final String URL = System.getenv("AI_MYSQL_TEST_URL");

    @DynamicPropertySource
    static void isolatedProperties(DynamicPropertyRegistry properties) {
        if (URL == null || !URL.matches(MYSQL_GUARD)) {
            throw new IllegalStateException("Dedicated local stu_ai_test_* schema required");
        }
        String redisPort = System.getenv("AI_REDIS_TEST_PORT");
        if (redisPort == null || Integer.parseInt(redisPort) < 1024 || "6379".equals(redisPort)) {
            throw new IllegalStateException("Dedicated non-default Redis port required");
        }
        properties.add("spring.datasource.url", () -> URL);
        properties.add("spring.datasource.username", () -> System.getenv("AI_MYSQL_TEST_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("AI_MYSQL_TEST_PASSWORD"));
        properties.add("spring.data.redis.host", () -> "127.0.0.1");
        properties.add("spring.data.redis.port", () -> redisPort);
        properties.add("security.jwt.secret", () -> "synthetic-ai-lock-expiry-acceptance-secret-991-bytes");
        properties.add("ai.assistant.enabled", () -> "false");
        properties.add("ai.assistant.api-key", () -> "");
    }

    @Autowired JdbcTemplate db;
    @Autowired IdentityService identities;
    @Autowired SensitivePasswordVerificationService verification;
    @Autowired StringRedisTemplate redis;
    @Autowired PasswordEncoder passwords;

    @AfterEach
    void clearSyntheticRateLimitKeys() {
        redis.delete(java.util.List.of(FAILURE_KEY, LOCK_KEY));
    }

    @Test
    void threeFailuresLockForFiveMinutesThenCorrectPasswordWorksAfterExpiry() throws InterruptedException {
        redis.delete(java.util.List.of(FAILURE_KEY, LOCK_KEY));
        db.update("INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role) VALUES (991,'LOCK-991','lock-991',?,'Synthetic Lock Account','ADMIN')",
                passwords.encode(CORRECT_PASSWORD));
        CurrentUser actor = identities.currentUser(991);

        for (int i = 0; i < 3; i++) {
            ApiException failure = assertThrows(ApiException.class,
                    () -> verification.verify(actor, "Synthetic-Wrong-Password"));
            assertThat(failure.code()).isEqualTo("CURRENT_PASSWORD_INVALID");
        }

        assertThat(Boolean.TRUE.equals(redis.hasKey(LOCK_KEY))).isTrue();
        assertThat(redis.getExpire(LOCK_KEY, TimeUnit.MILLISECONDS))
                .isBetween(LOCK_MILLIS - 5_000, LOCK_MILLIS);
        assertThat(redis.getExpire(FAILURE_KEY, TimeUnit.MILLISECONDS))
                .isBetween(LOCK_MILLIS - 5_000, LOCK_MILLIS);

        Instant deadline = Instant.now().plusMillis(MAX_WAIT_MILLIS);
        while (Boolean.TRUE.equals(redis.hasKey(LOCK_KEY)) && Instant.now().isBefore(deadline)) {
            Thread.sleep(1_000);
        }
        assertThat(Boolean.TRUE.equals(redis.hasKey(LOCK_KEY))).isFalse();

        Map<String, Object> verified = verification.verify(actor, CORRECT_PASSWORD);
        assertThat(verified).containsEntry("verified", true);
        assertThat(Boolean.TRUE.equals(redis.hasKey(FAILURE_KEY))).isFalse();
    }
}
