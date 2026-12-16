package edu.stusystem.config;

import com.sun.net.httpserver.HttpServer;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
import edu.stusystem.service.admin.TeachingAdminService;
import edu.stusystem.service.common.identity.IdentityService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Full application route acceptance. Opt in only with a fresh local stu_ai_test_* schema and disposable Redis. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "AI_CHAT_DB_INFLIGHT_ACCEPTANCE", matches = "true")
@EnabledIfEnvironmentVariable(named = "AI_MYSQL_TEST_URL", matches = "jdbc:mysql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/stu_ai_test_[A-Za-z0-9_]+(?:\\?.*)?")
class AiChatCredentialMutationMySqlTest {
    private static final String URL = System.getenv("AI_MYSQL_TEST_URL");
    private static final String OLD_PASSWORD = "SyntheticTeacher!234";
    private static final String NEW_PASSWORD = "NewTeach!234";
    private static final ExecutorService PROVIDER_WORKERS = Executors.newVirtualThreadPerTaskExecutor();
    private static final HttpServer PROVIDER = startProvider();
    private static volatile CountDownLatch providerRequest;
    private static volatile CountDownLatch releaseProvider;
    private static volatile boolean teacherCourseScopeToolRound;
    private static volatile boolean teacherClassScopeToolRound;
    private static volatile boolean counselorClassScopeToolRound;
    private static volatile boolean studentClassTransferToolRound;
    private static final AtomicInteger providerRound = new AtomicInteger();

