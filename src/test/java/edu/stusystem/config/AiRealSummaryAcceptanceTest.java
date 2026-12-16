package edu.stusystem.config;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.ai.AiCredentialBoundedExecutor;
import edu.stusystem.service.common.ai.AiMessageSafetyGuard;
import edu.stusystem.service.common.ai.AiRateLimitService;
import edu.stusystem.service.common.ai.AiSummarySnapshotService;
import edu.stusystem.service.common.identity.IdentityService;
import edu.stusystem.service.common.scope.QueryScopeGuard;
import edu.stusystem.service.common.scope.ScopedQueryService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Opt-in live DeepSeek check for the Dashboard summary with synthetic aggregate facts only. */
@EnabledIfEnvironmentVariable(named = "AI_REAL_SUMMARY_ACCEPTANCE", matches = "true")
class AiRealSummaryAcceptanceTest {
    @Test
    void realModelRepeatedlyReturnsValidatedSummariesForSyntheticFacts() {
        String apiKey = System.getenv("AI_REAL_SUMMARY_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("AI_REAL_SUMMARY_API_KEY is required for opt-in acceptance");
        }

        new ApplicationContextRunner().withUserConfiguration(AiModelConfiguration.class)
                .withPropertyValues("ai.assistant.enabled=true", "ai.assistant.api-key=" + apiKey,
                        "ai.assistant.base-url=https://api.deepseek.com", "ai.assistant.model=deepseek-chat",
                        "ai.assistant.timeout=30s", "ai.assistant.max-output-tokens=2048")
                .run(provider -> {
                    var actor = new CurrentUser(12, "synthetic-teacher", "Synthetic Teacher", "TEACHER", 4, null);
                    var credential = AiCredentialReference.fromAuthenticatedClaims(actor,
                            Jwts.claims().subject("12").id("real-summary-acceptance-jti").issuedAt(new Date())
                                    .expiration(Date.from(Instant.now().plusSeconds(3600)))
                                    .add("role", "TEACHER").add("version", 4).build());

                    var identity = mock(IdentityService.class);
                    when(identity.currentCredential(12, 4, "TEACHER", "real-summary-acceptance-jti"))
                            .thenReturn(actor);
                    var workers = new ThreadPoolTaskExecutor();
                    workers.setCorePoolSize(1);
                    workers.setMaxPoolSize(1);
                    workers.setQueueCapacity(1);
                    workers.initialize();
                    var scheduler = new ThreadPoolTaskScheduler();
                    scheduler.setPoolSize(1);
                    scheduler.initialize();
                    try {
                        var credentials = new AiCredentialBoundedExecutor(identity, workers, scheduler);
                        var queries = mock(ScopedQueryService.class);
                        var facts = syntheticFacts();
                        when(queries.overview(actor, null, null, null)).thenReturn(facts);
                        var scopes = mock(QueryScopeGuard.class);
                        var scope = new QueryScopeGuard.Snapshot(actor, List.of("synthetic-grant"));
                        when(scopes.open(actor)).thenReturn(scope);
                        var service = new AiSummarySnapshotService(queries, scopes, credentials,
                                JsonMapper.builder().build(), provider.getBeanProvider(ChatModel.class),
                                new AiMessageSafetyGuard(), mock(AiRateLimitService.class));

                        var snapshot = service.create(actor, credential, null, null, null);
                        for (int attempt = 0; attempt < 3; attempt++) {
                            String answer = service.explain(actor, credential, snapshot.snapshotId(), "127.0.0.1");

                            var lines = answer.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
                            boolean validObservations = !lines.isEmpty() && lines.size() <= 3 && lines.stream()
                                    .allMatch(line -> line.startsWith("•") || line.startsWith("-") || line.startsWith("*"));
                            assertThat(validObservations).isTrue();
                            assertThat(answer.codePointCount(0, answer.length())).isLessThanOrEqualTo(600);
                            boolean excludesSyntheticIdentifiers = !answer.contains("SYNTHETIC_SECRET_COURSE")
                                    && !answer.contains("synthetic-course-id");
                            assertThat(excludesSyntheticIdentifiers).isTrue();
                        }
                    } finally {
                        workers.shutdown();
                        scheduler.shutdown();
                    }
                });
    }

    private static Map<String, Object> syntheticFacts() {
        var facts = new LinkedHashMap<String, Object>();
        facts.put("recordCount", 4);
        facts.put("studentCount", 2);
        facts.put("arithmeticAverage", 80.0);
        facts.put("weightedAverage", 80.0);
        facts.put("gpa", 3.0);
        facts.put("passRate", 100.0);
        facts.put("scoreDistribution", List.of(Map.of("range", "90-100", "count", 1),
                Map.of("range", "80-89", "count", 2), Map.of("range", "60-79", "count", 1)));
        facts.put("courses", List.of(Map.of("courseName", "SYNTHETIC_SECRET_COURSE",
                "courseId", "synthetic-course-id", "recordCount", 4)));
        return facts;
    }

}
