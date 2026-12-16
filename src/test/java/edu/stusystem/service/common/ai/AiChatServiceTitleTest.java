package edu.stusystem.service.common.ai;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiChatServiceTitleTest {
    @Test
    void fallsBackToTheFirstUserMessageWhenTheTitleModelFails() {
        assertThat(AiChatService.fallbackTitle("你好，请简短介绍一下你的功能"))
                .isEqualTo("你好，请简短介绍一下你的功能");
    }

    @Test
    void fallbackTitleStripsMarkdownAndBoundsLengthByCodePoints() {
        assertThat(AiChatService.fallbackTitle("  **查询成绩**  \n\n请分析当前授权范围内的成绩统计情况"))
                .isEqualTo("查询成绩 请分析当前授权范围内的成绩统计");
        assertThat(AiChatService.fallbackTitle("😀".repeat(25))).hasSize(40);
    }

    @Test
    void fallbackTitleNeverReturnsBlank() {
        assertThat(AiChatService.fallbackTitle(null)).isEqualTo("新会话");
        assertThat(AiChatService.fallbackTitle("   ")).isEqualTo("新会话");
        assertThat(AiChatService.fallbackTitle("***")).isEqualTo("新会话");
    }
}
