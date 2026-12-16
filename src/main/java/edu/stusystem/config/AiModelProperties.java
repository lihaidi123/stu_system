package edu.stusystem.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties("ai.assistant")
public record AiModelProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String apiKey,
        @DefaultValue("https://api.deepseek.com") String baseUrl,
        @DefaultValue("deepseek-chat") String model,
        @DefaultValue("45s") Duration timeout,
        @DefaultValue("2048") int maxOutputTokens) {

    void validateProvider() {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("AI assistant requires DEEPSEEK_API_KEY");
        }
        boolean validEndpoint = false;
        try {
            URI endpoint = URI.create(baseUrl);
            // Local HTTP endpoints are reserved for synthetic provider fixtures.
            boolean deepSeek = "https".equals(endpoint.getScheme()) && "api.deepseek.com".equals(endpoint.getHost())
                    && (endpoint.getPort() == -1 || endpoint.getPort() == 443);
            boolean localStub = "http".equals(endpoint.getScheme()) && "127.0.0.1".equals(endpoint.getHost());
            validEndpoint = (deepSeek || localStub) && endpoint.getUserInfo() == null
                    && endpoint.getQuery() == null && endpoint.getFragment() == null
                    && (endpoint.getPath().isEmpty() || "/".equals(endpoint.getPath()) || "/v1".equals(endpoint.getPath()));
        } catch (IllegalArgumentException | NullPointerException ignored) {
            // Do not include configured values in exceptions: URLs may contain secrets.
        }
        if (!validEndpoint || model == null || model.isBlank() || model.length() > 100
                || timeout == null || timeout.isZero() || timeout.isNegative() || timeout.compareTo(Duration.ofSeconds(60)) > 0
                || maxOutputTokens < 1 || maxOutputTokens > 2048) {
            throw new IllegalStateException("Invalid AI provider configuration");
        }
    }

    @Override
    public String toString() {
        return "AiModelProperties[enabled=" + enabled + ", provider=DeepSeek, credentials=redacted]";
    }
}
