package edu.stusystem.service.common.identity;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import edu.stusystem.service.common.identity.AtomicRateLimitService;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".*stu_stage4_test.*")
class AuthCaptchaLoginMySqlTest {
    private static final String URL = System.getenv("MYSQL_TEST_URL");
    private static final String GUARD = "jdbc:mysql://[^/]+/stu_stage4_test(?:_[A-Za-z0-9]+)*(?:\\?.*)?";
    private static final String REDIS_HOST = System.getenv().getOrDefault("REDIS_TEST_HOST", "127.0.0.1");
    private static final String REDIS_PORT = System.getenv().getOrDefault("REDIS_TEST_PORT", "6379");

    @org.springframework.test.context.DynamicPropertySource
    static void configure(org.springframework.test.context.DynamicPropertyRegistry registry) {
        if (URL == null || !URL.matches(GUARD)) throw new IllegalStateException("Dedicated Stage 4 schema required");
        registry.add("spring.datasource.url", () -> URL);
        registry.add("spring.datasource.username", () -> System.getenv("MYSQL_TEST_USERNAME"));
        registry.add("spring.datasource.password", () -> System.getenv("MYSQL_TEST_PASSWORD"));
        registry.add("spring.data.redis.host", () -> REDIS_HOST);
        registry.add("spring.data.redis.port", () -> REDIS_PORT);
        registry.add("security.jwt.secret", () -> "captcha-login-integration-secret-at-least-32-bytes");
    }

    @Autowired JdbcTemplate db;
    @Autowired PasswordEncoder passwords;
    @Autowired CaptchaService captchas;
    @Autowired StringRedisTemplate redis;
    @Autowired AtomicRateLimitService rateLimits;
    @Autowired MockMvc mvc;
    private final ObjectMapper json = new ObjectMapper();
    private long accountId;
    private String username;
    private String password;
    private final List<String> challengeKeys = new ArrayList<>();

    @TestConfiguration
    static class DeterministicCaptchaConfiguration {
        @Bean
        @Primary
        CaptchaService deterministicCaptcha(StringRedisTemplate redis) {
            return new CaptchaService(redis, () -> "ABCDE");
        }
    }

    @org.junit.jupiter.api.BeforeEach
    void createUniqueSyntheticAccount() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        username = "cap" + suffix;
        password = "Captcha!Pass234";
        String businessNo = "C" + suffix;
        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES(?,?,?,?, 'TEACHER')",
                businessNo, username, passwords.encode(password), "Synthetic CAPTCHA Account");
        accountId = db.queryForObject("SELECT id FROM iam_account WHERE username=?", Long.class, username);
    }

    @AfterEach
    void removeFixture() {
        if (accountId > 0) db.update("DELETE FROM iam_account WHERE id=?", accountId);
        if (accountId > 0) {
            String prefix = "auth:login:account:" + accountId + ":";
            redis.delete(List.of(prefix + "failures", prefix + "locked"));
        }
        if (!challengeKeys.isEmpty()) redis.delete(challengeKeys);
    }

    @Test
    void validCaptchaAuthenticatesAndPasswordFailuresRemainAccountScoped() {
        String goodChallenge = issue();
        Map<?, ?> success = login(goodChallenge, "ABCDE", password);
        assertEquals(200, success.get("status"));
        Map<?, ?> data = (Map<?, ?>) success.get("data");
        assertNotNull(data.get("token"));

        for (int i = 0; i < 4; i++) {
            assertEquals(401, login(issue(), "ABCDE", "Wrong!Pass234").get("status"));
        }
        assertEquals(401, login(issue(), "ABCDE", "Wrong!Pass234").get("status"));
        assertTrue(rateLimits.isLimited(loginLockKey()));
        assertEquals(401, login(issue(), "ABCDE", password).get("status"));
        assertTrue(rateLimits.isLimited(loginLockKey()));
    }

    @Test
    void captchaFailureDoesNotIncrementOrClearPasswordFailureCounter() {
        for (int i = 0; i < 4; i++) assertEquals(401, login(issue(), "ABCDE", "Wrong!Pass234").get("status"));
        assertFalse(rateLimits.isLimited(loginLockKey()));
        assertEquals(401, login(issue(), "ABCDF", password).get("status"));
        assertFalse(rateLimits.isLimited(loginLockKey()));
        assertEquals(401, login(issue(), "ABCDE", "Wrong!Pass234").get("status"));
        assertTrue(rateLimits.isLimited(loginLockKey()));
        assertEquals(401, login(issue(), "ABCDE", password).get("status"));
        assertTrue(rateLimits.isLimited(loginLockKey()));
    }

    private String issue() {
        CaptchaService.Challenge challenge = captchas.issue("test-client-" + accountId);
        challengeKeys.add("auth:captcha:challenge:" + challenge.challengeId());
        return challenge.challengeId();
    }

    private String loginLockKey() {
        return "auth:login:account:" + accountId + ":locked";
    }

    private Map<?, ?> login(String challengeId, String answer, String suppliedPassword) {
        try {
            var result = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsBytes(Map.of("identifier", username, "password", suppliedPassword,
                                    "challengeId", challengeId, "captchaAnswer", answer))))
                    .andReturn();
            Map<?, ?> body = result.getResponse().getContentAsString().isBlank() ? Map.of()
                    : json.readValue(result.getResponse().getContentAsString(), Map.class);
            Object data = body.get("data");
            return Map.of("status", result.getResponse().getStatus(), "data", data == null ? Map.of() : data);
        } catch (Exception failure) {
            throw new AssertionError("Login request failed", failure);
        }
    }
}
