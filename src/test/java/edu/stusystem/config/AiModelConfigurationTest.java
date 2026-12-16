package edu.stusystem.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class AiModelConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(AiModelConfiguration.class);

    @Test
    void disabledByDefaultWithoutKeyDoesNotCreateModelOrClient() {
        runner.run(context -> {
            assertThat(context).hasNotFailed().doesNotHaveBean(ChatClient.class)
                    .doesNotHaveBean(OpenAiChatModel.class);
        });
    }

    @Test
    void explicitDisableDoesNotValidateUnusedProviderSettings() {
        runner.withPropertyValues("ai.assistant.enabled=false", "ai.assistant.base-url=invalid")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(ChatClient.class));
    }

    @Test
    void enabledWithoutKeyFailsWithSafeActionableMessage() {
        runner.withPropertyValues("ai.assistant.enabled=true").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseMessage("AI assistant requires DEEPSEEK_API_KEY");
        });
    }

    @Test
    void enabledCreatesClientWithoutSendingAnyProviderRequest() {
        runner.withPropertyValues("ai.assistant.enabled=true", "ai.assistant.api-key=synthetic-test-key")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(ChatClient.class)
                            .hasSingleBean(OpenAiChatModel.class);
                    var options = context.getBean(OpenAiChatModel.class).getOptions();
                    assertThat(options.getBaseUrl()).isEqualTo("https://api.deepseek.com");
                    assertThat(options.getModel()).isEqualTo("deepseek-chat");
                    assertThat(options.getMaxRetries()).isZero();
                    assertThat(options.getMaxTokens()).isEqualTo(2048);
                    assertThat(context.getBean(AiModelProperties.class).toString()).doesNotContain("synthetic-test-key");
                });
    }

    @Test
    void unsafeEndpointAndOutOfBudgetSettingsAreRejectedWithoutEchoingValues() {
        for (String setting : new String[]{"base-url=http://api.deepseek.com", "base-url=https://user:private@api.deepseek.com",
                "base-url=https://untrusted.example", "timeout=0s", "timeout=61s", "max-output-tokens=0",
                "max-output-tokens=2049", "model="}) {
            runner.withPropertyValues("ai.assistant.enabled=true", "ai.assistant.api-key=synthetic-test-key",
                            "ai.assistant." + setting)
                    .run(context -> {
                        assertThat(context).hasFailed();
                        assertThat(context.getStartupFailure()).hasRootCauseMessage("Invalid AI provider configuration");
                    });
        }
    }
}
