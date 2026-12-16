package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;

@Service
public class AiRateLimitService {
    private static final DefaultRedisScript<Long> COUNT_REQUEST = new DefaultRedisScript<>(
            "local count = redis.call('INCR', KEYS[1]); " +
                    "if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]); end; return count", Long.class);
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private final StringRedisTemplate redis;

    public AiRateLimitService(StringRedisTemplate redis) { this.redis = redis; }

    public void checkRequest(long accountId, String clientAddress, String conversationId) {
        consume("account", Long.toString(accountId), 10);
        consume("ip", clientAddress, 30);
        consume("conversation", conversationId, 10);
    }

    private void consume(String scope, String subject, long limit) {
        try {
            Long count = redis.execute(COUNT_REQUEST, List.of(key(scope, subject)), Long.toString(WINDOW.toMillis()));
            if (count == null) throw unavailable();
            if (count > limit) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "AI_RATE_LIMITED", "AI 请求频率过高，请稍后重试");
        } catch (ApiException rejected) {
            throw rejected;
        } catch (RuntimeException failure) {
            throw unavailable();
        }
    }

    private static String key(String scope, String subject) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(subject.getBytes(StandardCharsets.UTF_8));
            return "ai:rate:" + scope + ":" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "RATE_LIMIT_UNAVAILABLE", "AI 请求保护暂不可用");
    }
}