    @DynamicPropertySource
    static void isolatedProperties(DynamicPropertyRegistry properties) {
        String mysqlGuard = "jdbc:mysql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/stu_ai_test_[A-Za-z0-9_]+(?:\\?.*)?";
        if (URL == null || !URL.matches(mysqlGuard)) {
            throw new IllegalStateException("Dedicated local stu_ai_test_* schema required");
        }
        String redisPort = System.getenv("AI_REDIS_TEST_PORT");
        if (redisPort == null || Integer.parseInt(redisPort) < 1024 || "6379".equals(redisPort)) {
            throw new IllegalStateException("Dedicated non-default Redis port required");
        }
        properties.add("spring.datasource.url", () -> URL);
        properties.add("spring.datasource.username", () -> System.getenv("AI_MYSQL_TEST_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("AI_MYSQL_TEST_PASSWORD"));
        properties.add("spring.data.redis.host", () -> "127.0.0.1");
        properties.add("spring.data.redis.port", () -> redisPort);
        properties.add("security.jwt.secret", () -> "synthetic-ai-chat-inflight-mysql-secret-2026");
        properties.add("security.jwt.expiration-seconds", () -> "3600");
        properties.add("ai.assistant.enabled", () -> "true");
        properties.add("ai.assistant.api-key", () -> "synthetic-local-provider-key");
        properties.add("ai.assistant.base-url", () -> "http://127.0.0.1:" + PROVIDER.getAddress().getPort());
        properties.add("ai.assistant.model", () -> "synthetic-chat-model");
        properties.add("ai.assistant.timeout", () -> "30s");
        properties.add("ai.assistant.max-output-tokens", () -> "128");
    }

    private static HttpServer startProvider() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(PROVIDER_WORKERS);
            server.createContext("/chat/completions", exchange -> {
                exchange.getRequestBody().readAllBytes();
                int round = providerRound.incrementAndGet();
                CountDownLatch received = providerRequest;
                CountDownLatch release = releaseProvider;
                boolean scopeToolRound = teacherCourseScopeToolRound || teacherClassScopeToolRound
                        || counselorClassScopeToolRound || studentClassTransferToolRound;
                boolean firstToolRound = scopeToolRound && round == 1;
                boolean waitingAnswerRound = scopeToolRound && round == 2;
                if (received != null && (!scopeToolRound || waitingAnswerRound)) received.countDown();
                try {
                    if (release != null && (!scopeToolRound || waitingAnswerRound)) release.await(12, TimeUnit.SECONDS);
                    String message = firstToolRound
                            ? "{\"role\":\"assistant\",\"content\":null,\"tool_calls\":[{\"id\":\"call-scope-summary\",\"type\":\"function\",\"function\":{\"name\":\"query_visible_grade_summary\",\"arguments\":\"{}\"}}]}"
                            : "{\"role\":\"assistant\",\"content\":\"Synthetic answer must not escape\"}";
                    String finishReason = firstToolRound ? "tool_calls" : "stop";
                    byte[] answer = ("{\"id\":\"synthetic-inflight\",\"object\":\"chat.completion\","
                            + "\"created\":1,\"model\":\"synthetic-chat-model\",\"choices\":[{\"index\":0,"
                            + "\"message\":" + message + ",\"finish_reason\":\"" + finishReason + "\"}]}")
                            .getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, answer.length);
                    exchange.getResponseBody().write(answer);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (IOException closed) {
                    // Cancelling the real Spring AI HTTP request closes this local synthetic response.
                } finally {
                    exchange.close();
                }
            });
            server.start();
            return server;
        } catch (IOException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    @Autowired JdbcTemplate db;
    @Autowired IdentityService identity;
    @Autowired JwtService jwt;
    @Autowired PasswordEncoder passwords;
    @Autowired MockMvc mvc;
    @Autowired TeachingAdminService teachingAdmin;

    @BeforeEach
    void createCommittedSyntheticTeacher() {
        teacherCourseScopeToolRound = false;
        teacherClassScopeToolRound = false;
        counselorClassScopeToolRound = false;
        studentClassTransferToolRound = false;
        providerRound.set(0);
        db.update("DELETE FROM ai_conversation WHERE owner_account_id=29991");
        db.update("DELETE FROM token_revocation WHERE account_id=29991");
        db.update("DELETE FROM iam_login_identifier WHERE account_id=29991");
        db.update("DELETE FROM iam_account WHERE id=29991");
        db.update("DELETE FROM iam_account WHERE id=29990");
        db.update("INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role,status,auth_version) "
                        + "VALUES(29990,'AI-CHAT-ADMIN-29990','ai-chat-admin-29990','synthetic-admin-hash','Synthetic Admin','ADMIN','ACTIVE',1)");
        db.update("INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role,status,auth_version) "
                        + "VALUES(29991,'AI-CHAT-29991','ai-chat-29991',?,'Synthetic In-flight Teacher','TEACHER','ACTIVE',1)",
                passwords.encode(OLD_PASSWORD));
    }

    @AfterAll
    static void stopProvider() {
        PROVIDER.stop(0);
        PROVIDER_WORKERS.shutdownNow();
    }

    @Test
    void realAiStreamReturnsFailedWithoutContentWhenDatabasePasswordChangesInFlight() throws Exception {
        CurrentUser teacher = identity.currentUser(29991);
        assertCredentialMutationStopsStream("mysql-password-change-in-flight", bearer ->
                identity.changePassword(teacher, OLD_PASSWORD, NEW_PASSWORD), "ACTIVE", "TEACHER", 2L);
    }

    @Test
    void realAiStreamReturnsFailedWithoutContentWhenDatabaseDisablesAccountInFlight() throws Exception {
        CurrentUser administrator = identity.currentUser(29990);
        assertCredentialMutationStopsStream("mysql-account-disable-in-flight", bearer ->
                identity.changeStatus(administrator, 29991, "DISABLED"), "DISABLED", "TEACHER", 2L);
    }

    @Test
    void realAiStreamReturnsFailedWithoutContentWhenDatabaseChangesRoleInFlight() throws Exception {
        CurrentUser administrator = identity.currentUser(29990);
        assertCredentialMutationStopsStream("mysql-role-change-in-flight", bearer ->
                identity.changeRole(administrator, 29991, "COUNSELOR"), "ACTIVE", "COUNSELOR", 2L);
    }

    @Test
    void realAiStreamReturnsFailedWithoutContentWhenBearerIsRevokedInFlight() throws Exception {
        CurrentUser teacher = identity.currentUser(29991);
        assertCredentialMutationStopsStream("mysql-bearer-revoked-in-flight",
                bearer -> identity.revoke(teacher, jwt.parse(bearer)), "ACTIVE", "TEACHER", 1L);
    }

    @Test
    void realAiStreamReturnsFailedWithoutContentWhenBearerExpiresInFlight() throws Exception {
        CurrentUser teacher = identity.currentUser(29991);
        JwtService shortLivedJwt = new JwtService("synthetic-ai-chat-inflight-mysql-secret-2026", 2);
        String bearer = shortLivedJwt.issue(teacher);
        String conversationId = com.jayway.jsonpath.JsonPath.read(
                mvc.perform(post("/api/v1/ai/assistant/conversations").header("Authorization", "Bearer " + bearer))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.data.conversationId");
        providerRequest = new CountDownLatch(1);
        releaseProvider = new CountDownLatch(1);
        String requestId = "mysql-bearer-expires-in-flight";
        int messageCountBefore = db.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class);
        String requestBody = "{\"conversationId\":\"" + conversationId + "\","
                + "\"clientRequestId\":\"" + requestId + "\","
                + "\"message\":\"请解释 GPA 的计算方法\",\"consentToExternalProcessing\":true}";

        try {
            MvcResult pending = mvc.perform(post("/api/v1/ai/assistant/stream")
                            .header("Authorization", "Bearer " + bearer)
                            .contentType(MediaType.APPLICATION_JSON).content(requestBody))
                    .andExpect(request().asyncStarted()).andReturn();
            assertThat(providerRequest.await(10, TimeUnit.SECONDS)).isTrue();
            Thread.sleep(2200);
            releaseProvider.countDown();

            pending.getAsyncResult(10_000);
            String sse = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(sse).contains("event:message_start", "event:message_end", "failed")
                    .doesNotContain("event:content_delta", "Synthetic answer must not escape", "event:error");
            assertThat(db.queryForObject("SELECT status FROM ai_message WHERE client_request_id=?",
                    String.class, requestId)).isEqualTo("FAILED");
            assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class))
                    .isEqualTo(messageCountBefore + 1);
            assertThat(db.queryForObject("SELECT auth_version FROM iam_account WHERE id=29991", Long.class))
                    .isEqualTo(1L);
        } finally {
            releaseProvider.countDown();
            providerRequest = null;
            releaseProvider = null;
            db.update("DELETE FROM ai_conversation WHERE owner_account_id=29991");
            db.update("DELETE FROM token_revocation WHERE account_id=29991");
            db.update("DELETE FROM iam_login_identifier WHERE account_id=29991");
            db.update("DELETE FROM iam_account WHERE id=29991");
        }
    }

