package edu.stusystem.config;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.controller.AiChatController;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.ai.AiMessageStatus;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.dto.ai.AiChartIntent;
import edu.stusystem.dto.ai.AiChartSpec;
import edu.stusystem.dto.ai.AiSummarySnapshot;
import edu.stusystem.mapper.ai.AiConversationRepository;
import edu.stusystem.service.common.ai.AiActiveStreamRegistry;
import edu.stusystem.service.common.ai.AiChartPlanningService;
import edu.stusystem.service.common.ai.AiChartService;
import edu.stusystem.service.common.ai.AiSummarySnapshotService;
import edu.stusystem.service.common.ai.AiChatService;
import edu.stusystem.service.common.ai.AiConversationService;
import edu.stusystem.service.common.ai.AiCredentialBoundedExecutor;
import edu.stusystem.service.common.ai.AiGradeOverviewTool;
import edu.stusystem.service.common.ai.AiGradeWriteTool;
import edu.stusystem.service.common.ai.AiAdministrativeWriteTool;
import edu.stusystem.service.common.ai.AiWriteDraftService;
import edu.stusystem.service.common.ai.AiMessageSafetyGuard;
import edu.stusystem.service.common.ai.AiRateLimitService;
import edu.stusystem.service.common.scope.ScopedQueryService;
import edu.stusystem.service.admin.TeachingAdminService;
import edu.stusystem.service.common.scope.QueryScopeGuard;
import edu.stusystem.service.common.identity.IdentityService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Exercises real Spring AI/OpenAI SDK HTTP and SSE parsing, never an external model. */
class AiProviderStubTest {
    private HttpServer server;
    private ExecutorService workers;
    private final AtomicInteger requests = new AtomicInteger();
    private final CountDownLatch disconnected = new CountDownLatch(1);
    private final CountDownLatch requestStarted = new CountDownLatch(1);
    private volatile java.util.concurrent.atomic.AtomicBoolean chatCredentialValid;
    private volatile JsonNode requestBody;
    private volatile JsonNode firstRequestBody;
    private volatile JsonNode toolFollowupBody;
    private volatile boolean expectedAuthorization;
    private volatile String mode = "text";
    private volatile int toolRequestCount;
    private volatile String summaryAnswer = "stub-ok";
    private AiWriteDraftService routeWriteDrafts;
    private AiChartPlanningService chartPlanning;

    @BeforeEach
    void startStub() throws IOException {
        toolRequestCount = 0;
        toolFollowupBody = null;
        firstRequestBody = null;
        routeWriteDrafts = null;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        workers = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(workers);
        server.createContext("/chat/completions", this::respond);
        server.start();
    }

