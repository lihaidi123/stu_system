package edu.stusystem.service.common.identity;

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
public class LoginRequestRateLimitService {
    private static final long MAX_REQUESTS = 60;
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final DefaultRedisScript<Long> RECORD_REQUEST = new DefaultRedisScript<>(
            "local count = redis.call('INCR', KEYS[1]); " +
                    "if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]); end; " +
                    "return count", Long.class);

    private final StringRedisTemplate redis;

    public LoginRequestRateLimitService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void check(String remoteAddress) {
        Long requests;
        try {
            requests = redis.execute(RECORD_REQUEST, List.of(key(remoteAddress)), Long.toString(WINDOW.toMillis()));
        } catch (RuntimeException failure) {
            throw unavailable();
        }
        if (requests == null) throw unavailable();
        if (requests > MAX_REQUESTS) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "LOGIN_RATE_LIMITED", "登录请求过于频繁，请稍后重试");
        }
    }

    private static String key(String remoteAddress) {
        String address = remoteAddress == null || remoteAddress.isBlank() ? "unknown" : remoteAddress.trim();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(address.getBytes(StandardCharsets.UTF_8));
            return "auth:login:peer:" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "RATE_LIMIT_UNAVAILABLE", "登录保护暂不可用，请稍后重试");
    }
}
