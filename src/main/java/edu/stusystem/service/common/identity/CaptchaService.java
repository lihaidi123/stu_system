package edu.stusystem.service.common.identity;

import edu.stusystem.common.ApiException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Supplier;

@Service
public class CaptchaService {
    private static final Duration CHALLENGE_TTL = Duration.ofSeconds(120);
    private static final Duration ISSUE_WINDOW = Duration.ofSeconds(60);
    private static final int ISSUE_LIMIT = 10;
    private static final int ANSWER_LENGTH = 5;
    private static final int IMAGE_WIDTH = 180;
    private static final int IMAGE_HEIGHT = 56;
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final DefaultRedisScript<Long> ALLOW_ISSUE = new DefaultRedisScript<>(
            "redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', ARGV[1]); " +
                    "local count = redis.call('ZCARD', KEYS[1]); " +
                    "if count >= tonumber(ARGV[3]) then return 0; end; " +
                    "redis.call('ZADD', KEYS[1], ARGV[2], ARGV[4]); " +
                    "redis.call('PEXPIRE', KEYS[1], ARGV[5]); " +
                    "return count + 1", Long.class);
    private static final DefaultRedisScript<String> CONSUME = new DefaultRedisScript<>(
            "local value = redis.call('GET', KEYS[1]); " +
                    "if value then redis.call('DEL', KEYS[1]); end; " +
                    "return value", String.class);

    private final StringRedisTemplate redis;
    private final Supplier<String> answerSupplier;

    @Autowired
    public CaptchaService(StringRedisTemplate redis) {
        this(redis, CaptchaService::randomAnswer);
    }

    CaptchaService(StringRedisTemplate redis, Supplier<String> answerSupplier) {
        this.redis = redis;
        this.answerSupplier = answerSupplier;
    }

    public Challenge issue(String remoteAddress) {
        String clientKey = digestHex(remoteAddress == null ? "unknown" : remoteAddress);
        String rateKey = "auth:captcha:issue:" + clientKey;
        long now = System.currentTimeMillis();
        String member = randomHex(16);
        try {
            Long count = redis.execute(ALLOW_ISSUE, List.of(rateKey), Long.toString(now - ISSUE_WINDOW.toMillis()),
                    Long.toString(now), Integer.toString(ISSUE_LIMIT), member, Long.toString(ISSUE_WINDOW.toMillis()));
            if (count == null) throw unavailable();
            if (count == 0) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "CAPTCHA_RATE_LIMITED", "验证码请求过于频繁，请稍后重试");

            String answer = answerSupplier.get();
            String salt = randomHex(16);
            String challengeId = randomHex(24);
            String payload = salt + ":" + digestHex(salt + ":" + answer);
            redis.opsForValue().set(challengeKey(challengeId), payload, CHALLENGE_TTL);
            return new Challenge(challengeId, pngDataUri(answer), Instant.ofEpochMilli(now).plus(CHALLENGE_TTL));
        } catch (ApiException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            throw unavailable();
        }
    }

    public void verify(String challengeId, String submittedAnswer) {
        if (challengeId == null || challengeId.isBlank() || challengeId.length() > 64
                || submittedAnswer == null || submittedAnswer.length() != ANSWER_LENGTH
                || !submittedAnswer.matches("(?i)[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{5}")) {
            throw invalid();
        }

        String stored;
        try {
            stored = redis.execute(CONSUME, List.of(challengeKey(challengeId)));
        } catch (RuntimeException failure) {
            throw unavailable();
        }
        if (stored == null) throw invalid();

        int separator = stored.indexOf(':');
        if (separator <= 0 || separator == stored.length() - 1) throw invalid();
        String salt = stored.substring(0, separator);
        String expected = stored.substring(separator + 1);
        String actual = digestHex(salt + ":" + submittedAnswer.toUpperCase(java.util.Locale.ROOT));
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), actual.getBytes(StandardCharsets.US_ASCII))) {
            throw invalid();
        }
    }

    private static String randomAnswer() {
        StringBuilder answer = new StringBuilder(ANSWER_LENGTH);
        for (int i = 0; i < ANSWER_LENGTH; i++) answer.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return answer.toString();
    }

    private static String randomHex(int bytes) {
        byte[] value = new byte[bytes];
        RANDOM.nextBytes(value);
        return HexFormat.of().formatHex(value);
    }

    private static String challengeKey(String challengeId) {
        return "auth:captcha:challenge:" + challengeId;
    }

    private static String digestHex(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String pngDataUri(String answer) {
        BufferedImage image = new BufferedImage(IMAGE_WIDTH, IMAGE_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(new Color(244, 247, 243));
            graphics.fillRect(0, 0, IMAGE_WIDTH, IMAGE_HEIGHT);
            for (int i = 0; i < 6; i++) {
                graphics.setColor(new Color(120, 151, 132, 110));
                graphics.drawLine(RANDOM.nextInt(IMAGE_WIDTH), RANDOM.nextInt(IMAGE_HEIGHT),
                        RANDOM.nextInt(IMAGE_WIDTH), RANDOM.nextInt(IMAGE_HEIGHT));
            }
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 27));
            for (int i = 0; i < answer.length(); i++) {
                graphics.setColor(new Color(30 + RANDOM.nextInt(55), 63 + RANDOM.nextInt(55), 53 + RANDOM.nextInt(45)));
                graphics.drawString(String.valueOf(answer.charAt(i)), 22 + i * 29, 38 + RANDOM.nextInt(7) - 3);
            }
        } finally {
            graphics.dispose();
        }

        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", output);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(output.toByteArray());
        } catch (IOException failure) {
            throw new IllegalStateException("Unable to render CAPTCHA image", failure);
        }
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "CAPTCHA_INVALID", "验证码无效，请重新获取");
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "RATE_LIMIT_UNAVAILABLE", "登录保护暂不可用，请稍后重试");
    }

    public record Challenge(String challengeId, String image, Instant expiresAt) {}
}
