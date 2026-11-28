package edu.stusystem.service.common.identity;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class CaptchaServiceContextTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(CaptchaConfiguration.class);

    @Test
    void selectsRedisConstructorForSpringBeanCreation() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(CaptchaService.class);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @Import(CaptchaService.class)
    static class CaptchaConfiguration {
        @Bean StringRedisTemplate redisTemplate() { return mock(StringRedisTemplate.class); }
    }
}
