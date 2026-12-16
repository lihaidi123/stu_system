package edu.stusystem.config;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.dto.ai.AiChartIntent;
import edu.stusystem.dto.ai.AiSummarySnapshot;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.ai.AiChartPlanningService;
import edu.stusystem.service.common.ai.AiChartService;
import edu.stusystem.service.common.ai.AiCredentialBoundedExecutor;
import edu.stusystem.service.common.ai.AiRateLimitService;
import edu.stusystem.service.common.ai.AiSummarySnapshotService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Opt-in acceptance against the configured real provider; all supplied facts are synthetic. */
@EnabledIfEnvironmentVariable(named = "AI_REAL_CHART_ACCEPTANCE", matches = "true")
class AiRealChartAcceptanceTest {
    @Test
    void realModelSelectsTheAllowlistedClassComparisonFromSyntheticFacts() {
        String apiKey = System.getenv("AI_REAL_CHART_API_KEY");
        if (apiKey == null || apiKey.isBlank()) throw new IllegalStateException("AI_REAL_CHART_API_KEY is required for opt-in acceptance");

        new ApplicationContextRunner().withUserConfiguration(AiModelConfiguration.class)
                .withPropertyValues("ai.assistant.enabled=true", "ai.assistant.api-key=" + apiKey,
                        "ai.assistant.base-url=https://api.deepseek.com", "ai.assistant.model=deepseek-chat",
                        "ai.assistant.timeout=30s", "ai.assistant.max-output-tokens=2048")
                .run(provider -> {
                    var actor = new CurrentUser(12, "synthetic-teacher", "Synthetic Teacher", "TEACHER", 4, null);
                    var credential = AiCredentialReference.fromAuthenticatedClaims(actor,
                            Jwts.claims().subject("12").id("real-chart-acceptance-jti").issuedAt(new Date())
                                    .expiration(Date.from(Instant.now().plusSeconds(3600)))
                                    .add("role", "TEACHER").add("version", 4).build());
                    var snapshotService = mock(AiSummarySnapshotService.class);
                    var credentials = mock(AiCredentialBoundedExecutor.class);
                    var classes = List.of(
                            Map.<String, Object>of("classId", "87001", "className", "SYNTHETIC_CLASS_ALPHA",
                                    "recordCount", 6L, "studentCount", 3L, "averageScore", 78.5, "passRate", 66.7),
                            Map.<String, Object>of("classId", "87002", "className", "SYNTHETIC_CLASS_BETA",
                                    "recordCount", 4L, "studentCount", 2L, "averageScore", 86.0, "passRate", 75.0));
                    var snapshot = new AiSummarySnapshot(UUID.randomUUID(), null, null, null,
                            "授权班级与课程交集", Instant.now(), Instant.now().plusSeconds(120), "synthetic-digest",
                            Map.of("recordCount", 10L, "studentCount", 5L, "classes", classes,
                                    "terms", List.of(), "courses", List.of()));
                    when(snapshotService.create(actor, credential, null, null, null)).thenReturn(snapshot);
                    when(snapshotService.revalidate(actor, credential, snapshot.snapshotId())).thenReturn(snapshot);
                    var charts = new AiChartService(snapshotService, credentials, mock(AiRateLimitService.class));
                    var planner = new AiChartPlanningService(snapshotService, charts, credentials, JsonMapper.builder().build());

                    var outcome = planner.prepare(provider.getBean(ChatModel.class), actor, credential,
                            "请用柱状图比较我教的两个班的平均分");

                    assertThat(outcome.spec()).isNotNull();
                    assertThat(outcome.intent().chartType()).isEqualTo(AiChartIntent.ChartType.BAR);
                    assertThat(outcome.intent().metric()).isEqualTo(AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE);
                    assertThat(outcome.intent().groupBy()).isEqualTo(AiChartIntent.ChartGroup.CLASS);
                    assertThat(outcome.spec().categories()).containsExactly("SYNTHETIC_CLASS_ALPHA", "SYNTHETIC_CLASS_BETA");
                    assertThat(outcome.spec().series()).singleElement().satisfies(series -> {
                        assertThat(series.values()).containsExactly(new java.math.BigDecimal("78.5"),
                                new java.math.BigDecimal("86.0"));
                        assertThat(series.recordCounts()).containsExactly(6L, 4L);
                        assertThat(series.studentCounts()).containsExactly(3L, 2L);
                    });
                });
    }
}
