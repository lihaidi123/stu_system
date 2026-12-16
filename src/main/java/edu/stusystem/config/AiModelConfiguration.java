package edu.stusystem.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientAttributes;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Provider wiring only. No model endpoint or business tool is exposed by this configuration. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "ai.assistant", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(AiModelProperties.class)
public class AiModelConfiguration {
    @Bean
    OpenAiChatModel aiChatModel(AiModelProperties properties) {
        properties.validateProvider();
        var options = OpenAiChatOptions.builder()
                .baseUrl(properties.baseUrl())
                .apiKey(properties.apiKey())
                .model(properties.model())
                .temperature(0.1)
                .maxTokens(properties.maxOutputTokens())
                .timeout(properties.timeout())
                .maxRetries(0)
                .streamUsage(false)
                .build();
        return OpenAiChatModel.builder().options(options).build();
    }

    @Bean
    ChatClient aiChatClient(OpenAiChatModel aiChatModel) {
        // No global tools, memory, logging advisors or automatic tool execution.
        return ChatClient.builder(aiChatModel)
                .defaultAdvisors(advisors -> advisors.param(
                        ChatClientAttributes.TOOL_CALLING_ADVISOR_AUTO_REGISTER.getKey(), false))
                .build();
    }
}