    @AfterEach
    void stopStub() {
        server.stop(0);
        workers.shutdownNow();
    }

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner().withUserConfiguration(AiModelConfiguration.class)
                .withPropertyValues("ai.assistant.enabled=true", "ai.assistant.api-key=synthetic-test-key",
                        "ai.assistant.base-url=http://127.0.0.1:" + server.getAddress().getPort(),
                        "ai.assistant.timeout=2s");
    }

    @Test
    void configuredClientSendsBoundedChatCompletionAndParsesResponse() {
        runner().run(context -> {
            String result = context.getBean(ChatClient.class).prompt().user("synthetic question").call().content();
            assertThat(result).isEqualTo("stub-ok");
            assertThat(expectedAuthorization).isTrue();
            assertThat(requests.get()).isEqualTo(1);
            assertThat(requestBody.get("model").asText()).isEqualTo("deepseek-chat");
            assertThat(requestBody.get("max_tokens").asInt()).isEqualTo(2048);
            assertThat(requestBody.has("max_completion_tokens")).isFalse();
            assertThat(requestBody.get("messages").get(0).get("content").asText()).isEqualTo("synthetic question");
            assertThat(requestBody.has("tools")).isFalse();
        });
    }

    @Test
    void summaryExplanationAcceptsAtMostThreeEvidenceBasedBulletsAndSendsOnlyMinimizedFacts() {
        mode = "summary-answer";
        summaryAnswer = "• 可见成绩记录数为 4。\n• 平均分为 80。\n• 当前摘要只反映授权范围。";
        runner().run(context -> {
            var result = runSummaryExplanation(context);
            assertThat(result).isEqualTo(summaryAnswer);
            String sentMessages = requestBody.get("messages").toString();
            assertThat(sentMessages).contains("recordCount", "arithmeticAverage")
                    .doesNotContain("Secret Course", "secret-course-id", "9001", "courseName");
        });
    }

    @Test
    void summaryExplanationAcceptsNumbersFromServerGeneratedScoreRangeLabels() {
        mode = "summary-answer";
        summaryAnswer = "• 90-100 分区间有 1 条记录。\n• 80-89.99 分区间有 2 条记录。";
        runner().run(context -> {
            assertThat(runSummaryExplanation(context)).isEqualTo(summaryAnswer);
        });
    }

    @Test
    void emptySummaryDoesNotCallModelOrInventZeroMetrics() {
        mode = "summary-answer";
        summaryAnswer = "• 平均分为 0。";
        runner().run(context -> {
            var result = runEmptySummaryExplanation(context);
            assertThat(result).contains("暂无可用成绩")
                    .doesNotContain("0 分", "平均分");
            assertThat(requestBody).isNull();
        });
    }

    private String runEmptySummaryExplanation(org.springframework.context.ApplicationContext providerContext) {
        var actor = new CurrentUser(12, "synthetic", "Synthetic User", "TEACHER", 4, null);
        var credential = AiCredentialReference.fromAuthenticatedClaims(actor,
                Jwts.claims().subject("12").id("synthetic-empty-summary-jti").issuedAt(new Date())
                        .expiration(Date.from(Instant.now().plusSeconds(3600)))
                        .add("role", "TEACHER").add("version", 4).build());
        var identity = mock(IdentityService.class);
        when(identity.currentCredential(12, 4, "TEACHER", "synthetic-empty-summary-jti")).thenReturn(actor);
        var workers = new ThreadPoolTaskExecutor(); workers.setCorePoolSize(1); workers.setMaxPoolSize(1); workers.initialize();
        var scheduler = new ThreadPoolTaskScheduler(); scheduler.setPoolSize(1); scheduler.initialize();
        try {
            var bounded = new AiCredentialBoundedExecutor(identity, workers, scheduler);
            var queries = mock(ScopedQueryService.class);
            var emptyFacts = new java.util.LinkedHashMap<String, Object>();
            emptyFacts.put("recordCount", 0); emptyFacts.put("studentCount", 0);
            emptyFacts.put("arithmeticAverage", null); emptyFacts.put("weightedAverage", null);
            emptyFacts.put("gpa", null); emptyFacts.put("passRate", null);
            when(queries.overview(actor, null, null, null)).thenReturn(emptyFacts);
            var scopes = mock(QueryScopeGuard.class);
            when(scopes.open(actor)).thenReturn(new QueryScopeGuard.Snapshot(actor, List.of("grant-a")),
                    new QueryScopeGuard.Snapshot(actor, List.of("grant-a")));
            var service = new AiSummarySnapshotService(queries, scopes, bounded, JsonMapper.builder().build(),
                    providerContext.getBeanProvider(ChatModel.class), new AiMessageSafetyGuard(), mock(AiRateLimitService.class));
            var snapshot = service.create(actor, credential, null, null, null);
            return service.explain(actor, credential, snapshot.snapshotId(), "127.0.0.1");
        } finally { workers.shutdown(); scheduler.shutdown(); }
    }

    @Test
    void summaryExplanationRejectsMoreThanThreeObservations() {
        mode = "summary-answer";
        summaryAnswer = "• 观察一\n• 观察二\n• 观察三\n• 观察四";
        runner().run(context -> assertSummaryRejected(context));
    }

    @Test
    void summaryExplanationRejectsNumbersOutsideTheSnapshot() {
        mode = "summary-answer";
        summaryAnswer = "• 平均分为 81。";
        runner().run(context -> assertSummaryRejected(context));
    }

    @Test
    void summaryExplanationRejectsOversizedOutput() {
        mode = "summary-answer";
        summaryAnswer = "• " + "摘要内容".repeat(220);
        runner().run(context -> assertSummaryRejected(context));
    }

    private void assertSummaryRejected(org.springframework.context.ApplicationContext context) {
        var failure = assertThrows(edu.stusystem.common.ApiException.class, () -> runSummaryExplanation(context));
        assertThat(failure.code()).isEqualTo("AI_RESPONSE_UNSAFE");
    }

    private String runSummaryExplanation(org.springframework.context.ApplicationContext providerContext) {
        var actor = new CurrentUser(12, "synthetic", "Synthetic User", "TEACHER", 4, null);
        var credential = AiCredentialReference.fromAuthenticatedClaims(actor,
                Jwts.claims().subject("12").id("synthetic-summary-jti").issuedAt(new Date())
                        .expiration(Date.from(Instant.now().plusSeconds(3600)))
                        .add("role", "TEACHER").add("version", 4).build());
        var identity = mock(IdentityService.class);
        when(identity.currentCredential(12, 4, "TEACHER", "synthetic-summary-jti")).thenReturn(actor);
        var aiWorkers = new ThreadPoolTaskExecutor();
        aiWorkers.setCorePoolSize(1); aiWorkers.setMaxPoolSize(1); aiWorkers.setQueueCapacity(2); aiWorkers.initialize();
        var credentialScheduler = new ThreadPoolTaskScheduler();
        credentialScheduler.setPoolSize(1); credentialScheduler.initialize();
        try {
            var bounded = new AiCredentialBoundedExecutor(identity, aiWorkers, credentialScheduler);
            var queries = mock(ScopedQueryService.class);
            var facts = Map.<String, Object>of("recordCount", 4, "studentCount", 2, "arithmeticAverage", 80.0,
                    "weightedAverage", 80.0, "gpa", 3.0, "passRate", 100.0,
                    "scoreDistribution", List.of(Map.of("range", "90-100", "count", 1),
                            Map.of("range", "80-89.99", "count", 2), Map.of("range", "70-79.99", "count", 1),
                            Map.of("range", "60-69.99", "count", 0), Map.of("range", "0-59.99", "count", 0)),
                    "courses", List.of(Map.of("courseName", "Secret Course", "courseId", "secret-course-id", "number", 9001)));
            when(queries.overview(actor, null, null, null)).thenReturn(facts);
            var scopes = mock(QueryScopeGuard.class);
            when(scopes.open(actor)).thenReturn(new QueryScopeGuard.Snapshot(actor, List.of("grant-a")));
            var service = new AiSummarySnapshotService(queries, scopes, bounded, JsonMapper.builder().build(),
                    providerContext.getBeanProvider(ChatModel.class), new AiMessageSafetyGuard(), mock(AiRateLimitService.class));
            var snapshot = service.create(actor, credential, null, null, null);
            return service.explain(actor, credential, snapshot.snapshotId(), "127.0.0.1");
        } finally {
            aiWorkers.shutdown();
            credentialScheduler.shutdown();
        }
    }

    @Test
    void toolCallsAreParsedButNeverAutomaticallyExecuted() {
        mode = "tool";
        var callback = FunctionToolCallback.<SyntheticQuery, String>builder("synthetic_fact", query -> {
            throw new AssertionError("Core wiring must not execute tools");
        }).inputType(SyntheticQuery.class).description("Synthetic stub only").build();
        runner().run(context -> {
            var response = context.getBean(ChatClient.class).prompt().user("synthetic tool question")
                    .options(OpenAiChatOptions.builder().toolCallbacks(callback)).call().chatResponse();
            assertThat(response).isNotNull();
            assertThat(response.hasToolCalls()).isTrue();
            assertThat(response.getResult().getOutput().getToolCalls().getFirst().name()).isEqualTo("synthetic_fact");
            assertThat(requestBody.get("tools").size()).isEqualTo(1);
            assertThat(requestBody.get("tools").get(0).get("function").get("parameters")
                    .get("properties").has("termId")).isTrue();
            assertThat(requests.get()).isEqualTo(1);
        });
    }

    @Test
    void explicitlyAddedAdvisorExecutesOnlyTheRequestScopedToolAndContinuesModelTurn() {
        mode = "tool-execute";
        runner().run(context -> {
            var calls = new AtomicInteger();
            var callback = FunctionToolCallback.<SyntheticQuery, String>builder("synthetic_fact", query -> {
                calls.incrementAndGet();
                return "synthetic aggregate: 2 records";
            }).inputType(SyntheticQuery.class).description("Synthetic aggregate").build();
            ChatClient scoped = ChatClient.builder(context.getBean(ChatModel.class))
                    .defaultAdvisors(ToolCallingAdvisor.builder().build()).build();
            String answer = scoped.prompt().user("query the allowed synthetic aggregate")
                    .toolCallbacks(callback).call().content();
            assertThat(answer).isEqualTo("stub-ok");
            assertThat(calls.get()).isEqualTo(1);
            assertThat(toolRequestCount).isEqualTo(2);
        });
    }

    record SyntheticQuery(String termId) {}

    @Test
    void streamingCompletesThroughRealSdk() {
        mode = "stream";
        runner().run(context -> {
            var parts = context.getBean(ChatClient.class).prompt().user("synthetic stream")
                    .stream().content().collectList().block(Duration.ofSeconds(5));
            assertThat(String.join("", parts)).isEqualTo("stub-ok");
            assertThat(requestBody.get("stream").asBoolean()).isTrue();
        });
    }

    @Test
    void completedModelTextCanBeDeliveredUsingMvcSseEmitter() {
        mode = "stream";
        runner().run(context -> {
            var mvc = MockMvcBuilders.standaloneSetup(new SyntheticMvcController(context.getBean(ChatClient.class))).build();
            var pending = mvc.perform(post("/synthetic-ai-stream"))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM)).andReturn();
            assertThat(completed.getResponse().getContentAsString()).contains("event:content_delta", "data:stub-ok");
        });
    }

    @Test
    void cancellingSubscriptionClosesProviderStream() {
        mode = "continuous";
        runner().run(context -> {
            var first = context.getBean(ChatClient.class).prompt().user("synthetic cancel")
                    .stream().content().next().block(Duration.ofSeconds(5));
            assertThat(first).isEqualTo("stub-ok");
            assertThat(disconnected.await(4, TimeUnit.SECONDS)).isTrue();
            assertThat(requests.get()).isEqualTo(1);
        });
    }

    @Test
    void providerFailureIsNotRetried() {
        mode = "unavailable";
        runner().run(context -> {
            assertThrows(RuntimeException.class, () -> context.getBean(ChatClient.class)
                    .prompt().user("synthetic failure").call().content());
            assertThat(requests.get()).isEqualTo(1);
        });
    }

    @Test
    void stalledProviderIsBoundedByConfiguredTimeout() {
        mode = "stall";
        runner().withPropertyValues("ai.assistant.timeout=100ms").run(context -> {
            long started = System.nanoTime();
            assertThrows(RuntimeException.class, () -> context.getBean(ChatClient.class)
                    .prompt().user("synthetic timeout").call().content());
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(3));
            assertThat(requests.get()).isEqualTo(1);
        });
    }

    @Test
    void chatRouteBuffersAndValidatesTheFullAnswerBeforeSseContent() throws Exception {
        mode = "text";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "safe-question", "GPA 如何计算？")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM)).andReturn();
            String body = completed.getResponse().getContentAsString();
            assertThat(body).contains("event:message_start", "event:content_delta", "stub-ok", "event:message_end", "completed");
            assertThat(body.indexOf("event:message_start")).isLessThan(body.indexOf("event:content_delta"));
            assertThat(firstRequestBody.get("messages").get(0).get("content").asText()).contains("只使用简体中文");
            assertChatSseFrames(body, conversationId, message.id(), "safe-question");
            verify(conversations).completeMessage(any(), eq(credential), eq(conversationId), eq(message.id()),
                    eq("stub-ok"), isNull());
        });
    }

    @Test
    void repeatedClientRequestIdReusesTheMessageButNeverCallsTheProviderTwice() throws Exception {
        mode = "text";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            when(conversations.beginMessage(any(), any(), eq(conversationId), eq("retry-same-id"), anyString()))
                    .thenReturn(message);
            when(conversations.claimMessage(any(), any(), eq(conversationId), eq(message.id())))
                    .thenReturn(true, false);

            var first = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "retry-same-id", "GPA 如何计算？")))
                    .andExpect(request().asyncStarted()).andReturn();
            first.getAsyncResult(5000);
            var firstResult = mvc.perform(asyncDispatch(first)).andExpect(status().isOk()).andReturn();
            assertThat(firstResult.getResponse().getContentAsString()).contains("event:message_end", "completed");
            int providerRequestsAfterFirst = requests.get();

            mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "retry-same-id", "GPA 如何计算？")))
                    .andExpect(status().isConflict())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code")
                            .value("AI_REQUEST_CONFLICT"));

            assertThat(requests.get()).isEqualTo(providerRequestsAfterFirst);
            verify(conversations, times(2)).beginMessage(any(), any(), eq(conversationId), eq("retry-same-id"), anyString());
            verify(conversations, times(2)).claimMessage(any(), any(), eq(conversationId), eq(message.id()));
            verify(conversations, times(1)).completeMessage(any(), eq(credential), eq(conversationId), eq(message.id()),
                    eq("stub-ok"), isNull());
        });
    }

    @Test
    void adminChatRegistersProfileAccountAndScopeDraftToolsWithoutSecretInputs() throws Exception {
        mode = "text";
        runChatRoute(new CurrentUser(1, "synthetic-admin", "Synthetic Admin", "ADMIN", 1, null),
                (mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
                    var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                                    AiCredentialReference.class.getName(), credential)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(chatJson(conversationId, "admin-write-tools", "新增一名学生档案")))
                            .andExpect(request().asyncStarted()).andReturn();
                    pending.getAsyncResult(5000);
                    mvc.perform(asyncDispatch(pending)).andExpect(status().isOk());
                    String providerRequest = firstRequestBody.toString();
                    assertThat(providerRequest).contains("prepare_student_create", "prepare_student_update", "prepare_student_delete",
                            "prepare_account_create", "prepare_account_update", "prepare_account_delete",
                            "prepare_course_scope_replace", "prepare_class_scope_replace");
                    assertThat(providerRequest).doesNotContain("studentNo", "businessNo", "temporaryPassword",
                            "currentPassword", "confirmationToken");
                });
    }

    @Test
    void adminChatEmitsTheDraftPreparedByItsToolInTheTerminalSseFrames() throws Exception {
        mode = "admin-write-student";
        CurrentUser admin = new CurrentUser(1, "synthetic-admin", "Synthetic Admin", "ADMIN", 1, null);
        runChatRoute(admin, (mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            UUID draftId = UUID.randomUUID();
            when(teaching.list("departments")).thenReturn(List.of(Map.of("id", "99111", "name", "Synthetic Department")));
            when(teaching.list("classes")).thenReturn(List.of(Map.of("id", "99112", "name", "Synthetic Class")));
            when(routeWriteDrafts.prepare(eq(admin), eq(credential), eq(conversationId), eq("STUDENT_CREATE"), anyMap()))
                    .thenReturn(Map.of("draftId", draftId.toString()));
            when(routeWriteDrafts.get(eq(admin), eq(credential), eq(draftId))).thenReturn(Map.of(
                    "draftId", draftId.toString(), "operation", "STUDENT_CREATE", "state", "PREPARED",
                    "requiresInput", List.of("studentNo"), "expiresAt", "2026-12-12T17:00:00Z",
                    "before", Map.of(), "after", Map.of("fullName", "Synthetic Student")));

            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "admin-write-student-draft", "新增一个学生档案")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            String sse = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(sse).contains("event:write_draft_ready", draftId.toString(), "STUDENT_CREATE",
                    "event:message_end", "completed").doesNotContain("event:write_draft_failed");
            var payloadCaptor = org.mockito.ArgumentCaptor.forClass(Map.class);
            verify(routeWriteDrafts).prepare(eq(admin), eq(credential), eq(conversationId), eq("STUDENT_CREATE"),
                    payloadCaptor.capture());
            assertThat(payloadCaptor.getValue()).containsEntry("gender", "MALE")
                    .containsEntry("major", "计算机")
                    .containsEntry("departmentId", "99111")
                    .containsEntry("classId", "99112");
            verify(routeWriteDrafts).get(eq(admin), eq(credential), eq(draftId));
            assertChatSseFrames(sse, conversationId, message.id(), "admin-write-student-draft");
        });
    }

    @Test
    void adminChatExecutesVisibleDirectoryToolAndReturnsOnlySafeNamesToModel() throws Exception {
        mode = "admin-options";
        CurrentUser admin = new CurrentUser(1, "synthetic-admin", "Synthetic Admin", "ADMIN", 1, null);
        runChatRoute(admin, (mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            when(teaching.list("departments")).thenReturn(List.of(Map.of("id", "99101",
                    "name", "Synthetic Department", "student_no", "PRIVATE-STUDENT-NO",
                    "username", "PRIVATE-USERNAME", "email", "PRIVATE-EMAIL", "phone", "PRIVATE-PHONE")));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "admin-list-options", "列出可见学院名称")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            assertThat(completed.getResponse().getContentAsString()).contains("event:content_delta", "stub-ok");
            assertThat(toolRequestCount).isEqualTo(3); // The first-turn title is generated after the tool continuation.
            assertThat(firstRequestBody.toString()).contains("list_visible_admin_options");
            assertThat(toolFollowupBody).isNotNull();
            JsonNode messages = toolFollowupBody.get("messages");
            JsonNode toolMessage = messages.get(messages.size() - 1);
            assertThat(toolMessage.get("role").asText()).isEqualTo("tool");
            assertThat(toolMessage.get("content").asText()).contains("Synthetic Department")
                    .doesNotContain("99101", "PRIVATE-STUDENT-NO", "PRIVATE-USERNAME",
                            "PRIVATE-EMAIL", "PRIVATE-PHONE");
            verify(teaching).list("departments");
        });
    }

    @Test
    void unsafeFullAnswerIsRejectedWithoutAnyContentDelta() throws Exception {
        mode = "sensitive";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "unsafe-question", "GPA 如何计算？")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("event:error", "AI_RESPONSE_UNSAFE").doesNotContain("event:content_delta");
            assertChatSseFrames(body, conversationId, message.id(), "unsafe-question");
            verify(conversations).finishMessage(credential, conversationId, message.id(), AiMessageStatus.FAILED);
        });
    }

    @Test
    void englishOnlyFullAnswerIsRejectedWithoutAnyContentDelta() throws Exception {
        mode = "english";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "english-question", "GPA 如何计算？")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("event:error", "AI_RESPONSE_UNSAFE", "AI 回答未使用中文").doesNotContain("event:content_delta");
            assertChatSseFrames(body, conversationId, message.id(), "english-question");
            verify(conversations).finishMessage(credential, conversationId, message.id(), AiMessageStatus.FAILED);
        });
    }

    @Test
    void individualStudentGradeQuestionUsesStudentGradeToolAndReturnsAuthorizedRecords() throws Exception {
        mode = "student-grades";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            when(scopedQueries.students(any(CurrentUser.class), isNull(), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(), "total", 0));
            when(scopedQueries.students(any(CurrentUser.class), isNull(), eq("测试学生"), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(Map.of("id", "1", "full_name", "测试学生", "class_name", "Test Class")), "total", 1));
            when(scopedQueries.studentDetail(any(CurrentUser.class), eq(1L), isNull(), isNull()))
                    .thenReturn(Map.of("records", List.of(Map.of("course_name", "数据结构", "term_name", "Seed Term 1",
                            "credits_snapshot", 3, "assessment_type", "EXAM", "score_value", 90, "grade_point", 4)), "summaries", List.of()));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "individual-question", "查一下这个同学的成绩")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("event:content_delta", "测试学生的成绩如下", "数据结构 90 分", "event:message_end", "completed");
            verify(scopedQueries).studentDetail(any(CurrentUser.class), eq(1L), isNull(), isNull());
            assertThat(toolFollowupBody).isNotNull();
            JsonNode sentMessages = toolFollowupBody.get("messages");
            JsonNode toolMessage = sentMessages.get(sentMessages.size() - 1);
            assertThat(toolMessage.get("role").asText()).isEqualTo("tool");
            assertThat(toolMessage.get("content").asText()).contains("测试学生", "数据结构", "90")
                    .doesNotContain("student_no", "00012345678901234567", "studentId");
        });
    }

    @Test
    void visibleStudentGradeIntentAnswersDirectlyFromScopedLookup() throws Exception {
        mode = "text";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var student = Map.<String, Object>of("id", "1", "full_name", "测试学生", "class_name", "Test Class");
            when(scopedQueries.students(any(CurrentUser.class), isNull(), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(student), "total", 1));
            when(scopedQueries.students(any(CurrentUser.class), isNull(), eq("测试学生"), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(student), "total", 1));
            when(scopedQueries.options(any(CurrentUser.class), eq(edu.stusystem.entity.scope.ScopeResource.TERM), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(), "total", 0));
            when(scopedQueries.options(any(CurrentUser.class), eq(edu.stusystem.entity.scope.ScopeResource.CLASS), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(), "total", 0));
            when(scopedQueries.options(any(CurrentUser.class), eq(edu.stusystem.entity.scope.ScopeResource.COURSE), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(), "total", 0));
            when(scopedQueries.studentDetail(any(CurrentUser.class), eq(1L), isNull(), isNull()))
                    .thenReturn(Map.of("records", List.of(Map.of("course_name", "数据结构", "term_name", "Seed Term 1",
                            "credits_snapshot", 3, "assessment_type", "EXAM", "score_value", 90, "grade_point", 4)), "summaries", List.of()));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "visible-student-question", "测试学生的成绩有哪些")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("event:content_delta", "测试学生", "数据结构", "90", "event:message_end", "completed");
            verify(scopedQueries).studentDetail(any(CurrentUser.class), eq(1L), isNull(), isNull());
            assertThat(requests.get()).isEqualTo(1); // Only the short title generation call reaches the provider.
        });
    }

    @Test
    void explicitGradeUpdatePreparesDraftWithoutModelToolCall() throws Exception {
        mode = "text";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var student = Map.<String, Object>of("id", "1", "full_name", "测试学生", "class_name", "Test Class");
            when(scopedQueries.students(any(CurrentUser.class), isNull(), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(student), "total", 1));
            when(scopedQueries.options(any(CurrentUser.class), eq(ScopeResource.COURSE), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(Map.of("id", "21", "name", "数据结构")), "total", 1));
            when(scopedQueries.options(any(CurrentUser.class), eq(ScopeResource.TERM), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(), "total", 0));
            when(scopedQueries.students(any(CurrentUser.class), isNull(), eq("测试学生"), eq(1), eq(50)))
                    .thenReturn(Map.of("items", List.of(student), "total", 1));
            when(scopedQueries.options(any(CurrentUser.class), eq(ScopeResource.COURSE), eq("数据结构"), eq(1), eq(50)))
                    .thenReturn(Map.of("items", List.of(Map.of("id", "21", "name", "数据结构")), "total", 1));
            when(scopedQueries.grades(any(CurrentUser.class), eq(1L), isNull(), isNull(), eq(21L), eq(1), eq(2)))
                    .thenReturn(Map.of("items", List.of(Map.of("id", "501", "version", "3")), "total", 1));
            UUID draftId = UUID.randomUUID();
            when(routeWriteDrafts.prepare(any(), any(), any(), eq("GRADE_UPDATE"), anyMap()))
                    .thenReturn(Map.of("draftId", draftId.toString()));
            when(routeWriteDrafts.get(any(), any(), eq(draftId)))
                    .thenReturn(Map.of("draftId", draftId.toString(), "operation", "GRADE_UPDATE", "state", "PREPARED"));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "visible-grade-update", "测试学生的数据结构成绩改为98")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("已准备成绩修改草稿", "event:write_draft_ready", draftId.toString(),
                    "event:message_end", "completed");
            verify(routeWriteDrafts).prepare(any(), any(), any(), eq("GRADE_UPDATE"),
                    eq(Map.of("gradeId", "501", "version", "3", "score", "98")));
            assertThat(requests.get()).isEqualTo(1);
        });
    }

    @Test
    void titleGenerationFailureFallsBackToTheFirstUserMessage() throws Exception {
        mode = "title-fail";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "title-fallback", "请简短介绍一下你的功能")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("event:content_delta", "stub-ok", "event:message_end", "completed");
            verify(conversations).updateGeneratedTitle(any(), eq(credential), eq(conversationId),
                    eq("请简短介绍一下你的功能"));
        });
    }

    @Test
    void explicitTermUpdatePreparesDraftWithDestinationTerm() throws Exception {
        mode = "text";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var student = Map.<String, Object>of("id", "1", "full_name", "测试学生", "class_name", "Test Class");
            when(scopedQueries.students(any(CurrentUser.class), isNull(), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(student), "total", 1));
            when(scopedQueries.options(any(CurrentUser.class), eq(ScopeResource.COURSE), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(Map.of("id", "21", "name", "数据结构")), "total", 1));
            when(scopedQueries.options(any(CurrentUser.class), eq(ScopeResource.TERM), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(
                            Map.of("id", "31", "name", "Seed Term 1"),
                            Map.of("id", "32", "name", "Seed Term 2")), "total", 2));
            when(scopedQueries.students(any(CurrentUser.class), isNull(), eq("测试学生"), eq(1), eq(50)))
                    .thenReturn(Map.of("items", List.of(student), "total", 1));
            when(scopedQueries.options(any(CurrentUser.class), eq(ScopeResource.COURSE), eq("数据结构"), eq(1), eq(50)))
                    .thenReturn(Map.of("items", List.of(Map.of("id", "21", "name", "数据结构")), "total", 1));
            when(scopedQueries.options(any(CurrentUser.class), eq(ScopeResource.TERM), eq("Seed Term 2"), eq(1), eq(50)))
                    .thenReturn(Map.of("items", List.of(Map.of("id", "32", "name", "Seed Term 2")), "total", 1));
            when(scopedQueries.grades(any(CurrentUser.class), eq(1L), isNull(), isNull(), eq(21L), eq(1), eq(2)))
                    .thenReturn(Map.of("items", List.of(Map.of("id", "501", "version", "3")), "total", 1));
            UUID draftId = UUID.randomUUID();
            when(routeWriteDrafts.prepare(any(), any(), any(), eq("GRADE_UPDATE"), anyMap()))
                    .thenReturn(Map.of("draftId", draftId.toString()));
            when(routeWriteDrafts.get(any(), any(), eq(draftId)))
                    .thenReturn(Map.of("draftId", draftId.toString(), "operation", "GRADE_UPDATE", "state", "PREPARED"));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "visible-term-update", "测试学生的数据结构学期改为Seed Term 2")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("已准备成绩修改草稿", "event:write_draft_ready", draftId.toString(),
                    "event:message_end", "completed");
            verify(routeWriteDrafts).prepare(any(), any(), any(), eq("GRADE_UPDATE"),
                    eq(Map.of("gradeId", "501", "version", "3", "termId", "32")));
            assertThat(requests.get()).isEqualTo(1);
        });
    }

    @Test
    void followUpMessageReceivesCompletedConversationHistory() throws Exception {
        mode = "text";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var prior = new AiConversationRepository.Message(UUID.randomUUID(), conversationId, "prior-request", "USER",
                    "COMPLETED", 1, "测试学生的数据结构学期改为Seed Term 2",
                    "我尝试查询可见的学生、课程和学期名称，但工具返回：无法列出该选项，可能不在当前授权范围内。请确认后我再准备草案。");
            when(conversations.messages(any(), any(), any())).thenReturn(List.of(prior));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "continue-yes", "是")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("event:content_delta", "stub-ok", "event:message_end", "completed");
            JsonNode sent = firstRequestBody.get("messages");
            assertThat(sent.toString()).contains("测试学生的数据结构学期改为Seed Term 2", "请确认后我再准备草案", "是");
            assertThat(sent.get(0).get("role").asText()).isEqualTo("system");
            assertThat(sent.get(0).get("content").asText()).contains("对话历史");
            assertThat(sent.get(sent.size() - 1).get("role").asText()).isEqualTo("user");
            assertThat(sent.get(sent.size() - 1).get("content").asText()).isEqualTo("是");
        });
    }

    @Test
    void shortAffirmationAfterPreparedDraftDoesNotCreateADuplicateDraft() throws Exception {
        mode = "text";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var prior = new AiConversationRepository.Message(UUID.randomUUID(), conversationId, "prior-draft", "USER",
                    "COMPLETED", 1, "测试学生的数据结构成绩改为98",
                    "已准备成绩修改草稿。请在应用内检查完整预览并输入当前账户密码确认；草稿尚未写入成绩。");
            when(conversations.messages(any(), any(), any())).thenReturn(List.of(prior));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "continue-after-draft", "是")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("草稿已经准备好", "请在当前对话的草稿卡片中", "event:message_end", "completed")
                    .doesNotContain("event:write_draft_ready", "event:error");
            verify(routeWriteDrafts, never()).prepare(any(), any(), any(), anyString(), anyMap());
            assertThat(requests.get()).isEqualTo(1);
        });
    }

    @Test
    void staffAccountCreateIntentPreparesDraftWithoutModelToolCall() throws Exception {
        mode = "text";
        runChatRoute(new CurrentUser(1, "admin", "Synthetic Admin", "ADMIN", 1, null),
                (mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            UUID draftId = UUID.randomUUID();
            when(routeWriteDrafts.prepare(any(), any(), any(), eq("ACCOUNT_CREATE"), anyMap()))
                    .thenReturn(Map.of("draftId", draftId.toString()));
            when(routeWriteDrafts.get(any(), any(), eq(draftId)))
                    .thenReturn(Map.of("draftId", draftId.toString(), "operation", "ACCOUNT_CREATE",
                            "state", "PREPARED", "requiresInput", List.of("businessNo", "username")));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "staff-account-create",
                                    "新增一个教职工账户 李老师")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("已准备教职工账户创建草稿", "event:write_draft_ready", draftId.toString(),
                    "ACCOUNT_CREATE", "event:message_end", "completed");
            verify(routeWriteDrafts).prepare(any(), any(), any(), eq("ACCOUNT_CREATE"),
                    eq(Map.of("realName", "李老师", "role", "TEACHER", "status", "ACTIVE")));
            verify(routeWriteDrafts).get(any(), any(), eq(draftId));
            assertThat(requests.get()).isEqualTo(1); // Only the first-turn title reaches the provider.
        });
    }

    @Test
    void staffAccountCreateFollowUpUsesRecentConversationContext() throws Exception {
        mode = "text";
        runChatRoute(new CurrentUser(1, "admin", "Synthetic Admin", "ADMIN", 1, null),
                (mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var prior = new AiConversationRepository.Message(UUID.randomUUID(), conversationId, "prior-create-intent",
                    "USER", "COMPLETED", 1, "我要新增一个老师",
                    "请提供这位老师的真实姓名、角色和账户状态。");
            when(conversations.messages(any(), any(), any())).thenReturn(List.of(prior));
            UUID draftId = UUID.randomUUID();
            when(routeWriteDrafts.prepare(any(), any(), any(), eq("ACCOUNT_CREATE"), anyMap()))
                    .thenReturn(Map.of("draftId", draftId.toString()));
            when(routeWriteDrafts.get(any(), any(), eq(draftId)))
                    .thenReturn(Map.of("draftId", draftId.toString(), "operation", "ACCOUNT_CREATE",
                            "state", "PREPARED", "requiresInput", List.of("businessNo", "username")));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "staff-account-follow-up", "王老师 启用")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("已准备教职工账户创建草稿", "event:write_draft_ready", draftId.toString(),
                    "event:message_end", "completed");
            verify(routeWriteDrafts).prepare(any(), any(), any(), eq("ACCOUNT_CREATE"),
                    eq(Map.of("realName", "王老师", "role", "TEACHER", "status", "ACTIVE")));
        });
    }

    @Test
    void visibleStudentDeleteIntentPreparesDraftWithoutModelToolCall() throws Exception {
        mode = "text";
        runChatRoute(new CurrentUser(1, "admin", "Synthetic Admin", "ADMIN", 1, null), (mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var student = Map.<String, Object>of("id", "9898", "full_name", "Seed Student 098", "class_name", "Seed Class 08");
            when(scopedQueries.students(any(CurrentUser.class), isNull(), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(student), "total", 1));
            when(scopedQueries.students(any(CurrentUser.class), isNull(), eq("Seed Student 098"), eq(1), eq(50)))
                    .thenReturn(Map.of("items", List.of(student), "total", 1));
            UUID draftId = UUID.randomUUID();
            when(routeWriteDrafts.prepare(any(), any(), any(), eq("STUDENT_DELETE"), anyMap()))
                    .thenReturn(Map.of("draftId", draftId.toString()));
            when(routeWriteDrafts.get(any(), any(), eq(draftId)))
                    .thenReturn(Map.of("draftId", draftId.toString(), "operation", "STUDENT_DELETE", "state", "PREPARED"));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "visible-student-delete", "删除 Seed Student 098")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("已准备学生档案删除草稿", "event:write_draft_ready", draftId.toString(),
                    "event:message_end", "completed");
            verify(routeWriteDrafts).prepare(any(), any(), any(), eq("STUDENT_DELETE"),
                    eq(Map.of("studentId", "9898", "unbindAccount", true)));
            verify(routeWriteDrafts).get(any(), any(), eq(draftId));
            assertThat(requests.get()).isEqualTo(1); // Only the title generation reaches the provider.
        });
    }

    @Test
    void visibleStudentDeleteWithGradesExplainsProtectionWithoutDraft() throws Exception {
        mode = "text";
        runChatRoute(new CurrentUser(1, "admin", "Synthetic Admin", "ADMIN", 1, null), (mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var student = Map.<String, Object>of("id", "9898", "full_name", "Seed Student 098", "class_name", "Seed Class 08");
            when(scopedQueries.students(any(CurrentUser.class), isNull(), isNull(), eq(1), eq(100)))
                    .thenReturn(Map.of("items", List.of(student), "total", 1));
            when(scopedQueries.students(any(CurrentUser.class), isNull(), eq("Seed Student 098"), eq(1), eq(50)))
                    .thenReturn(Map.of("items", List.of(student), "total", 1));
            when(routeWriteDrafts.prepare(any(), any(), any(), eq("STUDENT_DELETE"), anyMap()))
                    .thenThrow(new ApiException(HttpStatus.CONFLICT, "STUDENT_HAS_GRADES", "已有成绩的学生档案不能删除"));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "visible-student-delete-bound", "删除 Seed Student 098")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("已有成绩", "不能删除", "event:message_end", "completed")
                    .doesNotContain("event:error", "event:write_draft_ready");
            verify(routeWriteDrafts, never()).get(any(), any(), any());
            assertThat(requests.get()).isEqualTo(1);
        });
    }

    @Test
    void scopedSummaryToolExecutesThenReturnsOnlyAggregateToModel() throws Exception {
        mode = "scoped-query";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "scoped-query", "查询当前授权范围的成绩平均分和及格率")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString();
            assertThat(body).contains("event:content_delta", "stub-ok", "event:message_end");
            assertThat(toolRequestCount).isEqualTo(3); // One additional bounded request generates the first-turn title.
            verify(scopedQueries).overview(any(CurrentUser.class), isNull(), isNull(), isNull());
            assertThat(toolFollowupBody).isNotNull();
            JsonNode sentMessages = toolFollowupBody.get("messages");
            JsonNode toolMessage = sentMessages.get(sentMessages.size() - 1);
            assertThat(toolMessage).isNotNull();
            assertThat(toolMessage.get("role").asText()).isEqualTo("tool");
            assertThat(toolMessage.get("content").asText()).contains("weightedAverage", "recordCount")
                    .doesNotContain("studentId", "student_id", "full_name", "unsafeText", "86.5");
        });
    }

    @Test
    void scopedDataQuestionIsNotAnsweredWhenModelSkipsTheQueryTool() throws Exception {
        mode = "no-tool";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "no-tool-request", "查询我的成绩平均分")))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("event:error", "AI_TOOL_UNAVAILABLE").doesNotContain("event:content_delta");
            verify(scopedQueries, never()).overview(any(), any(), any(), any());
        });
    }

    @Test
    void textOnlyModeInstructsModelAndRemovesAsciiBarCharts() throws Exception {
        mode = "ascii-answer";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "text-mode-ascii", "请给出一条学习建议", false)))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("当前为文字说明", "结论:成绩稳定", "event:message_end", "completed")
                    .doesNotContain("█", "```");
            String system = firstRequestBody.get("messages").get(0).get("content").asText();
            assertThat(system).contains("文字”模式", "ASCII", "禁止输出任何图表", "实际调用查询或准备工具");
        });
    }

    @Test
    void enabledChartIsEmittedAfterTheAssistantTextAsASeparateReadyBlock() throws Exception {
        mode = "chart-asks-scope";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var spec = new AiChartSpec(1, UUID.randomUUID(), UUID.randomUUID(), AiChartIntent.ChartType.LINE,
                    AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE, "按学期平均分", "分", "授权班级与课程交集",
                    List.of("学期A", "学期B"), List.of(new AiChartSpec.Series("平均分",
                    List.of(new java.math.BigDecimal("80.0"), new java.math.BigDecimal("82.0")), List.of(2L, 2L), List.of(1L, 1L))),
                    Instant.now(), List.of());
            var intent = new AiChartIntent(UUID.randomUUID(), AiChartIntent.ChartType.LINE,
                    AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE, AiChartIntent.ChartGroup.TERM);
            when(chartPlanning.prepare(any(), any(), any(), anyString(), anyList(), anyBoolean()))
                    .thenReturn(AiChartPlanningService.Outcome.ready(spec, intent));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "chart-request", "请生成成绩分布图" , true)))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).as("SSE body").contains("event:content_delta");
            int startIndex = body.indexOf("event:message_start");
            int pendingIndex = body.indexOf("event:chart_pending");
            int textIndex = body.indexOf("event:content_delta");
            int chartIndex = body.indexOf("event:chart_ready");
            int endIndex = body.indexOf("event:message_end");
            assertThat(startIndex).isGreaterThanOrEqualTo(0);
            assertThat(pendingIndex).isGreaterThan(startIndex);
            assertThat(textIndex).isGreaterThanOrEqualTo(0);
            assertThat(textIndex).isGreaterThan(pendingIndex);
            assertThat(chartIndex).isGreaterThan(textIndex);
            assertThat(endIndex).isGreaterThan(chartIndex);
            assertChatSseFrames(body, conversationId, message.id(), "chart-request");
            String pendingFrame = java.util.Arrays.stream(body.split("\\r?\\n\\r?\\n"))
                    .filter(frame -> frame.startsWith("event:chart_pending")).findFirst().orElseThrow();
            JsonNode pendingEvent = JsonMapper.builder().build().readTree(pendingFrame.lines()
                    .filter(line -> line.startsWith("data:")).findFirst().orElseThrow().substring(5).trim());
            assertThat(pendingEvent.path("conversationId").asText()).isEqualTo(conversationId.toString());
            assertThat(pendingEvent.path("messageId").asText()).isEqualTo(message.id().toString());
            assertThat(pendingEvent.path("clientRequestId").asText()).isEqualTo("chart-request");
            assertThat(pendingEvent.path("status").asText()).isEqualTo("preparing");
            assertThat(pendingEvent.path("sequence").asInt()).isEqualTo(1);
            assertThat(body).contains(spec.chartId().toString(), spec.datasetId().toString());
            assertThat(body).contains("已按当前授权范围生成图表")
                    .doesNotContain("请提供确切学期班级课程名称");
            String system = firstRequestBody.get("messages").get(0).get("content").asText();
            assertThat(system).contains("图表”模式", "不得用 ASCII");
            verify(conversations).completeMessage(any(), eq(credential), eq(conversationId), eq(message.id()),
                    anyString(), isNull());
        });
    }

    @Test
    void chartProviderFailureEndsWithSafeErrorWithoutTextOrChartReady() throws Exception {
        mode = "unavailable";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var spec = new AiChartSpec(1, UUID.randomUUID(), UUID.randomUUID(), AiChartIntent.ChartType.LINE,
                    AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE, "按学期平均分", "分", "授权班级与课程交集",
                    List.of("学期A", "学期B"), List.of(new AiChartSpec.Series("平均分",
                    List.of(new java.math.BigDecimal("80.0"), new java.math.BigDecimal("82.0")),
                    List.of(2L, 2L), List.of(1L, 1L))), Instant.now(), List.of());
            var intent = new AiChartIntent(UUID.randomUUID(), AiChartIntent.ChartType.LINE,
                    AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE, AiChartIntent.ChartGroup.TERM);
            when(chartPlanning.prepare(any(), any(), any(), anyString(), anyList(), anyBoolean()))
                    .thenReturn(AiChartPlanningService.Outcome.ready(spec, intent));

            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "chart-provider-failure", "生成图表", true)))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("event:message_start", "event:chart_pending", "event:error",
                    "AI_PROVIDER_UNAVAILABLE")
                    .doesNotContain("event:content_delta", "event:chart_ready", "stub-ok", spec.chartId().toString());
            assertThat(body.indexOf("event:chart_pending")).isLessThan(body.indexOf("event:error"));
            assertChatSseFrames(body, conversationId, message.id(), "chart-provider-failure");
            verify(conversations).finishMessage(credential, conversationId, message.id(), AiMessageStatus.FAILED);
        });
    }

    @Test
    void cancellingWhileChartIntentPlanningStopsWorkAndEndsWithoutTextOrChart() throws Exception {
        mode = "text";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var planningStarted = new CountDownLatch(1);
            var planningInterrupted = new CountDownLatch(1);
            when(chartPlanning.prepare(any(), any(), any(), anyString(), anyList(), anyBoolean())).thenAnswer(invocation -> {
                planningStarted.countDown();
                try {
                    new CountDownLatch(1).await();
                    throw new AssertionError("chart planning should be cancelled before completion");
                } catch (InterruptedException cancelled) {
                    planningInterrupted.countDown();
                    Thread.currentThread().interrupt();
                    throw new java.util.concurrent.CancellationException("synthetic chart planning cancelled");
                }
            });

            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "cancel-chart-planning", "请生成图表", true)))
                    .andExpect(request().asyncStarted()).andReturn();
            assertThat(planningStarted.await(3, TimeUnit.SECONDS)).isTrue();
            mvc.perform(post("/api/v1/ai/assistant/requests/cancel-chart-planning/cancel")
                            .requestAttr(AiCredentialReference.class.getName(), credential))
                    .andExpect(status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.cancelled").value(true));
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("event:message_start", "event:chart_pending", "event:message_end", "cancelled")
                    .doesNotContain("event:error", "event:content_delta", "event:chart_ready");
            assertChatSseFrames(body, conversationId, message.id(), "cancel-chart-planning");
            assertThat(planningInterrupted.await(2, TimeUnit.SECONDS)).isTrue();
            verify(conversations).finishMessage(credential, conversationId, message.id(), AiMessageStatus.CANCELLED);
        });
    }

    @Test
    void chartPlannerSelectsClassComparisonUsingOnlyVisibleClassCount() {
        mode = "chart-class";
        runner().run(providerContext -> {
            var actor = new CurrentUser(12, "synthetic", "Synthetic User", "TEACHER", 4, null);
            var credential = AiCredentialReference.fromAuthenticatedClaims(actor,
                    Jwts.claims().subject("12").id("synthetic-chart-jti").issuedAt(new Date())
                            .expiration(Date.from(Instant.now().plusSeconds(3600)))
                            .add("role", "TEACHER").add("version", 4).build());
            var snapshots = mock(AiSummarySnapshotService.class);
            var credentials = mock(AiCredentialBoundedExecutor.class);
            var snapshot = new AiSummarySnapshot(UUID.randomUUID(), null, null, null,
                    "授权班级与课程交集", Instant.now(), Instant.now().plusSeconds(120), "digest",
                    Map.of("recordCount", 6L, "studentCount", 3L,
                            "classes", List.of(
                                    Map.of("classId", "78001", "className", "PRIVATE_CLASS_ALPHA", "recordCount", 3L,
                                            "studentCount", 2L, "averageScore", 80.0, "passRate", 66.7),
                                    Map.of("classId", "78002", "className", "PRIVATE_CLASS_BETA", "recordCount", 3L,
                                            "studentCount", 1L, "averageScore", 90.0, "passRate", 100.0))));
            when(snapshots.create(actor, credential, null, null, null)).thenReturn(snapshot);
            when(snapshots.revalidate(actor, credential, snapshot.snapshotId())).thenReturn(snapshot);
            var charts = new AiChartService(snapshots, credentials, mock(AiRateLimitService.class));
            var planner = new AiChartPlanningService(snapshots, charts, credentials, JsonMapper.builder().build());

            var outcome = planner.prepare(providerContext.getBean(ChatModel.class), actor, credential,
                    "比较我教的两个班的均分");

            assertThat(outcome.spec()).isNotNull();
            assertThat(outcome.intent().chartType()).isEqualTo(AiChartIntent.ChartType.BAR);
            assertThat(outcome.intent().metric()).isEqualTo(AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE);
            assertThat(outcome.intent().groupBy()).isEqualTo(AiChartIntent.ChartGroup.CLASS);
            var userPrompt = requestBody.get("messages").get(1).get("content").asText();
            assertThat(userPrompt).contains("classCount", "2")
                    .doesNotContain("PRIVATE_CLASS_ALPHA", "PRIVATE_CLASS_BETA", "78001", "78002");
            assertThat(outcome.spec().categories()).containsExactly("PRIVATE_CLASS_ALPHA", "PRIVATE_CLASS_BETA");

            var student = new CurrentUser(13, "synthetic-student", "Synthetic Student", "STUDENT", 2, 41L);
            var studentCredential = AiCredentialReference.fromAuthenticatedClaims(student,
                    Jwts.claims().subject("13").id("synthetic-student-chart-jti").issuedAt(new Date())
                            .expiration(Date.from(Instant.now().plusSeconds(3600)))
                            .add("role", "STUDENT").add("version", 2).add("studentId", 41).build());
            when(snapshots.create(student, studentCredential, null, null, null)).thenReturn(snapshot);
            when(snapshots.revalidate(student, studentCredential, snapshot.snapshotId())).thenReturn(snapshot);
            var denied = planner.prepare(providerContext.getBean(ChatModel.class), student, studentCredential,
                    "比较我班同学所在班级的均分");
            assertThat(denied.spec()).isNull();
            assertThat(denied.unavailableMessage()).contains("不支持");
            var studentPrompt = requestBody.get("messages").get(1).get("content").asText();
            assertThat(studentPrompt).contains("classCount", "2")
                    .doesNotContain("PRIVATE_CLASS_ALPHA", "PRIVATE_CLASS_BETA", "78001", "78002");
        });
    }

    @Test
    void chartPlannerFailsClosedWhenModelSelectsClassButOnlyOneIsVisible() {
        mode = "chart-class";
        runner().run(providerContext -> {
            var actor = new CurrentUser(12, "synthetic", "Synthetic User", "TEACHER", 4, null);
            var credential = AiCredentialReference.fromAuthenticatedClaims(actor,
                    Jwts.claims().subject("12").id("synthetic-single-class-jti").issuedAt(new Date())
                            .expiration(Date.from(Instant.now().plusSeconds(3600)))
                            .add("role", "TEACHER").add("version", 4).build());
            var snapshots = mock(AiSummarySnapshotService.class);
            var credentials = mock(AiCredentialBoundedExecutor.class);
            var snapshot = new AiSummarySnapshot(UUID.randomUUID(), null, null, null,
                    "授权班级与课程交集", Instant.now(), Instant.now().plusSeconds(120), "digest",
                    Map.of("recordCount", 2L, "studentCount", 1L,
                            "classes", List.of(Map.of("classId", "78001", "className", "PRIVATE_SINGLE_CLASS",
                                    "recordCount", 2L, "studentCount", 1L,
                                    "averageScore", 80.0, "passRate", 100.0))));
            when(snapshots.create(actor, credential, null, null, null)).thenReturn(snapshot);
            when(snapshots.revalidate(actor, credential, snapshot.snapshotId())).thenReturn(snapshot);
            var charts = new AiChartService(snapshots, credentials, mock(AiRateLimitService.class));
            var planner = new AiChartPlanningService(snapshots, charts, credentials, JsonMapper.builder().build());

            var outcome = planner.prepare(providerContext.getBean(ChatModel.class), actor, credential,
                    "比较我教的两个班的均分");

            assertThat(outcome.spec()).isNull();
            assertThat(outcome.unavailableMessage()).contains("数据不足");
            var userPrompt = requestBody.get("messages").get(1).get("content").asText();
            assertThat(userPrompt).contains("classCount", "1").doesNotContain("PRIVATE_SINGLE_CLASS", "78001");
        });
    }

    @Test
    void chartIntentProviderFailureUsesOnlyAValidatedSafeFallbackWhenAvailable() {
        mode = "unavailable";
        runner().run(providerContext -> {
            var actor = new CurrentUser(12, "synthetic", "Synthetic User", "TEACHER", 4, null);
            var credential = AiCredentialReference.fromAuthenticatedClaims(actor,
                    Jwts.claims().subject("12").id("synthetic-chart-planning-failure-jti").issuedAt(new Date())
                            .expiration(Date.from(Instant.now().plusSeconds(3600)))
                            .add("role", "TEACHER").add("version", 4).build());
            var snapshots = mock(AiSummarySnapshotService.class);
            var credentials = mock(AiCredentialBoundedExecutor.class);
            var snapshot = new AiSummarySnapshot(UUID.randomUUID(), null, null, null,
                    "授权班级与课程交集", Instant.now(), Instant.now().plusSeconds(120), "safe-digest",
                    Map.of("recordCount", 4L, "studentCount", 2L,
                            "terms", List.of(Map.of("termName", "2025-1"), Map.of("termName", "2025-2")),
                            "classes", List.of(Map.of("classId", "99001", "className", "PRIVATE_CHART_FAILURE_CLASS",
                                    "recordCount", 4L, "studentCount", 2L, "averageScore", 80.0, "passRate", 75.0))));
            when(snapshots.create(actor, credential, null, null, null)).thenReturn(snapshot);
            when(snapshots.revalidate(actor, credential, snapshot.snapshotId())).thenReturn(snapshot);
            var charts = mock(AiChartService.class);
            var chartSpec = new AiChartSpec(1, UUID.randomUUID(), UUID.randomUUID(), AiChartIntent.ChartType.BAR,
                    AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE, "按学期平均分", "分", "授权范围",
                    List.of("2025-1", "2025-2"), List.of(), Instant.now(), List.of());
            when(charts.createForAssistant(eq(actor), eq(credential), any())).thenReturn(chartSpec);
            var planner = new AiChartPlanningService(snapshots, charts, credentials, JsonMapper.builder().build());

            var outcome = planner.prepare(providerContext.getBean(ChatModel.class), actor, credential,
                    "请生成当前授权范围的图表");

            assertThat(outcome.spec()).isSameAs(chartSpec);
            assertThat(outcome.intent().groupBy()).isEqualTo(AiChartIntent.ChartGroup.TERM);
            assertThat(requests.get()).isEqualTo(1);
            assertThat(requestBody.get("messages").toString()).contains("recordCount", "classCount")
                    .doesNotContain("PRIVATE_CHART_FAILURE_CLASS", "99001", "safe-digest");
            var intentCaptor = org.mockito.ArgumentCaptor.forClass(AiChartIntent.class);
            verify(charts).createForAssistant(eq(actor), eq(credential), intentCaptor.capture());
            assertThat(intentCaptor.getValue().groupBy()).isEqualTo(AiChartIntent.ChartGroup.TERM);
            verify(credentials, times(2)).verifyCurrent(credential);
        });
    }

    @Test
    void chartIntentProviderTimeoutUsesValidatedSafeFallbackWhenAvailable() {
        mode = "stall-chart-selection";
        runner().run(providerContext -> {
            var actor = new CurrentUser(12, "synthetic", "Synthetic User", "TEACHER", 4, null);
            var credential = AiCredentialReference.fromAuthenticatedClaims(actor,
                    Jwts.claims().subject("12").id("synthetic-chart-timeout-jti").issuedAt(new Date())
                            .expiration(Date.from(Instant.now().plusSeconds(3600)))
                            .add("role", "TEACHER").add("version", 4).build());
            var snapshots = mock(AiSummarySnapshotService.class);
            var credentials = mock(AiCredentialBoundedExecutor.class);
            var snapshot = new AiSummarySnapshot(UUID.randomUUID(), null, null, null,
                    "授权班级与课程交集", Instant.now(), Instant.now().plusSeconds(120), "timeout-digest",
                    Map.of("recordCount", 4L, "studentCount", 2L,
                            "terms", List.of(Map.of("termName", "2025-1"), Map.of("termName", "2025-2")),
                            "classes", List.of(Map.of("classId", "99002", "className", "PRIVATE_TIMEOUT_CLASS",
                                    "recordCount", 4L, "studentCount", 2L, "averageScore", 81.0, "passRate", 75.0))));
            when(snapshots.create(actor, credential, null, null, null)).thenReturn(snapshot);
            when(snapshots.revalidate(actor, credential, snapshot.snapshotId())).thenReturn(snapshot);
            var charts = mock(AiChartService.class);
            var chartSpec = new AiChartSpec(1, UUID.randomUUID(), UUID.randomUUID(), AiChartIntent.ChartType.BAR,
                    AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE, "按学期平均分", "分", "授权范围",
                    List.of("2025-1", "2025-2"), List.of(), Instant.now(), List.of());
            when(charts.createForAssistant(eq(actor), eq(credential), any())).thenReturn(chartSpec);
            var planner = new AiChartPlanningService(snapshots, charts, credentials, JsonMapper.builder().build());

            long started = System.nanoTime();
            var outcome = planner.prepare(providerContext.getBean(ChatModel.class), actor, credential,
                    "请生成当前授权范围的图表");
            long elapsedMillis = Duration.ofNanos(System.nanoTime() - started).toMillis();

            assertThat(outcome.spec()).isSameAs(chartSpec);
            assertThat(outcome.intent().groupBy()).isEqualTo(AiChartIntent.ChartGroup.TERM);
            assertThat(elapsedMillis).isLessThan(10_000);
            assertThat(requests.get()).isEqualTo(1);
            assertThat(requestBody.get("messages").toString())
                    .doesNotContain("PRIVATE_TIMEOUT_CLASS", "99002", "timeout-digest");
            var intentCaptor = org.mockito.ArgumentCaptor.forClass(AiChartIntent.class);
            verify(charts).createForAssistant(eq(actor), eq(credential), intentCaptor.capture());
            assertThat(intentCaptor.getValue().groupBy()).isEqualTo(AiChartIntent.ChartGroup.TERM);
            verify(credentials, times(2)).verifyCurrent(credential);
        });
    }

    @Test
    void chartPlannerUsesConversationStudentScopeAndFallsBackToTermLineForSingleStudent() {
        mode = "unavailable";
        runner().run(providerContext -> {
            var actor = new CurrentUser(12, "synthetic", "Synthetic User", "TEACHER", 4, null);
            var credential = AiCredentialReference.fromAuthenticatedClaims(actor,
                    Jwts.claims().subject("12").id("synthetic-chart-student-jti").issuedAt(new Date())
                            .expiration(Date.from(Instant.now().plusSeconds(3600)))
                            .add("role", "TEACHER").add("version", 4).build());
            var snapshots = mock(AiSummarySnapshotService.class);
            var credentials = mock(AiCredentialBoundedExecutor.class);
            var gradeOverview = mock(AiGradeOverviewTool.class);
            var snapshot = new AiSummarySnapshot(UUID.randomUUID(), null, null, null,
                    "授权班级与课程交集 · 指定学生", Instant.now(), Instant.now().plusSeconds(120),
                    "student-chart-digest",
                    Map.of("recordCount", 2L, "studentCount", 1L,
                            "terms", List.of(Map.of("termName", "2025-1"), Map.of("termName", "2025-2"))));
            when(snapshots.create(actor, credential, null, null, null, 41L)).thenReturn(snapshot);
            when(snapshots.revalidate(actor, credential, snapshot.snapshotId())).thenReturn(snapshot);
            var charts = mock(AiChartService.class);
            var chartSpec = new AiChartSpec(1, UUID.randomUUID(), UUID.randomUUID(), AiChartIntent.ChartType.LINE,
                    AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE, "平均分按学期", "分", "授权班级与课程交集 · 指定学生",
                    List.of("2025-1", "2025-2"), List.of(), Instant.now(), List.of());
            when(charts.createForAssistant(eq(actor), eq(credential), any())).thenReturn(chartSpec);
            when(gradeOverview.visibleStudentIdForIntent(eq(actor), eq(credential), eq("绘制折线图给我")))
                    .thenReturn(null);
            when(gradeOverview.visibleStudentIdForIntent(eq(actor), eq(credential), eq("测试学生的成绩给我折线图")))
                    .thenReturn(41L);
            var planner = new AiChartPlanningService(snapshots, charts, credentials,
                    JsonMapper.builder().build(), gradeOverview);

            var outcome = planner.prepare(providerContext.getBean(ChatModel.class), actor, credential,
                    "绘制折线图给我", List.of("测试学生的成绩给我折线图"), false);

            assertThat(outcome.spec()).isSameAs(chartSpec);
            assertThat(outcome.studentId()).isEqualTo(41L);
            assertThat(outcome.intent().chartType()).isEqualTo(AiChartIntent.ChartType.LINE);
            assertThat(outcome.intent().groupBy()).isEqualTo(AiChartIntent.ChartGroup.TERM);
            verify(snapshots).create(actor, credential, null, null, null, 41L);
            String prompt = requestBody.get("messages").get(1).get("content").asText();
            assertThat(prompt).contains("studentScoped", "true");
        });
    }

    @Test
    void insufficientChartDataIsExplainedInTheAssistantAnswerWithoutAChartEvent() throws Exception {
        mode = "text";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            when(chartPlanning.prepare(any(), any(), any(), anyString(), anyList(), anyBoolean()))
                    .thenReturn(AiChartPlanningService.Outcome.unavailable("当前授权范围内的数据不足，无法生成图表。"));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "chart-insufficient", "生成图表" , true)))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("当前授权范围内的数据不足", "event:message_end").doesNotContain("event:chart_ready");
            verify(conversations).completeMessage(any(), eq(credential), eq(conversationId), eq(message.id()),
                    anyString(), isNull());
        });
    }

    @Test
    void insufficientScopedClassChartReturnsSafeReasonWithoutRetryingUnscopedModelQuery() throws Exception {
        mode = "text";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            when(chartPlanning.prepare(any(), any(), any(), anyString(), anyList(), anyBoolean()))
                    .thenReturn(AiChartPlanningService.Outcome.unavailable("当前授权范围内的数据不足，无法生成所需图表。"));
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "class-chart-insufficient", "比较当前授权范围内各班级的平均分", true)))
                    .andExpect(request().asyncStarted()).andReturn();
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).contains("当前授权范围内的数据不足", "event:message_end")
                    .doesNotContain("AI_TOOL_UNAVAILABLE", "event:error", "event:chart_ready");
            verify(scopedQueries, never()).overview(any(), any(), any(), any());
        });
    }

    @Test
    void cancelRouteStopsProviderWorkAndMarksTheRequestCancelled() throws Exception {
        mode = "stall";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "cancel-request", "GPA 如何计算？")))
                    .andExpect(request().asyncStarted()).andReturn();
            mvc.perform(post("/api/v1/ai/assistant/requests/cancel-request/cancel").requestAttr(
                            AiCredentialReference.class.getName(), credential))
                    .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.cancelled").value(true));
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString();
            assertThat(body).contains("event:message_end", "cancelled").doesNotContain("event:content_delta");
            assertChatSseFrames(body, conversationId, message.id(), "cancel-request");
            verify(conversations).finishMessage(credential, conversationId, message.id(), AiMessageStatus.CANCELLED);
        });
    }

    @Test
    void revocationDuringProviderWaitStopsTheReplyBeforeAnyContentDelta() throws Exception {
        mode = "stall-long";
        runChatRoute((mvc, credential, conversationId, message, conversations, scopedQueries, teaching) -> {
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "revoked-request", "GPA 如何计算？")))
                    .andExpect(request().asyncStarted()).andReturn();
            assertThat(requestStarted.await(2, TimeUnit.SECONDS)).isTrue();
            chatCredentialValid.set(false);
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString();
            assertThat(body).contains("event:message_start", "event:message_end", "failed")
                    .doesNotContain("event:error", "event:content_delta", "INVALID_CREDENTIALS");
            assertChatSseFrames(body, conversationId, message.id(), "revoked-request");
            verify(conversations).finishMessage(credential, conversationId, message.id(), AiMessageStatus.FAILED);
        });
    }

    @Test
    void credentialExpiryDuringProviderWaitStopsTheReplyBeforeAnyContentDelta() throws Exception {
        mode = "stall-long";
        runner().withPropertyValues("security.jwt.expiration-seconds=1", "ai.assistant.timeout=10s")
                .run(providerContext -> {
            var user = new CurrentUser(12, "synthetic", "Synthetic User", "TEACHER", 4, null);
            var identity = mock(IdentityService.class);
            when(identity.currentCredential(12, 4, "TEACHER", "short-lived-jti")).thenReturn(user);
            var workers = new ThreadPoolTaskExecutor(); workers.setCorePoolSize(1); workers.setMaxPoolSize(1); workers.setQueueCapacity(2); workers.initialize();
            var scheduler = new ThreadPoolTaskScheduler(); scheduler.setPoolSize(1); scheduler.initialize();
            var bounded = new AiCredentialBoundedExecutor(identity, workers, scheduler);
            var conversations = mock(AiConversationService.class);
            UUID conversationId = UUID.randomUUID();
            var message = new AiConversationRepository.Message(UUID.randomUUID(), conversationId, "request", "USER", "QUEUED", 1, "GPA 如何计算？");
            when(conversations.beginMessage(any(), any(), any(), anyString(), anyString())).thenReturn(message);
            when(conversations.claimMessage(any(), any(), any(), any())).thenReturn(true);
            var chartPlanning = mock(AiChartPlanningService.class);
            var chat = new AiChatService(providerContext.getBeanProvider(ChatModel.class), conversations, bounded,
                    mock(AiRateLimitService.class), new AiActiveStreamRegistry(), new AiMessageSafetyGuard(),
                    new AiGradeOverviewTool(mock(ScopedQueryService.class), bounded, new AiMessageSafetyGuard()),
                    chartPlanning, null);
            var mvc = MockMvcBuilders.standaloneSetup(new AiChatController(chat))
                    .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
            var credential = AiCredentialReference.fromAuthenticatedClaims(user,
                    Jwts.claims().subject("12").id("short-lived-jti").issuedAt(new Date())
                            .expiration(Date.from(Instant.now().plusSeconds(3)))
                            .add("role", "TEACHER").add("version", 4).build());
            try {
            var pending = mvc.perform(post("/api/v1/ai/assistant/stream").requestAttr(
                            AiCredentialReference.class.getName(), credential)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(chatJson(conversationId, "expired-request", "GPA 如何计算？")))
                    .andExpect(request().asyncStarted()).andReturn();
            assertThat(requestStarted.await(2, TimeUnit.SECONDS)).isTrue();
            Thread.sleep(Math.max(1, java.time.Duration.between(Instant.now(), credential.expiresAt()).toMillis() + 2100));
            pending.getAsyncResult(5000);
            var completed = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn();
            String body = completed.getResponse().getContentAsString();
            assertThat(body).contains("event:message_start", "event:message_end", "failed")
                    .doesNotContain("event:error", "event:content_delta", "INVALID_CREDENTIALS");
            assertChatSseFrames(body, conversationId, message.id(), "expired-request");
            verify(conversations).finishMessage(credential, conversationId, message.id(), AiMessageStatus.FAILED);
            } catch (Exception failure) { throw new AssertionError(failure); }
            finally { SecurityContextHolder.clearContext(); workers.shutdown(); scheduler.shutdown(); }
        });
    }

    private void runChatRoute(ChatRouteAssertion assertion) throws Exception {
        runChatRoute(new CurrentUser(12, "synthetic", "Synthetic User", "TEACHER", 4, null), assertion);
    }

    private void runChatRoute(CurrentUser user, ChatRouteAssertion assertion) throws Exception {
        runner().withPropertyValues("ai.assistant.timeout=10s").run(providerContext -> {
            String jti = "synthetic-jti-" + user.id();
            var credential = AiCredentialReference.fromAuthenticatedClaims(user,
                    Jwts.claims().subject(Long.toString(user.id())).id(jti).issuedAt(new Date())
                            .expiration(Date.from(Instant.now().plusSeconds(3600)))
                            .add("role", user.role()).add("version", user.authVersion()).build());
            var identity = mock(IdentityService.class);
            chatCredentialValid = new java.util.concurrent.atomic.AtomicBoolean(true);
            when(identity.currentCredential(user.id(), user.authVersion(), user.role(), jti))
                    .thenAnswer(ignored -> chatCredentialValid.get() ? user : null);
            var aiWorkers = new ThreadPoolTaskExecutor();
            aiWorkers.setCorePoolSize(1); aiWorkers.setMaxPoolSize(1); aiWorkers.setQueueCapacity(2); aiWorkers.initialize();
            var credentialScheduler = new ThreadPoolTaskScheduler();
            credentialScheduler.setPoolSize(1); credentialScheduler.initialize();
            var bounded = new AiCredentialBoundedExecutor(identity, aiWorkers, credentialScheduler);
            var conversations = mock(AiConversationService.class);
            UUID conversationId = UUID.randomUUID();
            var message = new AiConversationRepository.Message(UUID.randomUUID(), conversationId, "request",
                    "USER", "QUEUED", 1, "GPA 如何计算？");
            when(conversations.beginMessage(any(), any(), any(), anyString(), anyString())).thenReturn(message);
            when(conversations.claimMessage(any(), any(), any(), any())).thenReturn(true);
            doNothing().when(conversations).verifyConversation(any(), any(), any());
            doNothing().when(conversations).finishMessage(any(), any(), any(), any());
            when(conversations.messages(any(), any(), any())).thenReturn(List.of());
            var scopedQueries = mock(ScopedQueryService.class);
            when(scopedQueries.overview(any(), any(), any(), any())).thenReturn(Map.of(
                    "recordCount", 4, "studentCount", 2, "arithmeticAverage", 80.0,
                    "weightedAverage", 81.5, "gpa", 3.2, "passRate", 75.0,
                    "scoreDistribution", List.of(), "courses", List.of(), "terms", List.of(),
                    "unsafeText", "班级平均分为 86.5"));
            var teaching = mock(TeachingAdminService.class);
            routeWriteDrafts = mock(AiWriteDraftService.class);
            var adminWrites = new AiAdministrativeWriteTool(routeWriteDrafts, bounded,
                    scopedQueries, teaching);
            var safety = new AiMessageSafetyGuard();
            var gradeWrites = new AiGradeWriteTool(routeWriteDrafts, bounded, scopedQueries, safety);
            var chat = new AiChatService(providerContext.getBeanProvider(org.springframework.ai.chat.model.ChatModel.class), conversations, bounded,
                    mock(AiRateLimitService.class), new AiActiveStreamRegistry(), safety,
                    new edu.stusystem.service.common.ai.AiGradeOverviewTool(scopedQueries, bounded, safety),
                    gradeWrites, routeWriteDrafts,
                    chartPlanning = mock(AiChartPlanningService.class), null, adminWrites);
            var controller = new AiChatController(chat);
            var mvc = MockMvcBuilders.standaloneSetup(controller)
                    .setControllerAdvice(new edu.stusystem.common.ApiErrors())
                    .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
            try { assertion.run(mvc, credential, conversationId, message, conversations, scopedQueries, teaching); }
            catch (Exception failure) { throw new AssertionError(failure); }
            finally {
                SecurityContextHolder.clearContext();
                aiWorkers.shutdown(); credentialScheduler.shutdown();
            }
        });
    }

    private static String chatJson(UUID conversationId, String requestId, String message) {
        return chatJson(conversationId, requestId, message, false);
    }

    private static void assertChatSseFrames(String body, UUID conversationId, UUID messageId, String requestId) {
        var frames = java.util.Arrays.stream(body.split("\\r?\\n\\r?\\n"))
                .filter(frame -> frame.startsWith("event:"))
                .map(frame -> {
                    String event = frame.lines().filter(line -> line.startsWith("event:"))
                            .findFirst().orElseThrow().substring(6).trim();
                    String data = frame.lines().filter(line -> line.startsWith("data:"))
                            .findFirst().orElseThrow().substring(5).trim();
                    return Map.entry(event, JsonMapper.builder().build().readTree(data));
                }).toList();
        assertThat(frames).isNotEmpty();
        for (int i = 0; i < frames.size(); i++) {
            JsonNode data = frames.get(i).getValue();
            assertThat(data.path("conversationId").asText()).isEqualTo(conversationId.toString());
            assertThat(data.path("messageId").asText()).isEqualTo(messageId.toString());
            assertThat(data.path("clientRequestId").asText()).isEqualTo(requestId);
            assertThat(data.path("sequence").asInt()).isEqualTo(i);
        }
        var terminalIndexes = new java.util.ArrayList<Integer>();
        for (int i = 0; i < frames.size(); i++) {
            if ("message_end".equals(frames.get(i).getKey()) || "error".equals(frames.get(i).getKey())) {
                terminalIndexes.add(i);
            }
        }
        assertThat(terminalIndexes).hasSize(1).containsExactly(frames.size() - 1);
    }

    private static String chatJson(UUID conversationId, String requestId, String message, boolean generateChart) {
        return "{\"conversationId\":\"" + conversationId + "\",\"clientRequestId\":\"" + requestId
                + "\",\"message\":\"" + message + "\",\"consentToExternalProcessing\":true,\"generateChart\":" + generateChart + "}";
    }

    @FunctionalInterface
    private interface ChatRouteAssertion {
        void run(org.springframework.test.web.servlet.MockMvc mvc, AiCredentialReference credential,
                 UUID conversationId, AiConversationRepository.Message message, AiConversationService conversations,
                 ScopedQueryService scopedQueries, TeachingAdminService teaching) throws Exception;
    }

    private void respond(HttpExchange exchange) throws IOException {
        requests.incrementAndGet();
        int currentRequest = ++toolRequestCount;
        requestStarted.countDown();
        expectedAuthorization = "Bearer synthetic-test-key".equals(exchange.getRequestHeaders().getFirst("Authorization"));
        requestBody = JsonMapper.builder().build().readTree(exchange.getRequestBody().readAllBytes());
        if (currentRequest == 1) firstRequestBody = requestBody;
        if (("scoped-query".equals(mode) || "admin-options".equals(mode) || "student-grades".equals(mode)) && currentRequest == 2) toolFollowupBody = requestBody;
        try (exchange) {
            if ("title-fail".equals(mode) && currentRequest > 1) {
                sendJson(exchange, 503, "{\"error\":{\"message\":\"synthetic title failure\",\"type\":\"server_error\"}}");
                return;
            }
            if ("summary-answer".equals(mode)) {
                String content = summaryAnswer.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
                sendJson(exchange, 200, "{\"id\":\"stub\",\"object\":\"chat.completion\",\"created\":1,\"model\":\"deepseek-chat\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"" + content + "\"},\"finish_reason\":\"stop\"}]}");
                return;
            }
            if ("stall-long".equals(mode)) {
                try { Thread.sleep(8000); } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); return; }
                sendJson(exchange, 200, "{\"id\":\"stub\",\"object\":\"chat.completion\",\"created\":1,\"model\":\"deepseek-chat\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"stub-ok\"},\"finish_reason\":\"stop\"}]}");
                return;
            }
            if ("stall-chart-selection".equals(mode)) {
                try { Thread.sleep(9_000); } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); return; }
                sendJson(exchange, 200, "{\"id\":\"stub\",\"object\":\"chat.completion\",\"created\":1,\"model\":\"deepseek-chat\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"{}\"},\"finish_reason\":\"stop\"}]}");
                return;
            }
            if ("stall".equals(mode)) {
                try { Thread.sleep(2000); } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
                return;
            }
            if ("unavailable".equals(mode)) {
                sendJson(exchange, 503, "{\"error\":{\"message\":\"synthetic failure\",\"type\":\"server_error\"}}");
                return;
            }
            if ("stream".equals(mode) || "continuous".equals(mode)) {
                exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
                exchange.sendResponseHeaders(200, 0);
                String chunk = "data: {\"id\":\"stub\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"deepseek-chat\",\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":\"stub-ok\"},\"finish_reason\":null}]}\n\n";
                int chunks = "continuous".equals(mode) ? 200 : 1;
                for (int i = 0; i < chunks; i++) {
                    exchange.getResponseBody().write(chunk.getBytes(StandardCharsets.UTF_8));
                    exchange.getResponseBody().flush();
                    if (chunks > 1) {
                        try { Thread.sleep(20); } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); return; }
                    }
                }
                exchange.getResponseBody().write("data: [DONE]\n\n".getBytes(StandardCharsets.UTF_8));
                return;
            }
            String message = "student-grades".equals(mode)
                    ? (currentRequest == 1
                    ? "{\"role\":\"assistant\",\"content\":null,\"tool_calls\":[{\"id\":\"call-student-grades\",\"type\":\"function\",\"function\":{\"name\":\"query_visible_student_grades\",\"arguments\":\"{\\\"studentName\\\":\\\"测试学生\\\"}\"}}]}"
                    : "{\"role\":\"assistant\",\"content\":\"测试学生的成绩如下：数据结构 90 分。\"}")
                    : "chart-class".equals(mode)
                    ? "{\"role\":\"assistant\",\"content\":\"{\\\"generate\\\":true,\\\"chartType\\\":\\\"BAR\\\",\\\"metric\\\":\\\"ARITHMETIC_AVERAGE\\\",\\\"groupBy\\\":\\\"CLASS\\\",\\\"reason\\\":null}\"}"
                    : ("admin-write-student".equals(mode) && currentRequest == 1)
                    ? "{\"role\":\"assistant\",\"content\":null,\"tool_calls\":[{\"id\":\"call-student-create\",\"type\":\"function\",\"function\":{\"name\":\"prepare_student_create\",\"arguments\":\"{\\\"fullName\\\":\\\"Synthetic Student\\\",\\\"gender\\\":\\\"男\\\",\\\"departmentName\\\":\\\"Synthetic Department\\\",\\\"className\\\":\\\"Synthetic Class\\\",\\\"major\\\":\\\"计算机\\\"}\"}}]}"
                    : ("admin-options".equals(mode) && currentRequest == 1)
                    ? "{\"role\":\"assistant\",\"content\":null,\"tool_calls\":[{\"id\":\"call-admin-options\",\"type\":\"function\",\"function\":{\"name\":\"list_visible_admin_options\",\"arguments\":\"{\\\"resource\\\":\\\"departments\\\",\\\"keyword\\\":\\\"Synthetic\\\",\\\"role\\\":null}\"}}]}"
                    : "ascii-answer".equals(mode)
                    ? "{\"role\":\"assistant\",\"content\":\"当前为文字说明。\\n\\n```\\n90-100 ██████ 2\\n```\\n\\n结论：成绩稳定。\"}"
                    : "tool".equals(mode) || ("tool-execute".equals(mode) && currentRequest == 1)
                    || ("scoped-query".equals(mode) && currentRequest == 1)
                    ? "{\"role\":\"assistant\",\"content\":null,\"tool_calls\":[{\"id\":\"call-stub\",\"type\":\"function\",\"function\":{\"name\":\"" + ("scoped-query".equals(mode) ? "query_visible_grade_summary" : "synthetic_fact") + "\",\"arguments\":\"{}\"}}]}"
                    : "{\"role\":\"assistant\",\"content\":\"" + ("sensitive".equals(mode) ? "电话 13800138000"
                            : "chart-asks-scope".equals(mode) ? "请提供确切学期班级课程名称"
                            : "english".equals(mode) ? "I can't seed grades for a class. Grade changes are only possible one record at a time."
                            : "stub-ok") + "\"}";
            if ("scoped-query".equals(mode) && currentRequest == 2) {
                assertThat(requestBody.get("messages").get(requestBody.get("messages").size() - 1).get("role").asText()).isEqualTo("tool");
                assertThat(requestBody.get("messages").get(requestBody.get("messages").size() - 1).get("content").asText())
                        .contains("weightedAverage", "recordCount").doesNotContain("studentId", "full_name", "unsafeText", "86.5");
            }
            sendJson(exchange, 200, "{\"id\":\"stub\",\"object\":\"chat.completion\",\"created\":1,\"model\":\"deepseek-chat\",\"choices\":[{\"index\":0,\"message\":"
                    + message + ",\"finish_reason\":\"" + ("tool".equals(mode) || ("tool-execute".equals(mode) && currentRequest == 1) || ("scoped-query".equals(mode) && currentRequest == 1) || ("student-grades".equals(mode) && currentRequest == 1) || ("admin-options".equals(mode) && currentRequest == 1) || ("admin-write-student".equals(mode) && currentRequest == 1) ? "tool_calls" : "stop") + "\"}]}");
        } catch (IOException closed) {
            disconnected.countDown();
        }
    }

    private void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    /** Test-only transport harness, deliberately not an application AI route. */
    @RestController
    static class SyntheticMvcController {
        private final ChatClient client;
        SyntheticMvcController(ChatClient client) { this.client = client; }

        @PostMapping(value = "/synthetic-ai-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        SseEmitter stream() {
            var emitter = new SseEmitter(5000L);
            var subscription = client.prompt().user("synthetic MVC transport")
                    .stream().content().collectList().subscribe(parts -> {
                        try {
                            emitter.send(SseEmitter.event().name("content_delta").data(String.join("", parts)));
                            emitter.complete();
                        } catch (IOException failure) {
                            emitter.completeWithError(failure);
                        }
                    }, emitter::completeWithError);
            emitter.onCompletion(subscription::dispose);
            emitter.onTimeout(subscription::dispose);
            emitter.onError(error -> subscription.dispose());
            return emitter;
        }
    }
}