    @Test
    void realAiStreamStopsGradeAnswerWhenTeacherCourseGrantIsRevokedDuringProviderWait() throws Exception {
        db.update("DELETE FROM grade_record WHERE id=39997");
        db.update("DELETE FROM student_profile WHERE id=39996");
        db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=29991");
        db.update("DELETE FROM staff_class_scope WHERE staff_account_id=29991");
        db.update("DELETE FROM course_catalog WHERE id=39995");
        db.update("DELETE FROM academic_term WHERE id=39994");
        db.update("DELETE FROM academic_class WHERE id=39993");
        db.update("DELETE FROM academic_department WHERE id=39992");
        db.update("INSERT INTO academic_department(id,name) VALUES(39992,'Synthetic in-flight scope department')");
        db.update("INSERT INTO academic_class(id,name,entry_year,department_id) VALUES(39993,'Synthetic in-flight scope class',2026,39992)");
        db.update("INSERT INTO academic_term(id,code,name,academic_year,term_order) VALUES(39994,'SYN-INFLIGHT-TERM','Synthetic in-flight term','2026-2027',1)");
        db.update("INSERT INTO course_catalog(id,name,default_credits,department_id) VALUES(39995,'Synthetic in-flight course',3,39992)");
        db.update("INSERT INTO student_profile(id,student_no,full_name,department_id,class_id,major) VALUES(39996,'SYN-INFLIGHT-STUDENT','Synthetic in-flight student',39992,39993,'Synthetic')");
        db.update("INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) VALUES(39997,39996,39995,39994,3,'EXAM',87,3.70,29990)");
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(29991,39993)");
        db.update("INSERT INTO teacher_course_scope(teacher_account_id,course_id) VALUES(29991,39995)");

        CurrentUser teacher = identity.currentUser(29991);
        CurrentUser administrator = identity.currentUser(29990);
        String bearer = jwt.issue(teacher);
        String conversationId = com.jayway.jsonpath.JsonPath.read(
                mvc.perform(post("/api/v1/ai/assistant/conversations").header("Authorization", "Bearer " + bearer))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.data.conversationId");
        providerRequest = new CountDownLatch(1);
        releaseProvider = new CountDownLatch(1);
        providerRound.set(0);
        teacherCourseScopeToolRound = true;
        int messagesBefore = db.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class);
        String requestId = "teacher-course-grant-revoked-in-flight";
        String requestBody = "{\"conversationId\":\"" + conversationId + "\",\"clientRequestId\":\"" + requestId
                + "\",\"message\":\"查询当前授权范围的成绩汇总\",\"consentToExternalProcessing\":true}";
        try {
            MvcResult pending = mvc.perform(post("/api/v1/ai/assistant/stream")
                            .header("Authorization", "Bearer " + bearer)
                            .contentType(MediaType.APPLICATION_JSON).content(requestBody))
                    .andExpect(request().asyncStarted()).andReturn();
            assertThat(providerRequest.await(10, TimeUnit.SECONDS)).as("provider waits on final answer after summary tool call").isTrue();
            assertThat(providerRound.get()).isEqualTo(2);

            teachingAdmin.replaceCourseScope(administrator, 29991, List.of());
            assertThat(db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=29991 AND course_id=39995", Integer.class)).isZero();
            releaseProvider.countDown();

            pending.getAsyncResult(10_000);
            String sse = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(sse).contains("event:message_start", "event:error", "AI_SCOPE_CHANGED")
                    .doesNotContain("event:content_delta", "Synthetic answer must not escape", "event:chart_ready");
            assertThat(db.queryForObject("SELECT status FROM ai_message WHERE client_request_id=?", String.class, requestId))
                    .isEqualTo("FAILED");
            assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_message WHERE client_request_id=?", Integer.class, requestId))
                    .isEqualTo(1);
            assertThat(db.queryForObject("SELECT score_value FROM grade_record WHERE id=39997", java.math.BigDecimal.class))
                    .isEqualByComparingTo("87.00");
            assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='SCOPE_REPLACE' AND actor_id=29990 AND outcome='SUCCESS'", Integer.class))
                    .isGreaterThanOrEqualTo(1);
        } finally {
            releaseProvider.countDown();
            providerRequest = null;
            releaseProvider = null;
            teacherCourseScopeToolRound = false;
            db.update("DELETE FROM ai_conversation WHERE owner_account_id=29991");
            db.update("DELETE FROM grade_record WHERE id=39997");
            db.update("DELETE FROM student_profile WHERE id=39996");
            db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=29991");
            db.update("DELETE FROM staff_class_scope WHERE staff_account_id=29991");
            db.update("DELETE FROM course_catalog WHERE id=39995");
            db.update("DELETE FROM academic_term WHERE id=39994");
            db.update("DELETE FROM academic_class WHERE id=39993");
            db.update("DELETE FROM academic_department WHERE id=39992");
        }
    }

    @Test
    void realAiStreamStopsGradeAnswerWhenTeacherClassGrantIsRevokedDuringProviderWait() throws Exception {
        db.update("DELETE FROM grade_record WHERE id=39977");
        db.update("DELETE FROM student_profile WHERE id=39976");
        db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=29991");
        db.update("DELETE FROM staff_class_scope WHERE staff_account_id=29991");
        db.update("DELETE FROM course_catalog WHERE id=39975");
        db.update("DELETE FROM academic_term WHERE id=39974");
        db.update("DELETE FROM academic_class WHERE id=39973");
        db.update("DELETE FROM academic_department WHERE id=39972");
        db.update("INSERT INTO academic_department(id,name) VALUES(39972,'Synthetic teacher class department')");
        db.update("INSERT INTO academic_class(id,name,entry_year,department_id) VALUES(39973,'Synthetic teacher class',2026,39972)");
        db.update("INSERT INTO academic_term(id,code,name,academic_year,term_order) VALUES(39974,'SYN-TEACHER-CLASS-TERM','Synthetic teacher class term','2026-2027',1)");
        db.update("INSERT INTO course_catalog(id,name,default_credits,department_id) VALUES(39975,'Synthetic teacher class course',3,39972)");
        db.update("INSERT INTO student_profile(id,student_no,full_name,department_id,class_id,major) VALUES(39976,'SYN-TEACHER-CLASS-STUDENT','Synthetic teacher class student',39972,39973,'Synthetic')");
        db.update("INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) VALUES(39977,39976,39975,39974,3,'EXAM',87,3.70,29990)");
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(29991,39973)");
        db.update("INSERT INTO teacher_course_scope(teacher_account_id,course_id) VALUES(29991,39975)");

        CurrentUser teacher = identity.currentUser(29991);
        CurrentUser administrator = identity.currentUser(29990);
        String bearer = jwt.issue(teacher);
        String conversationId = com.jayway.jsonpath.JsonPath.read(
                mvc.perform(post("/api/v1/ai/assistant/conversations").header("Authorization", "Bearer " + bearer))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.data.conversationId");
        providerRequest = new CountDownLatch(1);
        releaseProvider = new CountDownLatch(1);
        providerRound.set(0);
        teacherClassScopeToolRound = true;
        String requestId = "teacher-class-grant-revoked-in-flight";
        String requestBody = "{\"conversationId\":\"" + conversationId + "\",\"clientRequestId\":\"" + requestId
                + "\",\"message\":\"查询我授权范围的成绩汇总\",\"consentToExternalProcessing\":true}";
        try {
            MvcResult pending = mvc.perform(post("/api/v1/ai/assistant/stream")
                            .header("Authorization", "Bearer " + bearer)
                            .contentType(MediaType.APPLICATION_JSON).content(requestBody))
                    .andExpect(request().asyncStarted()).andReturn();
            assertThat(providerRequest.await(10, TimeUnit.SECONDS)).as("provider waits on final answer after teacher summary tool call").isTrue();
            assertThat(providerRound.get()).isEqualTo(2);

            teachingAdmin.replaceClassScope(administrator, 29991, List.of());
            assertThat(db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=29991 AND class_id=39973", Integer.class)).isZero();
            releaseProvider.countDown();

            pending.getAsyncResult(10_000);
            String sse = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(sse).contains("event:message_start", "event:error", "AI_SCOPE_CHANGED")
                    .doesNotContain("event:content_delta", "Synthetic answer must not escape", "event:chart_ready");
            assertThat(db.queryForObject("SELECT status FROM ai_message WHERE client_request_id=?", String.class, requestId))
                    .isEqualTo("FAILED");
            assertThat(db.queryForObject("SELECT score_value FROM grade_record WHERE id=39977", java.math.BigDecimal.class))
                    .isEqualByComparingTo("87.00");
        } finally {
            releaseProvider.countDown();
            providerRequest = null;
            releaseProvider = null;
            teacherClassScopeToolRound = false;
            db.update("DELETE FROM ai_conversation WHERE owner_account_id=29991");
            db.update("DELETE FROM grade_record WHERE id=39977");
            db.update("DELETE FROM student_profile WHERE id=39976");
            db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=29991");
            db.update("DELETE FROM staff_class_scope WHERE staff_account_id=29991");
            db.update("DELETE FROM course_catalog WHERE id=39975");
            db.update("DELETE FROM academic_term WHERE id=39974");
            db.update("DELETE FROM academic_class WHERE id=39973");
            db.update("DELETE FROM academic_department WHERE id=39972");
        }
    }

    @Test
    void realAiStreamStopsGradeAnswerWhenCounselorClassGrantIsRevokedDuringProviderWait() throws Exception {
        long counselorId = 29992;
        db.update("DELETE FROM ai_conversation WHERE owner_account_id=?", counselorId);
        db.update("DELETE FROM staff_class_scope WHERE staff_account_id=?", counselorId);
        db.update("DELETE FROM iam_account WHERE id=?", counselorId);
        db.update("DELETE FROM grade_record WHERE id=39987");
        db.update("DELETE FROM student_profile WHERE id=39986");
        db.update("DELETE FROM course_catalog WHERE id=39985");
        db.update("DELETE FROM academic_term WHERE id=39984");
        db.update("DELETE FROM academic_class WHERE id=39983");
        db.update("DELETE FROM academic_department WHERE id=39982");
        db.update("INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role,status,auth_version) "
                        + "VALUES(29992,'AI-CHAT-COUNSELOR-29992','ai-chat-counselor-29992','synthetic-counselor-hash','Synthetic In-flight Counselor','COUNSELOR','ACTIVE',1)");
        db.update("INSERT INTO academic_department(id,name) VALUES(39982,'Synthetic counselor scope department')");
        db.update("INSERT INTO academic_class(id,name,entry_year,department_id) VALUES(39983,'Synthetic counselor scope class',2026,39982)");
        db.update("INSERT INTO academic_term(id,code,name,academic_year,term_order) VALUES(39984,'SYN-COUNSELOR-TERM','Synthetic counselor term','2026-2027',1)");
        db.update("INSERT INTO course_catalog(id,name,default_credits,department_id) VALUES(39985,'Synthetic counselor course',3,39982)");
        db.update("INSERT INTO student_profile(id,student_no,full_name,department_id,class_id,major) VALUES(39986,'SYN-COUNSELOR-STUDENT','Synthetic counselor student',39982,39983,'Synthetic')");
        db.update("INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) VALUES(39987,39986,39985,39984,3,'EXAM',87,3.70,29990)");
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(29992,39983)");

        CurrentUser counselor = identity.currentUser(counselorId);
        CurrentUser administrator = identity.currentUser(29990);
        String bearer = jwt.issue(counselor);
        String conversationId = com.jayway.jsonpath.JsonPath.read(
                mvc.perform(post("/api/v1/ai/assistant/conversations").header("Authorization", "Bearer " + bearer))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.data.conversationId");
        providerRequest = new CountDownLatch(1);
        releaseProvider = new CountDownLatch(1);
        providerRound.set(0);
        counselorClassScopeToolRound = true;
        int messagesBefore = db.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class);
        String requestId = "counselor-class-grant-revoked-in-flight";
        String requestBody = "{\"conversationId\":\"" + conversationId + "\",\"clientRequestId\":\"" + requestId
                + "\",\"message\":\"查询我负责班级的成绩汇总\",\"consentToExternalProcessing\":true}";
        try {
            MvcResult pending = mvc.perform(post("/api/v1/ai/assistant/stream")
                            .header("Authorization", "Bearer " + bearer)
                            .contentType(MediaType.APPLICATION_JSON).content(requestBody))
                    .andExpect(request().asyncStarted()).andReturn();
            assertThat(providerRequest.await(10, TimeUnit.SECONDS)).as("provider waits on final answer after counselor summary tool call").isTrue();
            assertThat(providerRound.get()).isEqualTo(2);

            teachingAdmin.replaceClassScope(administrator, counselorId, List.of());
            assertThat(db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=29992 AND class_id=39983", Integer.class)).isZero();
            releaseProvider.countDown();

            pending.getAsyncResult(10_000);
            String sse = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(sse).contains("event:message_start", "event:error", "AI_SCOPE_CHANGED")
                    .doesNotContain("event:content_delta", "Synthetic answer must not escape", "event:chart_ready");
            assertThat(db.queryForObject("SELECT status FROM ai_message WHERE client_request_id=?", String.class, requestId))
                    .isEqualTo("FAILED");
            assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_message WHERE client_request_id=?", Integer.class, requestId))
                    .isEqualTo(1);
            assertThat(db.queryForObject("SELECT score_value FROM grade_record WHERE id=39987", java.math.BigDecimal.class))
                    .isEqualByComparingTo("87.00");
        } finally {
            releaseProvider.countDown();
            providerRequest = null;
            releaseProvider = null;
            counselorClassScopeToolRound = false;
            db.update("DELETE FROM ai_conversation WHERE owner_account_id=?", counselorId);
            db.update("DELETE FROM grade_record WHERE id=39987");
            db.update("DELETE FROM student_profile WHERE id=39986");
            db.update("DELETE FROM staff_class_scope WHERE staff_account_id=?", counselorId);
            db.update("DELETE FROM course_catalog WHERE id=39985");
            db.update("DELETE FROM academic_term WHERE id=39984");
            db.update("DELETE FROM academic_class WHERE id=39983");
            db.update("DELETE FROM academic_department WHERE id=39982");
            db.update("DELETE FROM iam_account WHERE id=?", counselorId);
        }
    }

    @Test
    void realAiStreamStopsGradeAnswerWhenStudentClassChangesDuringProviderWait() throws Exception {
        long studentAccountId = 29993;
        long departmentId = 39992;
        long oldClassId = 39993;
        long newClassId = 39994;
        long termId = 39995;
        long courseId = 39996;
        long studentId = 39997;
        long gradeId = 39998;

        db.update("DELETE FROM ai_conversation WHERE owner_account_id=?", studentAccountId);
        db.update("DELETE FROM token_revocation WHERE account_id=?", studentAccountId);
        db.update("DELETE FROM class_term_ranking WHERE student_id=? OR class_id IN (?,?)", studentId, oldClassId, newClassId);
        db.update("DELETE FROM student_term_summary WHERE student_id=?", studentId);
        db.update("DELETE FROM grade_record WHERE id=?", gradeId);
        db.update("UPDATE iam_account SET student_id=NULL WHERE id=?", studentAccountId);
        db.update("UPDATE student_profile SET account_id=NULL WHERE id=?", studentId);
        db.update("DELETE FROM student_profile WHERE id=?", studentId);
        db.update("DELETE FROM iam_login_identifier WHERE account_id=?", studentAccountId);
        db.update("DELETE FROM iam_account WHERE id=?", studentAccountId);
        db.update("DELETE FROM course_catalog WHERE id=?", courseId);
        db.update("DELETE FROM academic_term WHERE id=?", termId);
        db.update("DELETE FROM academic_class WHERE id IN (?,?)", oldClassId, newClassId);
        db.update("DELETE FROM academic_department WHERE id=?", departmentId);

        db.update("INSERT INTO academic_department(id,name) VALUES(?,?)", departmentId, "Synthetic student transfer department");
        db.update("INSERT INTO academic_class(id,name,entry_year,department_id,student_count) VALUES(?,?,2026,?,1),(?,?,2026,?,0)",
                oldClassId, "Synthetic old student class", departmentId, newClassId, "Synthetic new student class", departmentId);
        db.update("INSERT INTO academic_term(id,code,name,academic_year,term_order) VALUES(?,?,?,'2026-2027',1)",
                termId, "SYN-TR-39995", "Synthetic student transfer term");
        db.update("INSERT INTO course_catalog(id,name,default_credits,department_id) VALUES(?,?,3,?)",
                courseId, "Synthetic student transfer course", departmentId);
        db.update("INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role,status,auth_version,student_id) "
                        + "VALUES(?,?,?,?,?,'STUDENT','ACTIVE',1,NULL)",
                studentAccountId, "AI-CHAT-STUDENT-29993", "ai-chat-student-29993", "synthetic-student-hash",
                "Synthetic In-flight Student");
        db.update("INSERT INTO student_profile(id,student_no,full_name,department_id,class_id,major,account_id) VALUES(?,?,?,?,?,'Synthetic',?)",
                studentId, "SYN-TRANSFER-39997", "Synthetic In-flight Student", departmentId, oldClassId, studentAccountId);
        db.update("UPDATE iam_account SET student_id=? WHERE id=?", studentId, studentAccountId);
        db.update("INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) "
                + "VALUES(?,?,?,?,3,'EXAM',87,3.70,29990)", gradeId, studentId, courseId, termId);

        CurrentUser student = identity.currentUser(studentAccountId);
        CurrentUser administrator = identity.currentUser(29990);
        String bearer = jwt.issue(student);
        String conversationId = com.jayway.jsonpath.JsonPath.read(
                mvc.perform(post("/api/v1/ai/assistant/conversations").header("Authorization", "Bearer " + bearer))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.data.conversationId");
        providerRequest = new CountDownLatch(1);
        releaseProvider = new CountDownLatch(1);
        providerRound.set(0);
        studentClassTransferToolRound = true;
        String requestId = "student-class-transfer-in-flight";
        String requestBody = "{\"conversationId\":\"" + conversationId + "\",\"clientRequestId\":\"" + requestId
                + "\",\"message\":\"查询我的成绩汇总\",\"consentToExternalProcessing\":true}";
        try {
            MvcResult pending = mvc.perform(post("/api/v1/ai/assistant/stream")
                            .header("Authorization", "Bearer " + bearer)
                            .contentType(MediaType.APPLICATION_JSON).content(requestBody))
                    .andExpect(request().asyncStarted()).andReturn();
            assertThat(providerRequest.await(10, TimeUnit.SECONDS)).as("provider waits on student answer after own-summary tool call").isTrue();
            assertThat(providerRound.get()).isEqualTo(2);

            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                                    "/api/v1/admin/students/" + studentId)
                            .header("Authorization", "Bearer " + jwt.issue(administrator))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"classId\":\"" + newClassId + "\"}"))
                    .andExpect(status().isOk());
            assertThat(db.queryForObject("SELECT class_id FROM student_profile WHERE id=?", Long.class, studentId))
                    .isEqualTo(newClassId);
            assertThat(db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, oldClassId)).isZero();
            assertThat(db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, newClassId)).isEqualTo(1);
            releaseProvider.countDown();

            pending.getAsyncResult(10_000);
            String sse = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(sse).contains("event:message_start", "event:error", "AI_SCOPE_CHANGED")
                    .doesNotContain("event:content_delta", "Synthetic answer must not escape", "event:chart_ready");
            assertThat(db.queryForObject("SELECT status FROM ai_message WHERE client_request_id=?", String.class, requestId))
                    .isEqualTo("FAILED");
            assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_message WHERE client_request_id=?", Integer.class, requestId))
                    .isEqualTo(1);
            assertThat(db.queryForObject("SELECT score_value FROM grade_record WHERE id=?", java.math.BigDecimal.class, gradeId))
                    .isEqualByComparingTo("87.00");
            assertThat(db.queryForObject("SELECT student_id FROM iam_account WHERE id=?", Long.class, studentAccountId))
                    .isEqualTo(studentId);
        } finally {
            releaseProvider.countDown();
            providerRequest = null;
            releaseProvider = null;
            studentClassTransferToolRound = false;
            db.update("DELETE FROM ai_conversation WHERE owner_account_id=?", studentAccountId);
            db.update("DELETE FROM class_term_ranking WHERE student_id=? OR class_id IN (?,?)", studentId, oldClassId, newClassId);
            db.update("DELETE FROM student_term_summary WHERE student_id=?", studentId);
            db.update("DELETE FROM grade_record WHERE id=?", gradeId);
            db.update("UPDATE iam_account SET student_id=NULL WHERE id=?", studentAccountId);
            db.update("UPDATE student_profile SET account_id=NULL WHERE id=?", studentId);
            db.update("DELETE FROM student_profile WHERE id=?", studentId);
            db.update("DELETE FROM iam_login_identifier WHERE account_id=?", studentAccountId);
            db.update("DELETE FROM iam_account WHERE id=?", studentAccountId);
            db.update("DELETE FROM course_catalog WHERE id=?", courseId);
            db.update("DELETE FROM academic_term WHERE id=?", termId);
            db.update("DELETE FROM academic_class WHERE id IN (?,?)", oldClassId, newClassId);
            db.update("DELETE FROM academic_department WHERE id=?", departmentId);
        }
    }

