package edu.stusystem.service.common.identity;

import edu.stusystem.common.ApiException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@EnabledIfEnvironmentVariable(named = "REDIS_LOGIN_TEST_PORT", matches = "\\d+")
class LoginRequestRateLimitServiceRedisTest {
    private static final String REDIS_HOST = System.getenv().getOrDefault("REDIS_TEST_HOST", "127.0.0.1");
    private static final int REDIS_PORT = Integer.parseInt(System.getenv("REDIS_LOGIN_TEST_PORT"));
    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate redis;
    private final String peer = "test-peer-" + UUID.randomUUID();
    private String redisKey;

    @BeforeAll
    static void connectRedis() {
        factory = new LettuceConnectionFactory(REDIS_HOST, REDIS_PORT);
        factory.afterPropertiesSet();
        factory.start();
        redis = new StringRedisTemplate(factory);
        redis.afterPropertiesSet();
    }

    @AfterAll
    static void closeRedis() {
        factory.destroy();
    }

    @AfterEach
    void removeTestKey() {
        if (redisKey != null) redis.delete(redisKey);
    }

    @Test
    void allowsSixtyRequestsThenLimitsThatPeerWithoutAffectingAnotherPeer() throws Exception {
        LoginRequestRateLimitService limits = new LoginRequestRateLimitService(redis);
        redisKey = key(peer);
        String otherPeer = peer + "-other";
        String otherKey = key(otherPeer);
        try {
            redis.delete(otherKey);
            for (int request = 0; request < 60; request++) limits.check(peer);

            ApiException limited = assertThrows(ApiException.class, () -> limits.check(peer));
            assertEquals(HttpStatus.TOO_MANY_REQUESTS, limited.status());
            assertEquals("LOGIN_RATE_LIMITED", limited.code());
            assertEquals("61", redis.opsForValue().get(redisKey));
            assertTrue(redis.getExpire(redisKey) > 0);

            limits.check(otherPeer);
            assertEquals("1", redis.opsForValue().get(otherKey));
            assertFalse(redisKey.contains(peer));
        } finally {
            redis.delete(otherKey);
        }
    }

    @Test
    void redisUnavailableFailsClosed() {
        StringRedisTemplate unavailable = mock(StringRedisTemplate.class);
        when(unavailable.execute(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyList(),
                org.mockito.ArgumentMatchers.<Object>any()))
                .thenThrow(new RedisConnectionFailureException("offline"));

        ApiException error = assertThrows(ApiException.class,
                () -> new LoginRequestRateLimitService(unavailable).check(peer));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.status());
        assertEquals("RATE_LIMIT_UNAVAILABLE", error.code());
    }

    private static String key(String remoteAddress) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(remoteAddress.getBytes(StandardCharsets.UTF_8));
        return "auth:login:peer:" + HexFormat.of().formatHex(digest);
    }
}
