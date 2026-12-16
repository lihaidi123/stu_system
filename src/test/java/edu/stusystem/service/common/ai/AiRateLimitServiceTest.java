package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AiRateLimitServiceTest {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final AiRateLimitService limits = new AiRateLimitService(redis);

    @Test
    void consumesIndependentAccountIpAndConversationWindows() {
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(1L);
        limits.checkRequest(7, "127.0.0.1", "synthetic-conversation");
        verify(redis, times(3)).execute(any(RedisScript.class), anyList(), any(Object[].class));
    }

    @Test
    void rejectsOverLimitAndRedisFailureWithoutFallback() {
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(11L);
        var limited = assertThrows(ApiException.class, () -> limits.checkRequest(7, "127.0.0.1", "c"));
        assertThat(limited.code()).isEqualTo("AI_RATE_LIMITED");
        verify(redis, times(1)).execute(any(RedisScript.class), anyList(), any(Object[].class));

        reset(redis);
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenThrow(new DataAccessResourceFailureException("synthetic Redis outage"));
        var unavailable = assertThrows(ApiException.class, () -> limits.checkRequest(7, "127.0.0.1", "c"));
        assertThat(unavailable.code()).isEqualTo("RATE_LIMIT_UNAVAILABLE");
    }
}