    @Test
    void deletingConversationCancelsItsProviderWaitAndCascadesTheFailedMessage() throws Exception {
        CurrentUser teacher = identity.currentUser(29991);
        String bearer = jwt.issue(teacher);
        String conversationId = com.jayway.jsonpath.JsonPath.read(
                mvc.perform(post("/api/v1/ai/assistant/conversations").header("Authorization", "Bearer " + bearer))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.data.conversationId");
        providerRequest = new CountDownLatch(1);
        releaseProvider = new CountDownLatch(1);
        providerRound.set(0);
        String requestId = "conversation-delete-in-flight";
        String requestBody = "{\"conversationId\":\"" + conversationId + "\",\"clientRequestId\":\"" + requestId
                + "\",\"message\":\"GPA如何计算？\",\"consentToExternalProcessing\":true}";
        try {
            MvcResult pending = mvc.perform(post("/api/v1/ai/assistant/stream")
                            .header("Authorization", "Bearer " + bearer)
                            .contentType(MediaType.APPLICATION_JSON).content(requestBody))
                    .andExpect(request().asyncStarted()).andReturn();
            assertThat(providerRequest.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_message WHERE client_request_id=?", Integer.class, requestId))
                    .isEqualTo(1);

            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                                    "/api/v1/ai/assistant/conversations/{id}", conversationId)
                            .header("Authorization", "Bearer " + bearer))
                    .andExpect(status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.deleted").value(true));
            assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_conversation WHERE id=?", Integer.class, conversationId))
                    .isZero();
            assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_message WHERE client_request_id=?", Integer.class, requestId))
                    .isZero();

            pending.getAsyncResult(10_000);
            String sse = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(sse).contains("event:message_start", "event:message_end", "cancelled")
                    .doesNotContain("event:content_delta", "Synthetic answer must not escape", "event:error");
        } finally {
            releaseProvider.countDown();
            providerRequest = null;
            releaseProvider = null;
            db.update("DELETE FROM ai_conversation WHERE id=?", conversationId);
        }
    }

    private void assertCredentialMutationStopsStream(String requestId, Consumer<String> mutateCredential,
            String expectedStatus, String expectedRole, long expectedVersion) throws Exception {
        CurrentUser teacher = identity.currentUser(29991);
        String bearer = jwt.issue(teacher);
        String conversationId = com.jayway.jsonpath.JsonPath.read(
                mvc.perform(post("/api/v1/ai/assistant/conversations").header("Authorization", "Bearer " + bearer))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.data.conversationId");
        providerRequest = new CountDownLatch(1);
        releaseProvider = new CountDownLatch(1);
        int messageCountBefore = db.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class);
        String requestBody = "{\"conversationId\":\"" + conversationId + "\","
                + "\"clientRequestId\":\"" + requestId + "\","
                + "\"message\":\"请解释 GPA 的计算方法\",\"consentToExternalProcessing\":true}";

        MvcResult pending;
        try {
            pending = mvc.perform(post("/api/v1/ai/assistant/stream")
                            .header("Authorization", "Bearer " + bearer)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody))
                    .andExpect(request().asyncStarted()).andReturn();
            assertThat(providerRequest.await(10, TimeUnit.SECONDS)).isTrue();

            mutateCredential.accept(bearer);
            releaseProvider.countDown();

            pending.getAsyncResult(10_000);
            String sse = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(sse).contains("event:message_start", "event:message_end", "failed")
                    .doesNotContain("event:content_delta", "Synthetic answer must not escape", "event:error");
            assertThat(db.queryForObject("SELECT status FROM ai_message WHERE client_request_id=?",
                    String.class, requestId)).isEqualTo("FAILED");
            assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class))
                    .isEqualTo(messageCountBefore + 1); // One user intent row stores the terminal FAILED state.
            assertThat(db.queryForObject("SELECT auth_version FROM iam_account WHERE id=29991", Long.class))
                    .isEqualTo(expectedVersion);
            assertThat(db.queryForMap("SELECT status,role FROM iam_account WHERE id=29991"))
                    .containsEntry("status", expectedStatus).containsEntry("role", expectedRole);
        } finally {
            releaseProvider.countDown();
            providerRequest = null;
            releaseProvider = null;
            db.update("DELETE FROM ai_conversation WHERE owner_account_id=29991");
            db.update("DELETE FROM token_revocation WHERE account_id=29991");
            db.update("DELETE FROM iam_login_identifier WHERE account_id=29991");
            db.update("DELETE FROM iam_account WHERE id=29991");
            db.update("DELETE FROM iam_account WHERE id=29990");
        }
    }
}
