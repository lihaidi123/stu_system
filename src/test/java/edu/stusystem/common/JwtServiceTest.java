package edu.stusystem.common;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JwtServiceTest {
    private static final String SECRET = "jwt-duration-test-secret-at-least-32-bytes";
    private static final CurrentUser USER = new CurrentUser(42, "jwt-test", "JWT Test", "ADMIN", 0, null);

    @Test
    void defaultsToTheDocumentedSevenDayLifetime() {
        JwtService service = new JwtService(SECRET);

        assertLifetime(service, 7 * 24 * 60 * 60);
    }

    @Test
    void readsConfiguredLifetimeFromTheSpringProperty() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                    "security.jwt.secret", SECRET,
                    "security.jwt.expiration-seconds", "90")));
            var placeholders = new PropertySourcesPlaceholderConfigurer();
            placeholders.setEnvironment(context.getEnvironment());
            context.addBeanFactoryPostProcessor(placeholders);
            context.register(JwtService.class);
            context.refresh();

            assertLifetime(context.getBean(JwtService.class), 90);
        }
    }

    private static void assertLifetime(JwtService service, long expectedSeconds) {
        var claims = service.parse(service.issue(USER));
        long actualSeconds = (claims.getExpiration().getTime() - claims.getIssuedAt().getTime()) / 1000;
        assertEquals(expectedSeconds, actualSeconds);
    }
}
