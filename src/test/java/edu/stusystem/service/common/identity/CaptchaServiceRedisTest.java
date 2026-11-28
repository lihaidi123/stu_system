package edu.stusystem.service.common.identity;

import edu.stusystem.common.ApiException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;

import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaptchaServiceRedisTest {
    private static final String REDIS_HOST = System.getenv().getOrDefault("REDIS_TEST_HOST", "127.0.0.1");
    private static final int REDIS_PORT = Integer.parseInt(System.getenv().getOrDefault("REDIS_TEST_PORT", "16379"));
    private static final String SUFFIX = UUID.randomUUID().toString().replace("-", "");
    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate redis;
    private final List<String> challengeKeys = new ArrayList<>();
    private final List<String> rateKeys = new ArrayList<>();

    @BeforeAll
    static void connectRedis() {
        if (REDIS_PORT == 6379) throw new IllegalStateException("CAPTCHA tests must not use the shared Redis port 6379");
        factory = new LettuceConnectionFactory(REDIS_HOST, REDIS_PORT);
        factory.afterPropertiesSet();
        factory.start();
        redis = new StringRedisTemplate(factory);
        redis.afterPropertiesSet();
    }

    @AfterAll
    static void closeRedis() {
        if (factory != null) factory.destroy();
    }

    @AfterEach
    void clearRedisKeys() {
        if (!challengeKeys.isEmpty()) redis.delete(challengeKeys);
        if (!rateKeys.isEmpty()) redis.delete(rateKeys);
        challengeKeys.clear();
        rateKeys.clear();
    }

    @Test
    void storesOnlySaltedDigestAndConsumesCorrectAnswerOnce() {
        CaptchaService service = service("ABCDE");
        CaptchaService.Challenge challenge = issue(service);
        String payload = redis.opsForValue().get(challengeKey(challenge.challengeId()));

        assertNotNull(payload);
        assertTrue(payload.matches("[a-f0-9]{32}:[a-f0-9]{64}"));
        assertFalse(payload.contains("ABCDE"));
        assertTrue(challenge.image().startsWith("data:image/png;base64,"));
        assertEquals("PNG", imageType(challenge.image()));
        assertTrue(Duration.between(java.time.Instant.now(), challenge.expiresAt()).toSeconds() >= 118);

        service.verify(challenge.challengeId(), "abcde");
        ApiException replay = assertThrows(ApiException.class, () -> service.verify(challenge.challengeId(), "ABCDE"));
        assertEquals("CAPTCHA_INVALID", replay.code());
        assertEquals(HttpStatus.UNAUTHORIZED, replay.status());
    }

    @Test
    void wrongAnswerConsumesChallenge() {
        CaptchaService service = service("ABCDE");
        CaptchaService.Challenge challenge = issue(service);

        ApiException wrong = assertThrows(ApiException.class, () -> service.verify(challenge.challengeId(), "ABCDF"));
        ApiException retry = assertThrows(ApiException.class, () -> service.verify(challenge.challengeId(), "ABCDE"));

        assertEquals("CAPTCHA_INVALID", wrong.code());
        assertEquals(wrong.getMessage(), retry.getMessage());
    }

    @Test
    void concurrentSubmissionsCanConsumeChallengeOnlyOnce() throws Exception {
        CaptchaService service = service("ABCDE");
        CaptchaService.Challenge challenge = issue(service);
        var executor = Executors.newFixedThreadPool(12);
        try {
            List<Callable<Boolean>> attempts = new ArrayList<>();
            for (int i = 0; i < 12; i++) attempts.add(() -> {
                try {
                    service.verify(challenge.challengeId(), "ABCDE");
                    return true;
                } catch (ApiException rejected) {
                    return false;
                }
            });
            long accepted = executor.invokeAll(attempts).stream().filter(future -> {
                try { return future.get(); } catch (Exception failure) { throw new RuntimeException(failure); }
            }).count();
            assertEquals(1, accepted);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void expiredChallengeUsesSameInvalidResponse() {
        CaptchaService service = service("ABCDE");
        CaptchaService.Challenge challenge = issue(service);
        redis.expire(challengeKey(challenge.challengeId()), Duration.ZERO);

        ApiException expired = assertThrows(ApiException.class, () -> service.verify(challenge.challengeId(), "ABCDE"));

        assertEquals("CAPTCHA_INVALID", expired.code());
        assertEquals("验证码无效，请重新获取", expired.getMessage());
    }

    @Test
    void limitsIssueToTenChallengesPerMinutePerAddress() {
        CaptchaService service = service("ABCDE");
        String ip = ip();
        for (int i = 0; i < 10; i++) {
            CaptchaService.Challenge challenge = service.issue(ip);
            challengeKeys.add(challengeKey(challenge.challengeId()));
        }
        rateKeys.add(rateKey(ip));
        assertEquals(10L, redis.opsForZSet().zCard(rateKey(ip)));

        ApiException limited = assertThrows(ApiException.class, () -> service.issue(ip));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, limited.status());
        assertEquals("CAPTCHA_RATE_LIMITED", limited.code());
    }

    @Test
    void redisUnavailableFailsClosedForIssueAndVerify() {
        LettuceConnectionFactory unavailableFactory = new LettuceConnectionFactory("127.0.0.1", 1);
        unavailableFactory.afterPropertiesSet();
        unavailableFactory.start();
        try {
            StringRedisTemplate unavailable = new StringRedisTemplate(unavailableFactory);
            unavailable.afterPropertiesSet();
            CaptchaService service = new CaptchaService(unavailable, () -> "ABCDE");

            ApiException issue = assertThrows(ApiException.class, () -> service.issue("127.0.0.1"));
            ApiException verify = assertThrows(ApiException.class, () -> service.verify("opaque-id", "ABCDE"));

            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, issue.status());
            assertEquals("RATE_LIMIT_UNAVAILABLE", issue.code());
            assertEquals(issue.code(), verify.code());
        } finally {
            unavailableFactory.destroy();
        }
    }

    private CaptchaService service(String answer) {
        return new CaptchaService(redis, () -> answer);
    }

    private CaptchaService.Challenge issue(CaptchaService service) {
        String ip = ip();
        rateKeys.add(rateKey(ip));
        CaptchaService.Challenge challenge = service.issue(ip);
        challengeKeys.add(challengeKey(challenge.challengeId()));
        return challenge;
    }

    private String ip() {
        return "captcha-test-" + SUFFIX + "-" + UUID.randomUUID();
    }

    private static String challengeKey(String id) {
        return "auth:captcha:challenge:" + id;
    }

    private static String rateKey(String ip) {
        try {
            return "auth:captcha:issue:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(ip.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String imageType(String dataUri) {
        byte[] bytes = java.util.Base64.getDecoder().decode(dataUri.substring(dataUri.indexOf(',') + 1));
        return new String(bytes, 1, 3, java.nio.charset.StandardCharsets.US_ASCII);
    }
}
