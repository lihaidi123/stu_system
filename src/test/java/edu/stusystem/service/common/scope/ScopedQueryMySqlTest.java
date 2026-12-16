package edu.stusystem.service.common.scope;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.service.common.identity.IdentityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import edu.stusystem.common.JwtService;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.ai.AiMessageStatus;
import edu.stusystem.service.common.ai.AiConversationService;
import edu.stusystem.service.common.ai.AiGradeOverviewTool;
import edu.stusystem.service.common.ai.AiCredentialBoundedExecutor;
import edu.stusystem.service.common.ai.AiWriteDraftService;
import edu.stusystem.service.common.ai.AiChartService;
import edu.stusystem.service.common.ai.AiChartHistoryService;
import edu.stusystem.service.common.ai.AiSummarySnapshotService;
import edu.stusystem.dto.ai.AiGradeOverview;
import edu.stusystem.dto.ai.AiChartIntent;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.mapper.ai.AiChartBlockRepository;
import jakarta.servlet.DispatcherType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("test")
@Transactional(isolation = Isolation.READ_COMMITTED)
@EnabledIfEnvironmentVariable(named = "AI_MYSQL_TEST_URL", matches = "jdbc:mysql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/stu_ai_test_[A-Za-z0-9_]+(?:\\?.*)?")
class ScopedQueryMySqlTest {
    private static final String URL = System.getenv("AI_MYSQL_TEST_URL");
    private static final AtomicInteger TEST_ADMIN_ID_SEQUENCE = new AtomicInteger(1000);
    private static final AtomicInteger TEST_CHART_HTTP_ACTOR_ID_SEQUENCE = new AtomicInteger(12000);
    private static final AtomicInteger TEST_CLIENT_ADDRESS_SEQUENCE = new AtomicInteger(1);
    private static final String GUARD = "jdbc:mysql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/stu_ai_test_[A-Za-z0-9_]+(?:\\?.*)?";

    @DynamicPropertySource
    static void isolatedProperties(DynamicPropertyRegistry properties) {
        if (URL == null || !URL.matches(GUARD)) throw new IllegalStateException("Dedicated local stu_ai_test_* schema required");
        String redisPort = System.getenv("AI_REDIS_TEST_PORT");
        if (redisPort == null || Integer.parseInt(redisPort) < 1024 || "6379".equals(redisPort)) {
            throw new IllegalStateException("Dedicated non-default Redis port required");
        }
        properties.add("spring.datasource.url", () -> URL);
        properties.add("spring.datasource.username", () -> System.getenv("AI_MYSQL_TEST_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("AI_MYSQL_TEST_PASSWORD"));
        properties.add("spring.data.redis.host", () -> "127.0.0.1");
        properties.add("spring.data.redis.port", () -> redisPort);
        properties.add("security.jwt.secret", () -> "synthetic-ai-scope-integration-secret-at-least-32-bytes");
        properties.add("ai.assistant.enabled", () -> "false");
        properties.add("ai.assistant.api-key", () -> "");
    }

    // Fixture writes use JdbcTemplate, so invalidate mapper session-local results before follow-up reads.
    @Autowired JdbcTemplate db;
    @Autowired SqlSessionTemplate mybatisSession;
    @Autowired ScopedQueryService queries;
    @Autowired IdentityService identity;
    @Autowired AiConversationService conversations;
    @Autowired QueryScopeGuard queryScopes;
    @Autowired AiCredentialBoundedExecutor credentialExecutor;
    @Autowired AiWriteDraftService writeDrafts;
    @Autowired AiChartService aiCharts;
    @Autowired AiChartHistoryService chartHistory;
    @Autowired AiSummarySnapshotService summarySnapshots;
    @Autowired edu.stusystem.service.admin.StudentService studentAdmin;
    @Autowired AiChartBlockRepository chartBlocks;
    @Autowired AiGradeOverviewTool gradeOverviewTool;
    @Autowired ApplicationContext application;
    @Autowired edu.stusystem.mapper.grade.GradeReadMapper gradeReads;
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired StringRedisTemplate redis;
    @LocalServerPort int apiPort;
    private CurrentUser admin;
    private CurrentUser teacher;
    private CurrentUser counselor;
    private CurrentUser student;

    @BeforeEach
    void seedOnlyInsideTestTransaction() {
        db.update("INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role) VALUES "
                + "(1,'synthetic-a','synthetic-admin','not-a-login-hash','Admin','ADMIN'),"
                + "(2,'synthetic-t','synthetic-teacher','not-a-login-hash','Teacher','TEACHER'),"
                + "(3,'synthetic-c','synthetic-counselor','not-a-login-hash','Counselor','COUNSELOR'),"
                + "(4,'synthetic-s','synthetic-student','not-a-login-hash','Student','STUDENT'),"
                + "(5,'synthetic-s2','synthetic-student2','not-a-login-hash','Other','STUDENT')");
        db.update("INSERT INTO academic_department(id,name) VALUES(10,'Synthetic Department')");
        db.update("INSERT INTO academic_class(id,name,entry_year,department_id) VALUES(11,'Visible',2026,10),(12,'Hidden',2026,10)");
        db.update("INSERT INTO academic_term(id,code,name,academic_year,term_order) VALUES(31,'SYN-1','Synthetic term 1','2026-2027',1),(32,'SYN-2','Synthetic term 2','2026-2027',2)");
        db.update("INSERT INTO course_catalog(id,name,default_credits,department_id) VALUES(21,'Granted course',3,10),(22,'Other course',2,10),(23,'No visible facts',1,10)");
        db.update("INSERT INTO student_profile(id,student_no,full_name,department_id,class_id,major,account_id) VALUES"
                + "(41,'SYN-41','Visible Student',10,11,'Synthetic',4),(42,'SYN-42','Hidden Student',10,12,'Synthetic',5),"
                + "(43,'SYN-43','No Grade Student',10,11,'Synthetic',NULL)");
        db.update("UPDATE iam_account SET student_id=41 WHERE id=4");
        db.update("UPDATE iam_account SET student_id=42 WHERE id=5");
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(2,11),(3,11)");
        db.update("INSERT INTO teacher_course_scope(teacher_account_id,course_id) VALUES(2,21)");
        db.update("INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) VALUES"
                + "(101,41,21,31,3,'EXAM',80,3,1),(102,41,22,31,2,'EXAM',100,5,1),(103,42,21,31,3,'EXAM',60,1,1)");
        admin = identity.currentUser(1);
        teacher = identity.currentUser(2);
        counselor = identity.currentUser(3);
        student = identity.currentUser(4);
    }

    @Test
    void fullApplicationContextStartsWithoutAiKeyAndAppliesAllMigrations() {
        assertThat(application.getBeansOfType(ChatClient.class)).isEmpty();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE success=1 AND version IS NOT NULL", Integer.class)).isEqualTo(18);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('ai_write_draft','ai_confirmation')", Integer.class)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='iam_login_identifier'", Integer.class)).isEqualTo(1);
        assertThat(application.getEnvironment().getProperty("ai.assistant.api-key")).isEmpty();
        assertThat(application.getBean("apiErrors").getClass().getName()).startsWith("edu.stusystem.common.ApiErrors");
        assertThat(application.getBeansOfType(org.springframework.security.web.SecurityFilterChain.class)).hasSize(1);
    }

    @Test
    void dashboardSummarySnapshotsReuseEachRolesCurrentScopeAndRequestedFilters() throws Exception {
        String adminToken = jwt.issue(admin);
        String teacherToken = jwt.issue(teacher);
        String counselorToken = jwt.issue(counselor);
        String studentToken = jwt.issue(student);

        mvc.perform(get("/api/v1/ai/assistant/summary").header("Authorization", "Bearer " + adminToken)
                        .param("termId", "31"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.metrics.recordCount").value(3))
                .andExpect(jsonPath("$.data.metrics.studentCount").value(2))
                .andExpect(jsonPath("$.data.termId").value(31));

        mvc.perform(get("/api/v1/ai/assistant/summary").header("Authorization", "Bearer " + teacherToken)
                        .param("termId", "31").param("classId", "11").param("courseId", "21"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.metrics.recordCount").value(1))
                .andExpect(jsonPath("$.data.metrics.studentCount").value(1))
                .andExpect(jsonPath("$.data.classId").value(11)).andExpect(jsonPath("$.data.courseId").value(21));
        mvc.perform(get("/api/v1/ai/assistant/summary").header("Authorization", "Bearer " + teacherToken)
                        .param("termId", "31").param("classId", "11").param("courseId", "22"))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/ai/assistant/summary").header("Authorization", "Bearer " + counselorToken)
                        .param("termId", "31").param("classId", "11"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.metrics.recordCount").value(2))
                .andExpect(jsonPath("$.data.metrics.studentCount").value(1));

        mvc.perform(get("/api/v1/ai/assistant/summary").header("Authorization", "Bearer " + studentToken)
                        .param("termId", "31"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.metrics.recordCount").value(2))
                .andExpect(jsonPath("$.data.metrics.studentCount").value(1));
    }

    @Test
    void dashboardSummaryFilterMatrixKeepsRoleScopeAndEmptyMetricsConsistent() throws Exception {
        String adminToken = jwt.issue(admin);
        String teacherToken = jwt.issue(teacher);
        String counselorToken = jwt.issue(counselor);
        String studentToken = jwt.issue(student);

        assertSummaryFilter(adminToken, Map.of(), 3, 2, 80.0);
        assertSummaryFilter(adminToken, Map.of("termId", "31", "classId", "11", "courseId", "22"), 1, 1, 100.0);
        assertSummaryFilter(adminToken, Map.of("termId", "31", "classId", "12", "courseId", "21"), 1, 1, 60.0);
        assertSummaryFilter(adminToken, Map.of("classId", "12", "courseId", "22"), 0, 0, null);
        assertSummaryFilter(adminToken, Map.of("courseId", "23"), 0, 0, null);
        assertSummaryFilter(adminToken, Map.of("termId", "32"), 0, 0, null);

        assertSummaryFilter(teacherToken, Map.of(), 1, 1, 80.0);
        assertSummaryFilter(teacherToken, Map.of("termId", "31", "classId", "11", "courseId", "21"), 1, 1, 80.0);
        assertSummaryFilter(teacherToken, Map.of("termId", "32"), 0, 0, null);
        assertSummaryFilterUnavailable(teacherToken, Map.of("courseId", "22"));
        assertSummaryFilterUnavailable(teacherToken, Map.of("classId", "12"));
        assertSummaryFilterUnavailable(teacherToken, Map.of("termId", "99999"));

        assertSummaryFilter(counselorToken, Map.of(), 2, 1, 90.0);
        assertSummaryFilter(counselorToken, Map.of("classId", "11", "courseId", "21"), 1, 1, 80.0);
        assertSummaryFilter(counselorToken, Map.of("classId", "11", "courseId", "22"), 1, 1, 100.0);
        assertSummaryFilter(counselorToken, Map.of("termId", "32"), 0, 0, null);
        assertSummaryFilterUnavailable(counselorToken, Map.of("classId", "12"));
        assertSummaryFilterUnavailable(counselorToken, Map.of("courseId", "23"));

        assertSummaryFilter(studentToken, Map.of(), 2, 1, 90.0);
        assertSummaryFilter(studentToken, Map.of("termId", "31", "classId", "11", "courseId", "21"), 1, 1, 80.0);
        assertSummaryFilter(studentToken, Map.of("courseId", "22"), 1, 1, 100.0);
        assertSummaryFilter(studentToken, Map.of("termId", "32"), 0, 0, null);
        assertSummaryFilterUnavailable(studentToken, Map.of("classId", "12"));
        assertSummaryFilterUnavailable(studentToken, Map.of("courseId", "23"));

        db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=2");
        mybatisSession.clearCache();
        assertSummaryFilter(teacherToken, Map.of(), 0, 0, null);
        db.update("DELETE FROM staff_class_scope WHERE staff_account_id=3");
        mybatisSession.clearCache();
        assertSummaryFilter(counselorToken, Map.of(), 0, 0, null);
        db.update("DELETE FROM grade_record WHERE student_id=41");
        mybatisSession.clearCache();
        assertSummaryFilter(studentToken, Map.of(), 0, 0, null);
    }

    @Test
    void staleSummaryExplanationIsRejectedForEveryRoleAfterVisibleFactChanges() throws Exception {
        List<CurrentUser> actors = List.of(admin, teacher, counselor, student);
        List<String> oldSnapshots = new ArrayList<>();
        for (CurrentUser actor : actors) {
            String token = jwt.issue(actor);
            String body = fetchSummaryBody(token, Map.of("termId", "31"));
            oldSnapshots.add(com.jayway.jsonpath.JsonPath.read(body, "$.data.snapshotId"));
        }

        db.update("UPDATE grade_record SET score_value=95 WHERE id=101");
        assertThat(application.getBeansOfType(ChatClient.class)).isEmpty();
        for (int index = 0; index < actors.size(); index++) {
            String token = jwt.issue(actors.get(index));
            int clientOctet = 1 + index;
            mvc.perform(post("/api/v1/ai/assistant/summary/explanation")
                            .header("Authorization", "Bearer " + token)
                            .with(request -> { request.setRemoteAddr("198.51.100." + clientOctet); return request; })
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("{\"snapshotId\":\"" + oldSnapshots.get(index) + "\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("AI_SNAPSHOT_STALE"))
                    .andExpect(jsonPath("$.data").doesNotExist());
        }
        String refreshedTeacher = fetchSummaryBody(jwt.issue(teacher), Map.of("termId", "31", "classId", "11", "courseId", "21"));
        assertThat(((Number) com.jayway.jsonpath.JsonPath.read(refreshedTeacher, "$.data.metrics.arithmeticAverage")).doubleValue())
                .isEqualTo(95.0);
        assertThat(db.queryForObject("SELECT score_value FROM grade_record WHERE id=101", java.math.BigDecimal.class))
                .isEqualByComparingTo("95.00");
    }

    @Test
    void counselorAndStudentCannotProbeAiWriteDraftBeforePasswordVerification() throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=2", passwordEncoder.encode("TeacherPass!234"));
        String teacherToken = jwt.issue(teacher);
        AiCredentialReference teacherCredential = AiCredentialReference.fromAuthenticatedClaims(teacher,
                jwt.parse(teacherToken));
        var teacherConversation = conversations.create(teacher, teacherCredential);
        Map<String, Object> prepared = writeDrafts.prepare(teacher, teacherCredential, teacherConversation.id(),
                "GRADE_CREATE", Map.of("studentId", "43", "courseId", "21", "termId", "31",
                        "score", "78", "assessmentType", "EXAM"));
        String draftId = prepared.get("draftId").toString();
        int gradeCount = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);

        for (CurrentUser caller : List.of(counselor, student)) {
            String token = jwt.issue(caller);
            AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(caller, jwt.parse(token));
            var callerConversation = conversations.create(caller, credential);
            ApiException prepareDenied = assertThrows(ApiException.class, () -> writeDrafts.prepare(caller, credential,
                    callerConversation.id(), "GRADE_CREATE", Map.of("studentId", "43", "courseId", "21",
                            "termId", "31", "score", "78", "assessmentType", "EXAM")));
            assertThat(prepareDenied.code()).isEqualTo("AI_OPERATION_DENIED");

            mvc.perform(get("/api/v1/ai/assistant/write-drafts/{id}", draftId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("AI_WRITE_DRAFT_UNAVAILABLE"));
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            "/api/v1/ai/assistant/write-drafts/{id}/details", draftId)
                            .header("Authorization", "Bearer " + token)
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("{\"score\":\"99\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AI_OPERATION_DENIED"));
            mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/confirmations",
                            draftId)
                            .header("Authorization", "Bearer " + token)
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("{\"currentPassword\":\"unused\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AI_OPERATION_DENIED"));
            mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/execute", draftId)
                            .header("Authorization", "Bearer " + token)
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("{\"confirmationToken\":\"01234567890123456789012345678901\",\"requestId\":\"readonly-denied\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AI_OPERATION_DENIED"));
        }
        assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class)).isEqualTo(gradeCount);
        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId))
                .isEqualTo("PREPARED");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_confirmation WHERE draft_id=?", Integer.class, draftId))
                .isZero();
    }

    @Test
    void administrativeDraftRoutesDenyEveryNonAdminWithoutMutation() throws Exception {
        String adminToken = jwt.issue(admin);
        AiCredentialReference adminCredential = AiCredentialReference.fromAuthenticatedClaims(admin,
                jwt.parse(adminToken));
        var conversation = conversations.create(admin, adminCredential);
        Map<String, Object> draft = writeDrafts.prepare(admin, adminCredential, conversation.id(), "STUDENT_CREATE",
                Map.of("fullName", "Matrix Draft Student", "gender", "FEMALE", "departmentId", "10",
                        "classId", "11", "major", "Synthetic"));
        String draftId = draft.get("draftId").toString();
        int draftCount = db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class);
        int studentCount = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        String sensitiveFailureKey = "auth:sensitive:account:1:failures";
        boolean passwordFailureKeyExisted = Boolean.TRUE.equals(redis.hasKey(sensitiveFailureKey));

        List<CurrentUser> nonAdmins = List.of(teacher, counselor, student, identity.currentUser(5));
        for (CurrentUser caller : nonAdmins) {
            AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(caller,
                    jwt.parse(jwt.issue(caller)));
            ApiException prepareDenied = assertThrows(ApiException.class,
                    () -> writeDrafts.prepare(caller, credential, conversation.id(), "STUDENT_CREATE",
                            Map.of("fullName", "Denied Draft", "gender", "FEMALE", "departmentId", "10",
                                    "classId", "11", "major", "Synthetic")));
            assertThat(prepareDenied.code()).isEqualTo("AI_OPERATION_DENIED");

            mvc.perform(get("/api/v1/ai/assistant/write-drafts/{id}", draftId)
                            .header("Authorization", "Bearer " + jwt.issue(caller)))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("AI_WRITE_DRAFT_UNAVAILABLE"));

            int expectedWriteStatus = "TEACHER".equals(caller.role()) ? 404 : 403;
            String expectedWriteCode = "TEACHER".equals(caller.role())
                    ? "AI_WRITE_DRAFT_UNAVAILABLE" : "AI_OPERATION_DENIED";
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            "/api/v1/ai/assistant/write-drafts/{id}/details", draftId)
                            .header("Authorization", "Bearer " + jwt.issue(caller))
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("{\"studentNo\":\"DENIED-100\"}"))
                    .andExpect(status().is(expectedWriteStatus)).andExpect(jsonPath("$.code").value(expectedWriteCode));

            mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/confirmations", draftId)
                            .header("Authorization", "Bearer " + jwt.issue(caller))
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("{\"currentPassword\":\"should-not-be-checked\"}"))
                    .andExpect(status().is(expectedWriteStatus)).andExpect(jsonPath("$.code").value(expectedWriteCode));

            mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/execute", draftId)
                            .header("Authorization", "Bearer " + jwt.issue(caller))
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("{\"confirmationToken\":\"01234567890123456789012345678901\",\"requestId\":\"denied-matrix\"}"))
                    .andExpect(status().is(expectedWriteStatus)).andExpect(jsonPath("$.code").value(expectedWriteCode));
        }

        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId))
                .isEqualTo("PREPARED");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_confirmation WHERE draft_id=?", Integer.class, draftId))
                .isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class)).isEqualTo(draftCount);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class)).isEqualTo(studentCount);
        assertThat(Boolean.TRUE.equals(redis.hasKey(sensitiveFailureKey))).isEqualTo(passwordFailureKeyExisted);
    }

    @Test
    void anotherAdministratorCannotReadOrAdvanceAnOwnedDraft() throws Exception {
        db.update("INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role) VALUES(6,'synthetic-admin2','synthetic-admin2','not-a-login-hash','Other Admin','ADMIN')");
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        String ownerToken = jwt.issue(admin);
        AiCredentialReference ownerCredential = AiCredentialReference.fromAuthenticatedClaims(admin,
                jwt.parse(ownerToken));
        var conversation = conversations.create(admin, ownerCredential);
        Map<String, Object> preview = writeDrafts.prepare(admin, ownerCredential, conversation.id(), "STUDENT_CREATE",
                Map.of("fullName", "Owned Synthetic Draft", "gender", "FEMALE", "departmentId", "10",
                        "classId", "11", "major", "Synthetic"));
        String draftId = preview.get("draftId").toString();
        int studentCount = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        String attackerToken = jwt.issue(identity.currentUser(6));

        mvc.perform(get("/api/v1/ai/assistant/write-drafts/{id}", draftId)
                        .header("Authorization", "Bearer " + attackerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AI_WRITE_DRAFT_UNAVAILABLE"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/v1/ai/assistant/write-drafts/{id}/details", draftId)
                        .header("Authorization", "Bearer " + attackerToken)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"studentNo\":\"ATTACKER-OWNED\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AI_WRITE_DRAFT_UNAVAILABLE"));
        mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/confirmations", draftId)
                        .header("Authorization", "Bearer " + attackerToken)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"attacker-password\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AI_WRITE_DRAFT_UNAVAILABLE"));
        mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/execute", draftId)
                        .header("Authorization", "Bearer " + attackerToken)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"confirmationToken\":\"01234567890123456789012345678901\",\"requestId\":\"other-admin-attack\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AI_WRITE_DRAFT_UNAVAILABLE"));

        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId))
                .isEqualTo("PREPARED");
        assertThat(db.queryForObject("SELECT canonical_payload FROM ai_write_draft WHERE id=?", String.class, draftId))
                .doesNotContain("ATTACKER-OWNED");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_confirmation WHERE draft_id=?", Integer.class, draftId))
                .isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class)).isEqualTo(studentCount);
    }

    @Test
    void unknownAiDraftIsRejectedBeforeSensitivePasswordVerification() throws Exception {
        mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/confirmations",
                        "00000000-0000-0000-0000-000000000002")
                        .header("Authorization", "Bearer " + jwt.issue(admin))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AI_WRITE_DRAFT_UNAVAILABLE"));
    }

    @Test
    void studentProfileCreateDraftLeavesStudentNumberForTheAdminToSupply() throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        String adminToken = jwt.issue(admin);
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin,
                jwt.parse(adminToken));
        var conversation = conversations.create(admin, credential);
        int studentCount = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int draftCount = db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class);

        ApiException missingClass = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "STUDENT_CREATE", Map.of("fullName", "Invalid Class Draft", "gender", "FEMALE",
                        "departmentId", "10", "classId", "999999", "major", "Synthetic")));
        assertThat(missingClass.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        ApiException mismatchedDepartment = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "STUDENT_CREATE", Map.of("fullName", "Invalid Department Draft", "gender", "FEMALE",
                        "departmentId", "999999", "classId", "11", "major", "Synthetic")));
        assertThat(mismatchedDepartment.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class)).isEqualTo(studentCount);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class)).isEqualTo(draftCount);

        Map<String, Object> preview = writeDrafts.prepare(admin, credential, conversation.id(), "STUDENT_CREATE",
                Map.of("fullName", "Draft Student", "gender", "FEMALE", "departmentId", "10",
                        "classId", "11", "major", "Synthetic"));

        assertThat(preview.get("requiresInput")).isEqualTo(List.of("studentNo"));
        String draftId = preview.get("draftId").toString();
        assertThat(db.queryForObject("SELECT canonical_payload FROM ai_write_draft WHERE id=?", String.class, draftId))
                .doesNotContain("studentNo", "Draft Student number");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class)).isEqualTo(studentCount);

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/v1/ai/assistant/write-drafts/{id}/details", draftId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"studentNo\":\"SYN-41\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDENT_NUMBER_EXISTS"));
        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId)).isEqualTo("PREPARED");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class)).isEqualTo(studentCount);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class)).isEqualTo(draftCount + 1);

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/v1/ai/assistant/write-drafts/{id}/details", draftId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"studentNo\":\"SYN-44\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requiresInput").doesNotExist())
                .andExpect(jsonPath("$.data.after.studentNo").value("SYN-44"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class)).isEqualTo(studentCount);

        var confirmation = writeDrafts.confirm(admin, credential, UUID.fromString(draftId), "AdminPass!234");
        writeDrafts.execute(admin, credential, UUID.fromString(draftId), confirmation.get("confirmationToken").toString(),
                "student-create-once");
        assertThat(db.queryForObject("SELECT full_name FROM student_profile WHERE student_no='SYN-44'", String.class))
                .isEqualTo("Draft Student");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class)).isEqualTo(studentCount + 1);
    }

    @Test
    void studentProfileUpdateAndDeleteReuseLifecycleValidation() {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin, jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);

        Map<String, Object> update = writeDrafts.prepare(admin, credential, conversation.id(), "STUDENT_UPDATE",
                Map.of("studentId", "43", "fields", Map.of("fullName", "Updated No Grade", "major", "History",
                        "requiresStudentNo", true)));
        UUID updateId = UUID.fromString(update.get("draftId").toString());
        assertThat(update.get("requiresInput")).isEqualTo(List.of("studentNo"));
        ApiException duplicateNumber = assertThrows(ApiException.class, () -> writeDrafts.completeDetails(admin,
                credential, updateId, Map.of("studentNo", "SYN-41")));
        assertThat(duplicateNumber.code()).isEqualTo("STUDENT_NUMBER_EXISTS");
        writeDrafts.completeDetails(admin, credential, updateId, Map.of("studentNo", "SYN-43-UPDATED"));
        assertThat(update.get("before").toString()).contains("No Grade Student");
        var updateConfirmation = writeDrafts.confirm(admin, credential, updateId, "AdminPass!234");
        writeDrafts.execute(admin, credential, updateId, updateConfirmation.get("confirmationToken").toString(), "student-update-once");
        assertThat(db.queryForMap("SELECT student_no,full_name,major FROM student_profile WHERE id=43"))
                .containsEntry("student_no", "SYN-43-UPDATED")
                .containsEntry("full_name", "Updated No Grade").containsEntry("major", "History");

        int draftCountBeforeProtectedDeletes = db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class);
        long referencedGradeCount = db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=41", Long.class);
        ApiException protectedDelete = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "STUDENT_DELETE", Map.of("studentId", "41")));
        assertThat(protectedDelete.code()).isEqualTo("STUDENT_HAS_GRADES");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class)).isEqualTo(draftCountBeforeProtectedDeletes);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=41", Integer.class)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=41", Long.class)).isEqualTo(referencedGradeCount);
        db.update("UPDATE student_profile SET account_id=NULL WHERE id=42");
        db.update("UPDATE iam_account SET student_id=43 WHERE id=5");
        db.update("UPDATE student_profile SET account_id=5 WHERE id=43");
        mybatisSession.clearCache();
        ApiException boundDelete = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "STUDENT_DELETE", Map.of("studentId", "43")));
        assertThat(boundDelete.code()).isEqualTo("STUDENT_ACCOUNT_BOUND");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class)).isEqualTo(draftCountBeforeProtectedDeletes);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=43 AND account_id=5", Integer.class))
                .isEqualTo(1);
        assertThat(db.queryForObject("SELECT student_id FROM iam_account WHERE id=5", Long.class)).isEqualTo(43L);
        long authVersionBeforeUnbind = db.queryForObject("SELECT auth_version FROM iam_account WHERE id=5", Long.class);
        Map<String, Object> deletion = writeDrafts.prepare(admin, credential, conversation.id(), "STUDENT_DELETE",
                Map.of("studentId", "43", "unbindAccount", true));
        assertThat(deletion.get("unbindAccount")).isEqualTo(true);
        @SuppressWarnings("unchecked")
        Map<String, Object> deletionBefore = (Map<String, Object>) deletion.get("before");
        assertThat(deletionBefore).containsEntry("accountBound", true);
        UUID deleteId = UUID.fromString(deletion.get("draftId").toString());
        var deleteConfirmation = writeDrafts.confirm(admin, credential, deleteId, "AdminPass!234");
        writeDrafts.execute(admin, credential, deleteId, deleteConfirmation.get("confirmationToken").toString(), "student-delete-once");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=43", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT student_id FROM iam_account WHERE id=5", Long.class)).isNull();
        assertThat(db.queryForObject("SELECT auth_version FROM iam_account WHERE id=5", Long.class))
                .isEqualTo(authVersionBeforeUnbind + 1);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE id=5", Integer.class)).isEqualTo(1);

        db.update("INSERT INTO student_profile(id,student_no,full_name,department_id,class_id,major,account_id) VALUES(44,'SYN-44-STALE','Stale Draft Student',10,11,'Synthetic',NULL)");
        Map<String, Object> staleUpdate = writeDrafts.prepare(admin, credential, conversation.id(), "STUDENT_UPDATE",
                Map.of("studentId", "44", "fields", Map.of("fullName", "Must Not Be Applied")));
        UUID staleDraftId = UUID.fromString(staleUpdate.get("draftId").toString());
        var staleConfirmation = writeDrafts.confirm(admin, credential, staleDraftId, "AdminPass!234");
        studentAdmin.deleteStudent(admin, 44);
        ApiException deletedTarget = assertThrows(ApiException.class, () -> writeDrafts.execute(admin, credential,
                staleDraftId, staleConfirmation.get("confirmationToken").toString(), "student-update-deleted-target"));
        assertThat(deletedTarget.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=44", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, staleDraftId.toString()))
                .isEqualTo("INVALIDATED");
        assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class, staleDraftId.toString()))
                .isEqualTo("INVALIDATED");
    }

    @Test
    void studentProfileDraftTransferWithGradesRebuildsBothClassHeadcountsAndRankings() {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin, jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);
        long originalGradeCount = db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=41", Long.class);
        Map<String, Object> preview = writeDrafts.prepare(admin, credential, conversation.id(), "STUDENT_UPDATE",
                Map.of("studentId", "41", "fields", Map.of("classId", "12")));
        UUID draftId = UUID.fromString(preview.get("draftId").toString());
        var confirmation = writeDrafts.confirm(admin, credential, draftId, "AdminPass!234");

        TestTransaction.flagForCommit();
        TestTransaction.end();
        boolean fixtureNeedsCleanup = true;
        try {
            Map<String, Object> result = writeDrafts.execute(admin, credential, draftId,
                    confirmation.get("confirmationToken").toString(), "ai-student-transfer-once");
            assertThat(result).containsEntry("updated", true).containsEntry("classChanged", true);
            assertThat(db.queryForObject("SELECT class_id FROM student_profile WHERE id=41", Long.class)).isEqualTo(12L);
            assertThat(db.queryForObject("SELECT student_count FROM academic_class WHERE id=11", Integer.class)).isEqualTo(1);
            assertThat(db.queryForObject("SELECT student_count FROM academic_class WHERE id=12", Integer.class)).isEqualTo(2);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=41", Long.class))
                    .isEqualTo(originalGradeCount);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE student_id=41 AND class_id=11",
                    Integer.class)).isZero();
            assertThat(db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE student_id=41 AND class_id=12",
                    Integer.class)).isGreaterThan(0);
            assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId.toString()))
                    .isEqualTo("EXECUTED");
            assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class, draftId.toString()))
                    .isEqualTo("CONSUMED");
            cleanupCommittedConcurrencyFixture();
            fixtureNeedsCleanup = false;
        } finally {
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            if (fixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
        }
    }

    @Test
    void gradeUpdateDraftAcceptsChineseAssessmentType() {
        var credential = AiCredentialReference.fromAuthenticatedClaims(admin, jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);
        var draft = writeDrafts.prepare(admin, credential, conversation.id(), "GRADE_UPDATE",
                Map.of("gradeId", "101", "version", "0", "assessmentType", "考查"));

        @SuppressWarnings("unchecked")
        var after = (Map<String, Object>) draft.get("after");
        assertThat(after).containsEntry("assessmentType", "ASSESSMENT");
    }

    @Test
    void staffAccountCreateUsesAdminOnlySupplementAndTransientTemporaryPassword() {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin, jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);
        Map<String, Object> draftView = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_CREATE",
                Map.of("realName", "New Instructor", "role", "TEACHER", "status", "ACTIVE"));
        UUID draftId = UUID.fromString(draftView.get("draftId").toString());
        assertThat(draftView.get("requiresInput")).isEqualTo(List.of("businessNo", "username"));
        var complete = writeDrafts.completeDetails(admin, credential, draftId,
                Map.of("businessNo", "NEW-77", "username", "newstaff", "email", "newstaff@example.edu", "phone", "15500000000"));
        assertThat(complete).doesNotContainKey("requiresInput");
        String canonical = db.queryForObject("SELECT canonical_payload FROM ai_write_draft WHERE id=?", String.class, draftId.toString());
        assertThat(canonical).contains("NEW-77", "newstaff").doesNotContain("StaffInit!234");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE username='newstaff'", Integer.class)).isZero();

        var confirmation = writeDrafts.confirm(admin, credential, draftId, "AdminPass!234");
        Map<String, Object> result = writeDrafts.execute(admin, credential, draftId,
                confirmation.get("confirmationToken").toString(), "account-create-once", "StaffInit!234");
        assertThat(result).containsEntry("created", true).containsEntry("mustChangePassword", true);
        Map<String, Object> account = db.queryForMap("SELECT role,status,must_change_password,password_hash FROM iam_account WHERE username='newstaff'");
        assertThat(account).containsEntry("role", "TEACHER").containsEntry("status", "ACTIVE").containsEntry("must_change_password", true);
        assertThat(account.get("password_hash").toString()).doesNotContain("StaffInit!234");
        assertThat(passwordEncoder.matches("StaffInit!234", account.get("password_hash").toString())).isTrue();
        assertThat(db.queryForObject("SELECT canonical_payload FROM ai_write_draft WHERE id=?", String.class, draftId.toString()))
                .doesNotContain("StaffInit!234");

        ApiException adminCreationDenied = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin,
                credential, conversation.id(), "ACCOUNT_CREATE", Map.of("realName", "New Admin", "role", "ADMIN")));
        assertThat(adminCreationDenied.code()).isEqualTo("AI_OPERATION_DENIED");
    }

    @Test
    void cancellingActiveDraftInvalidatesConfirmationAndBlocksExecution() throws Exception {
        String adminToken = jwt.issue(admin);
        var credential = AiCredentialReference.fromAuthenticatedClaims(admin, jwt.parse(adminToken));
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        mybatisSession.clearCache();
        var conversation = conversations.create(admin, credential);
        var draftView = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_CREATE",
                Map.of("realName", "Cancel Draft Staff", "role", "TEACHER", "status", "ACTIVE"));
        UUID draftId = UUID.fromString(draftView.get("draftId").toString());
        writeDrafts.completeDetails(admin, credential, draftId,
                Map.of("businessNo", "CANCEL-9001", "username", "canceldraft9001",
                        "email", "cancel.draft@example.edu", "phone", "15500000123"));
        var confirmation = writeDrafts.confirm(admin, credential, draftId, "AdminPass!234");
        String confirmationToken = confirmation.get("confirmationToken").toString();

        mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/cancel", draftId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.cancelled").value(true))
                .andExpect(jsonPath("$.data.state").value("CANCELLED"));

        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class,
                draftId.toString())).isEqualTo("CANCELLED");
        assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=? ORDER BY created_at DESC LIMIT 1",
                String.class, draftId.toString())).isEqualTo("INVALIDATED");
        mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/execute", draftId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationToken\":\"" + confirmationToken
                                + "\",\"requestId\":\"cancel-execute-blocked\"}"))
                .andExpect(status().is4xxClientError());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE username='canceldraft9001'",
                Integer.class)).isZero();
    }

    @Test
    void staffAccountDraftsRejectDuplicateEmailAndPhoneWithoutMutation() {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        db.update("UPDATE iam_account SET email='teacher-owner@example.edu',phone='15500000001' WHERE id=2");
        db.update("UPDATE iam_account SET email='counselor-owner@example.edu',phone='15500000002' WHERE id=3");
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin,
                jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);
        int accountCount = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);

        assertStaffAccountCreateContactConflict(credential, conversation.id(), "STAFF-EMAIL-DUP", "staff-email-dup",
                "teacher-owner@example.edu", "15500000011", "EMAIL_TAKEN", "staff-email-dup-once");
        assertStaffAccountCreateContactConflict(credential, conversation.id(), "STAFF-PHONE-DUP", "staff-phone-dup",
                "staff-phone-dup@example.edu", "15500000002", "PHONE_TAKEN", "staff-phone-dup-once");

        assertStaffAccountUpdateContactConflict(credential, conversation.id(), "counselor-owner@example.edu",
                "15500000021", "EMAIL_TAKEN", "staff-email-update-dup-once");
        assertStaffAccountUpdateContactConflict(credential, conversation.id(), "updated-teacher@example.edu",
                "15500000002", "PHONE_TAKEN", "staff-phone-update-dup-once");

        assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class)).isEqualTo(accountCount);
        assertThat(db.queryForObject("SELECT CONCAT(email,'|',phone) FROM iam_account WHERE id=2", String.class))
                .isEqualTo("teacher-owner@example.edu|15500000001");
        assertThat(db.queryForObject("SELECT CONCAT(email,'|',phone) FROM iam_account WHERE id=3", String.class))
                .isEqualTo("counselor-owner@example.edu|15500000002");
    }

    @Test
    void staffAccountDraftRejectsOccupiedBusinessNumberAndUsernameWithoutPartialInsert() {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin,
                jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);
        int accountCount = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);

        assertStaffAccountCreateIdentifierConflict(credential, conversation.id(), "synthetic-t", "unique-new-username",
                "ai-business-no-occupied");
        assertStaffAccountCreateIdentifierConflict(credential, conversation.id(), "unique-new-business", "synthetic-teacher",
                "ai-username-occupied");

        assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class)).isEqualTo(accountCount);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no IN ('occupied-business-no','unique-new-business') "
                + "OR username IN ('unique-new-username','occupied-username')", Integer.class)).isZero();
    }

    private void assertStaffAccountCreateIdentifierConflict(AiCredentialReference credential, UUID conversationId,
            String businessNo, String username, String requestId) {
        Map<String, Object> draft = writeDrafts.prepare(admin, credential, conversationId, "ACCOUNT_CREATE",
                Map.of("realName", "Synthetic Duplicate Staff", "role", "TEACHER", "status", "ACTIVE"));
        UUID draftId = UUID.fromString(draft.get("draftId").toString());
        writeDrafts.completeDetails(admin, credential, draftId,
                Map.of("businessNo", businessNo, "username", username,
                        "email", requestId + "@example.edu", "phone", "15500000041"));
        var confirmation = writeDrafts.confirm(admin, credential, draftId, "AdminPass!234");
        ApiException conflict = assertThrows(ApiException.class, () -> writeDrafts.execute(admin, credential, draftId,
                confirmation.get("confirmationToken").toString(), requestId, "IdentifierRace!234"));
        assertThat(conflict.code()).isEqualTo("LOGIN_IDENTIFIER_TAKEN");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE username=? OR business_no=?",
                Integer.class, username, businessNo)).isEqualTo(1);
        assertAdministrativeDraftInvalidated(draftId);
    }

    @Test
    void concurrentStaffAccountDraftsCannotClaimTheSameEmail() throws Exception {
        assertConcurrentStaffAccountContactClaim("email", "same-race@example.edu", "EMAIL_TAKEN",
                "RACE-EMAIL-A", "race-email-a", "same-race@example.edu", "15500000031",
                "RACE-EMAIL-B", "race-email-b", "same-race@example.edu", "15500000032");
    }

    @Test
    void concurrentStaffAccountDraftsCannotClaimTheSamePhone() throws Exception {
        assertConcurrentStaffAccountContactClaim("phone", "15500000033", "PHONE_TAKEN",
                "RACE-PHONE-A", "race-phone-a", "phone-a@example.edu", "15500000033",
                "RACE-PHONE-B", "race-phone-b", "phone-b@example.edu", "15500000033");
    }

    @Test
    void concurrentStaffAccountUpdatesCannotClaimTheSameEmail() throws Exception {
        assertConcurrentStaffAccountUpdateContactClaim("email", "same-update@example.edu", "EMAIL_TAKEN",
                "same-update@example.edu", "15500000141", "same-update@example.edu", "15500000142");
    }

    @Test
    void concurrentStaffAccountUpdatesCannotClaimTheSamePhone() throws Exception {
        assertConcurrentStaffAccountUpdateContactClaim("phone", "15500000143", "PHONE_TAKEN",
                "update-phone-a@example.edu", "15500000143", "update-phone-b@example.edu", "15500000143");
    }

    @Test
    void concurrentAccountUpdateDraftsOnDifferentFieldsNeverLoseAnUpdate() throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        long initialAuthVersion = db.queryForObject("SELECT auth_version FROM iam_account WHERE id=2", Long.class);
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin,
                jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);
        Map<String, Object> profileDraft = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_UPDATE",
                Map.of("accountId", "2", "role", "TEACHER",
                        "fields", Map.of("realName", "Concurrent AI Profile Name")));
        UUID profileDraftId = UUID.fromString(profileDraft.get("draftId").toString());
        String profileConfirmation = writeDrafts.confirm(admin, credential, profileDraftId, "AdminPass!234")
                .get("confirmationToken").toString();

        Map<String, Object> statusDraft = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_UPDATE",
                Map.of("accountId", "2", "role", "TEACHER", "fields", Map.of("status", "DISABLED")));
        UUID statusDraftId = UUID.fromString(statusDraft.get("draftId").toString());
        String statusConfirmation = writeDrafts.confirm(admin, credential, statusDraftId, "AdminPass!234")
                .get("confirmationToken").toString();

        TestTransaction.flagForCommit();
        TestTransaction.end();
        boolean committedFixtureNeedsCleanup = true;
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<String> profileResult = null;
        Future<String> statusResult = null;
        try {
            profileResult = pool.submit(() -> executeAccountFieldUpdateAtBarrier(ready, start, credential,
                    profileDraftId, profileConfirmation, "different-account-field-profile"));
            statusResult = pool.submit(() -> executeAccountFieldUpdateAtBarrier(ready, start, credential,
                    statusDraftId, statusConfirmation, "different-account-field-status"));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            String profileOutcome = profileResult.get(20, TimeUnit.SECONDS);
            String statusOutcome = statusResult.get(20, TimeUnit.SECONDS);
            assertThat(List.of(profileOutcome, statusOutcome)).contains("SUCCESS")
                    .allMatch(outcome -> List.of("SUCCESS", "AI_WRITE_DRAFT_STALE").contains(outcome));

            Map<String, Object> account = db.queryForMap("SELECT real_name,status,auth_version FROM iam_account WHERE id=2");
            if ("SUCCESS".equals(profileOutcome) && "SUCCESS".equals(statusOutcome)) {
                assertThat(account).containsEntry("real_name", "Concurrent AI Profile Name")
                        .containsEntry("status", "DISABLED").containsEntry("auth_version", initialAuthVersion + 1);
            } else if ("SUCCESS".equals(profileOutcome)) {
                assertThat(statusOutcome).isEqualTo("AI_WRITE_DRAFT_STALE");
                assertThat(account).containsEntry("real_name", "Concurrent AI Profile Name")
                        .containsEntry("status", "ACTIVE").containsEntry("auth_version", initialAuthVersion);
            } else {
                assertThat(profileOutcome).isEqualTo("AI_WRITE_DRAFT_STALE");
                assertThat(statusOutcome).isEqualTo("SUCCESS");
                assertThat(account).containsEntry("real_name", "Teacher")
                        .containsEntry("status", "DISABLED").containsEntry("auth_version", initialAuthVersion + 1);
            }

            assertAccountDraftTerminalState(profileDraftId, profileOutcome);
            assertAccountDraftTerminalState(statusDraftId, statusOutcome);
            cleanupCommittedConcurrencyFixture();
            committedFixtureNeedsCleanup = false;
        } finally {
            start.countDown();
            if (profileResult != null && !profileResult.isDone()) profileResult.cancel(true);
            if (statusResult != null && !statusResult.isDone()) statusResult.cancel(true);
            pool.shutdownNow();
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            if (committedFixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
        }
    }

    @Test
    void concurrentSameFieldAccountUpdatesInvalidateTheLosingPreview() throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin,
                jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);
        Map<String, Object> first = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_UPDATE",
                Map.of("accountId", "2", "role", "TEACHER", "fields", Map.of("realName", "Same Field Winner A")));
        UUID firstDraftId = UUID.fromString(first.get("draftId").toString());
        String firstToken = writeDrafts.confirm(admin, credential, firstDraftId, "AdminPass!234")
                .get("confirmationToken").toString();
        Map<String, Object> second = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_UPDATE",
                Map.of("accountId", "2", "role", "TEACHER", "fields", Map.of("realName", "Same Field Winner B")));
        UUID secondDraftId = UUID.fromString(second.get("draftId").toString());
        String secondToken = writeDrafts.confirm(admin, credential, secondDraftId, "AdminPass!234")
                .get("confirmationToken").toString();
        TestTransaction.flagForCommit();
        TestTransaction.end();

        String trigger = "stage2_pause_same_field_account_update";
        db.execute("CREATE TRIGGER " + trigger + " BEFORE UPDATE ON iam_account FOR EACH ROW "
                + "BEGIN IF OLD.id=2 AND NOT (NEW.real_name <=> OLD.real_name) THEN DO SLEEP(3); END IF; END");
        boolean fixtureNeedsCleanup = true;
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<String> firstResult = null;
        Future<String> secondResult = null;
        try {
            firstResult = pool.submit(() -> executeAccountFieldUpdateAtBarrier(ready, start, credential,
                    firstDraftId, firstToken, "same-account-field-race-a"));
            secondResult = pool.submit(() -> executeAccountFieldUpdateAtBarrier(ready, start, credential,
                    secondDraftId, secondToken, "same-account-field-race-b"));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            awaitConfirmationLockWaiters(1, Duration.ofSeconds(10));
            String firstOutcome = firstResult.get(20, TimeUnit.SECONDS);
            String secondOutcome = secondResult.get(20, TimeUnit.SECONDS);
            assertThat(List.of(firstOutcome, secondOutcome))
                    .containsExactlyInAnyOrder("SUCCESS", "AI_WRITE_DRAFT_STALE");

            String winningName = db.queryForObject("SELECT real_name FROM iam_account WHERE id=2", String.class);
            assertThat(List.of("Same Field Winner A", "Same Field Winner B")).contains(winningName);
            assertAccountDraftTerminalState(firstDraftId, firstOutcome);
            assertAccountDraftTerminalState(secondDraftId, secondOutcome);
            cleanupCommittedConcurrencyFixture();
            fixtureNeedsCleanup = false;
        } finally {
            start.countDown();
            if (firstResult != null && !firstResult.isDone()) firstResult.cancel(true);
            if (secondResult != null && !secondResult.isDone()) secondResult.cancel(true);
            pool.shutdownNow();
            try {
                db.execute("DROP TRIGGER IF EXISTS " + trigger);
            } finally {
                if (TestTransaction.isActive()) {
                    TestTransaction.flagForRollback();
                    TestTransaction.end();
                }
                if (fixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
            }
        }
    }

    private String executeAccountFieldUpdateAtBarrier(CountDownLatch ready, CountDownLatch start,
            AiCredentialReference credential, UUID draftId, String confirmationToken, String requestId) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("account field race did not start");
        try {
            writeDrafts.execute(admin, credential, draftId, confirmationToken, requestId);
            return "SUCCESS";
        } catch (ApiException rejected) {
            return rejected.code();
        }
    }

    private void assertAccountDraftTerminalState(UUID draftId, String outcome) {
        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId.toString()))
                .isEqualTo("SUCCESS".equals(outcome) ? "EXECUTED" : "INVALIDATED");
        assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class, draftId.toString()))
                .isEqualTo("SUCCESS".equals(outcome) ? "CONSUMED" : "INVALIDATED");
    }

    private void assertConcurrentStaffAccountUpdateContactClaim(String uniqueField, String uniqueValue, String conflictCode,
            String firstEmail, String firstPhone, String secondEmail, String secondPhone) throws Exception {
        if (!List.of("email", "phone").contains(uniqueField)) throw new IllegalArgumentException("Unsupported contact field");
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin,
                jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);
        Map<String, Object> first = prepareStaffAccountUpdateDraft(credential, conversation.id(), 2, "TEACHER",
                "Requested Teacher A", firstEmail, firstPhone);
        Map<String, Object> second = prepareStaffAccountUpdateDraft(credential, conversation.id(), 3, "COUNSELOR",
                "Requested Counselor B", secondEmail, secondPhone);
        UUID firstDraftId = UUID.fromString(first.get("draftId").toString());
        UUID secondDraftId = UUID.fromString(second.get("draftId").toString());
        String firstToken = writeDrafts.confirm(admin, credential, firstDraftId, "AdminPass!234")
                .get("confirmationToken").toString();
        String secondToken = writeDrafts.confirm(admin, credential, secondDraftId, "AdminPass!234")
                .get("confirmationToken").toString();
        TestTransaction.flagForCommit();
        TestTransaction.end();

        boolean committedFixtureNeedsCleanup = true;
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<String> firstResult = null;
        Future<String> secondResult = null;
        try {
            firstResult = pool.submit(() -> executeStaffUpdateAtBarrier(ready, start, credential, firstDraftId,
                    firstToken, "account-update-email-a"));
            secondResult = pool.submit(() -> executeStaffUpdateAtBarrier(ready, start, credential, secondDraftId,
                    secondToken, "account-update-email-b"));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            String firstOutcome = firstResult.get(20, TimeUnit.SECONDS);
            String secondOutcome = secondResult.get(20, TimeUnit.SECONDS);
            List<String> results = List.of(firstOutcome, secondOutcome);
            assertThat(results).containsExactlyInAnyOrder("SUCCESS", conflictCode);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE " + uniqueField + "=?",
                    Integer.class, uniqueValue)).isEqualTo(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE id=2 AND real_name='Requested Teacher A' "
                    + "AND email=? AND phone=? OR id=3 AND real_name='Requested Counselor B' AND email=? AND phone=?",
                    Integer.class, firstEmail, firstPhone, secondEmail, secondPhone)).isEqualTo(1);
            assertThat(db.queryForMap("SELECT real_name,email,phone FROM iam_account WHERE "
                    + ("SUCCESS".equals(firstOutcome) ? "id=2" : "id=3")))
                    .containsEntry("real_name", "SUCCESS".equals(firstOutcome) ? "Requested Teacher A" : "Requested Counselor B")
                    .containsEntry("email", "SUCCESS".equals(firstOutcome) ? firstEmail : secondEmail)
                    .containsEntry("phone", "SUCCESS".equals(firstOutcome) ? firstPhone : secondPhone);
            assertThat(db.queryForMap("SELECT real_name,email,phone FROM iam_account WHERE "
                    + ("SUCCESS".equals(firstOutcome) ? "id=3" : "id=2")))
                    .containsEntry("real_name", "SUCCESS".equals(firstOutcome) ? "Counselor" : "Teacher")
                    .containsEntry("email", null).containsEntry("phone", null);
            String firstDraftState = db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class,
                    firstDraftId.toString());
            String secondDraftState = db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class,
                    secondDraftId.toString());
            assertThat(firstDraftState).as("first request %s with outcome %s, second outcome %s",
                    firstDraftId, firstOutcome, secondOutcome)
                    .isEqualTo("SUCCESS".equals(firstOutcome) ? "EXECUTED" : "INVALIDATED");
            assertThat(secondDraftState).as("second request %s with outcome %s, first outcome %s",
                    secondDraftId, secondOutcome, firstOutcome)
                    .isEqualTo("SUCCESS".equals(secondOutcome) ? "EXECUTED" : "INVALIDATED");
            String firstConfirmationState = db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class,
                    firstDraftId.toString());
            String secondConfirmationState = db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class,
                    secondDraftId.toString());
            assertThat(firstConfirmationState).isEqualTo("SUCCESS".equals(firstOutcome) ? "CONSUMED" : "INVALIDATED");
            assertThat(secondConfirmationState).isEqualTo("SUCCESS".equals(secondOutcome) ? "CONSUMED" : "INVALIDATED");

            cleanupCommittedConcurrencyFixture();
            committedFixtureNeedsCleanup = false;
        } finally {
            start.countDown();
            if (firstResult != null && !firstResult.isDone()) firstResult.cancel(true);
            if (secondResult != null && !secondResult.isDone()) secondResult.cancel(true);
            pool.shutdownNow();
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            if (committedFixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
        }
    }

    private Map<String, Object> prepareStaffAccountUpdateDraft(AiCredentialReference credential, UUID conversationId,
            long accountId, String role, String realName, String email, String phone) {
        Map<String, Object> draft = writeDrafts.prepare(admin, credential, conversationId, "ACCOUNT_UPDATE",
                Map.of("accountId", Long.toString(accountId), "role", role,
                        "fields", Map.of("realName", realName)));
        return writeDrafts.completeDetails(admin, credential, UUID.fromString(draft.get("draftId").toString()),
                Map.of("email", email, "phone", phone));
    }

    private String executeStaffUpdateAtBarrier(CountDownLatch ready, CountDownLatch start,
            AiCredentialReference credential, UUID draftId, String confirmationToken, String requestId) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("account update race did not start");
        try {
            writeDrafts.execute(admin, credential, draftId, confirmationToken, requestId);
            return "SUCCESS";
        } catch (ApiException rejected) {
            return rejected.code();
        }
    }

    private void assertConcurrentStaffAccountContactClaim(String uniqueField, String uniqueValue, String conflictCode,
            String firstBusinessNo, String firstUsername, String firstEmail, String firstPhone,
            String secondBusinessNo, String secondUsername, String secondEmail, String secondPhone) throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin,
                jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);
        Map<String, Object> first = prepareStaffCreateDraft(credential, conversation.id(), firstBusinessNo,
                firstUsername, firstEmail, firstPhone);
        Map<String, Object> second = prepareStaffCreateDraft(credential, conversation.id(), secondBusinessNo,
                secondUsername, secondEmail, secondPhone);
        UUID firstDraftId = UUID.fromString(first.get("draftId").toString());
        UUID secondDraftId = UUID.fromString(second.get("draftId").toString());
        String firstToken = writeDrafts.confirm(admin, credential, firstDraftId, "AdminPass!234")
                .get("confirmationToken").toString();
        String secondToken = writeDrafts.confirm(admin, credential, secondDraftId, "AdminPass!234")
                .get("confirmationToken").toString();
        TestTransaction.flagForCommit();
        TestTransaction.end();

        boolean committedFixtureNeedsCleanup = true;
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<String> firstResult = null;
        Future<String> secondResult = null;
        try {
            firstResult = pool.submit(() -> executeStaffCreateAtBarrier(ready, start, credential, firstDraftId,
                    firstToken, "race-email-request-a"));
            secondResult = pool.submit(() -> executeStaffCreateAtBarrier(ready, start, credential, secondDraftId,
                    secondToken, "race-email-request-b"));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<String> results = List.of(firstResult.get(20, TimeUnit.SECONDS), secondResult.get(20, TimeUnit.SECONDS));
            assertThat(results).containsExactlyInAnyOrder("SUCCESS", conflictCode);
            assertThat(List.of("email", "phone")).contains(uniqueField);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE " + uniqueField + "=?",
                    Integer.class, uniqueValue)).isEqualTo(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE username IN (?,?)",
                    Integer.class, firstUsername, secondUsername)).isEqualTo(1);
            List<String> draftStates = db.queryForList("SELECT state FROM ai_write_draft WHERE id IN (?,?) ORDER BY id",
                    String.class, firstDraftId.toString(), secondDraftId.toString());
            assertThat(draftStates).containsExactlyInAnyOrder("EXECUTED", "INVALIDATED");
            List<String> confirmationStates = db.queryForList("SELECT state FROM ai_confirmation WHERE draft_id IN (?,?) ORDER BY draft_id",
                    String.class, firstDraftId.toString(), secondDraftId.toString());
            assertThat(confirmationStates).containsExactlyInAnyOrder("CONSUMED", "INVALIDATED");

            cleanupCommittedConcurrencyFixture();
            committedFixtureNeedsCleanup = false;
        } finally {
            start.countDown();
            if (firstResult != null && !firstResult.isDone()) firstResult.cancel(true);
            if (secondResult != null && !secondResult.isDone()) secondResult.cancel(true);
            pool.shutdownNow();
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            if (committedFixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
        }
    }

    private Map<String, Object> prepareStaffCreateDraft(AiCredentialReference credential, UUID conversationId,
            String businessNo, String username, String email, String phone) {
        Map<String, Object> draft = writeDrafts.prepare(admin, credential, conversationId, "ACCOUNT_CREATE",
                Map.of("realName", "Synthetic Race Staff", "role", "TEACHER", "status", "ACTIVE"));
        return writeDrafts.completeDetails(admin, credential, UUID.fromString(draft.get("draftId").toString()),
                Map.of("businessNo", businessNo, "username", username, "email", email, "phone", phone));
    }

    private String executeStaffCreateAtBarrier(CountDownLatch ready, CountDownLatch start,
            AiCredentialReference credential, UUID draftId, String confirmationToken, String requestId) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("account draft race did not start");
        try {
            writeDrafts.execute(admin, credential, draftId, confirmationToken, requestId, "StaffRace!234");
            return "SUCCESS";
        } catch (ApiException rejected) {
            return rejected.code();
        }
    }

    private void assertStaffAccountCreateContactConflict(AiCredentialReference credential, UUID conversationId,
            String businessNo, String username, String email, String phone, String expectedCode, String requestId) {
        Map<String, Object> preview = writeDrafts.prepare(admin, credential, conversationId, "ACCOUNT_CREATE",
                Map.of("realName", "Synthetic Conflict Staff", "role", "TEACHER", "status", "ACTIVE"));
        UUID draftId = UUID.fromString(preview.get("draftId").toString());
        writeDrafts.completeDetails(admin, credential, draftId,
                Map.of("businessNo", businessNo, "username", username, "email", email, "phone", phone));
        var confirmation = writeDrafts.confirm(admin, credential, draftId, "AdminPass!234");
        ApiException conflict = assertThrows(ApiException.class, () -> writeDrafts.execute(admin, credential, draftId,
                confirmation.get("confirmationToken").toString(), requestId, "Synthetic-Temp!234"));
        assertThat(conflict.code()).isEqualTo(expectedCode);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE username=? OR business_no=?",
                Integer.class, username, businessNo)).isZero();
        assertAdministrativeDraftInvalidated(draftId);
    }

    private void assertStaffAccountUpdateContactConflict(AiCredentialReference credential, UUID conversationId,
            String email, String phone, String expectedCode, String requestId) {
        Map<String, Object> preview = writeDrafts.prepare(admin, credential, conversationId, "ACCOUNT_UPDATE",
                Map.of("accountId", "2", "role", "TEACHER", "fields", Map.of("realName", "Requested Teacher Update")));
        UUID draftId = UUID.fromString(preview.get("draftId").toString());
        writeDrafts.completeDetails(admin, credential, draftId, Map.of("email", email, "phone", phone));
        var confirmation = writeDrafts.confirm(admin, credential, draftId, "AdminPass!234");
        ApiException conflict = assertThrows(ApiException.class, () -> writeDrafts.execute(admin, credential, draftId,
                confirmation.get("confirmationToken").toString(), requestId));
        assertThat(conflict.code()).isEqualTo(expectedCode);
        assertAdministrativeDraftInvalidated(draftId);
    }

    @Test
    void staffAccountProfileStatusAndLogicalDeleteUseExistingAccountGuards() throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin, jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);
        String teacherBearerBeforeDisable = jwt.issue(identity.currentUser(2));
        long originalVersion = db.queryForObject("SELECT auth_version FROM iam_account WHERE id=2", Long.class);
        Map<String, Object> update = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_UPDATE",
                Map.of("accountId", "2", "role", "TEACHER", "fields", Map.of("realName", "Changed Teacher", "status", "DISABLED")));
        UUID updateId = UUID.fromString(update.get("draftId").toString());
        writeDrafts.completeDetails(admin, credential, updateId, Map.of("email", "teacher@example.edu", "phone", "15500000000"));
        var updateConfirmation = writeDrafts.confirm(admin, credential, updateId, "AdminPass!234");
        writeDrafts.execute(admin, credential, updateId, updateConfirmation.get("confirmationToken").toString(), "account-update-once");
        assertThat(db.queryForMap("SELECT real_name,email,phone,status,auth_version FROM iam_account WHERE id=2"))
                .containsEntry("real_name", "Changed Teacher").containsEntry("email", "teacher@example.edu")
                .containsEntry("phone", "15500000000").containsEntry("status", "DISABLED")
                .containsEntry("auth_version", originalVersion + 1);
        mvc.perform(get("/api/v1/me/profile").header("Authorization", "Bearer " + teacherBearerBeforeDisable))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        int draftsBeforeInvalidAccountDelete = db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class);
        ApiException missingStaffTarget = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "ACCOUNT_DELETE", Map.of("accountId", "999999", "role", "TEACHER")));
        ApiException forbiddenStudentTarget = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "ACCOUNT_DELETE", Map.of("accountId", "4", "role", "TEACHER")));
        assertThat(missingStaffTarget.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(forbiddenStudentTarget.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(missingStaffTarget.getMessage()).isEqualTo(forbiddenStudentTarget.getMessage());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class)).isEqualTo(draftsBeforeInvalidAccountDelete);
        assertThat(db.queryForObject("SELECT deleted_at IS NULL FROM iam_account WHERE id=4", Boolean.class)).isTrue();

        ApiException missingStaffUpdate = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "ACCOUNT_UPDATE", Map.of("accountId", "999999", "role", "TEACHER",
                        "fields", Map.of("realName", "Should Not Apply"))));
        ApiException forbiddenStudentUpdate = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "ACCOUNT_UPDATE", Map.of("accountId", "4", "role", "TEACHER",
                        "fields", Map.of("realName", "Should Not Apply"))));
        assertThat(missingStaffUpdate.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(forbiddenStudentUpdate.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(missingStaffUpdate.getMessage()).isEqualTo(forbiddenStudentUpdate.getMessage());

        ApiException missingClassGrantAccount = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "CLASS_SCOPE_REPLACE", Map.of("accountId", "999999", "role", "TEACHER", "classIds", List.of())));
        ApiException forbiddenStudentClassGrant = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "CLASS_SCOPE_REPLACE", Map.of("accountId", "4", "role", "TEACHER", "classIds", List.of())));
        assertThat(missingClassGrantAccount.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(forbiddenStudentClassGrant.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(missingClassGrantAccount.getMessage()).isEqualTo(forbiddenStudentClassGrant.getMessage());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class)).isEqualTo(draftsBeforeInvalidAccountDelete);
        assertThat(db.queryForObject("SELECT CONCAT(real_name,'|',role,'|',status) FROM iam_account WHERE id=2", String.class))
                .isEqualTo("Changed Teacher|TEACHER|DISABLED");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=2", Integer.class)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT deleted_at IS NULL FROM iam_account WHERE id=4", Boolean.class)).isTrue();

        Map<String, Object> teacherDeletion = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_DELETE",
                Map.of("accountId", "2", "role", "TEACHER"));
        assertThat(teacherDeletion.get("removedClassGrants")).isEqualTo(List.of("Visible"));
        assertThat(teacherDeletion.get("removedCourseGrants")).isEqualTo(List.of("Granted course"));
        UUID teacherDeleteId = UUID.fromString(teacherDeletion.get("draftId").toString());
        var teacherDeleteConfirmation = writeDrafts.confirm(admin, credential, teacherDeleteId, "AdminPass!234");
        writeDrafts.execute(admin, credential, teacherDeleteId,
                teacherDeleteConfirmation.get("confirmationToken").toString(), "teacher-account-delete-once");
        assertThat(db.queryForObject("SELECT deleted_at IS NOT NULL FROM iam_account WHERE id=2", Boolean.class)).isTrue();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=2", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=2", Integer.class)).isZero();

        Map<String, Object> deletion = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_DELETE",
                Map.of("accountId", "3", "role", "COUNSELOR"));
        assertThat(deletion.get("removedClassGrants")).isEqualTo(List.of("Visible"));
        UUID deleteId = UUID.fromString(deletion.get("draftId").toString());
        var deleteConfirmation = writeDrafts.confirm(admin, credential, deleteId, "AdminPass!234");
        writeDrafts.execute(admin, credential, deleteId, deleteConfirmation.get("confirmationToken").toString(), "account-delete-once");
        assertThat(db.queryForObject("SELECT deleted_at IS NOT NULL FROM iam_account WHERE id=3", Boolean.class)).isTrue();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=3", Integer.class)).isZero();
    }

    @Test
    void staffAuthorizationReplacementShowsFullSetAndExecutesAtomically() {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin, jwt.parse(jwt.issue(admin)));
        var conversation = conversations.create(admin, credential);
        int draftsBeforeInvalidTarget = db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class);
        int visibleClassGrantsBefore = db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=2", Integer.class);
        ApiException missingClass = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "CLASS_SCOPE_REPLACE", Map.of("accountId", "2", "role", "TEACHER", "classIds", List.of("999999"))));
        assertThat(missingClass.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class)).isEqualTo(draftsBeforeInvalidTarget);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=2", Integer.class))
                .isEqualTo(visibleClassGrantsBefore);

        Map<String, Object> classDraft = writeDrafts.prepare(admin, credential, conversation.id(), "CLASS_SCOPE_REPLACE",
                Map.of("accountId", "2", "role", "TEACHER", "classIds", List.of("12", "12")));
        assertThat(classDraft.get("before").toString()).contains("Visible");
        assertThat(classDraft.get("after").toString()).contains("Hidden");
        assertThat((Map<String, Object>) classDraft.get("after")).containsEntry("grants", List.of("Hidden"));
        UUID classDraftId = UUID.fromString(classDraft.get("draftId").toString());
        var classConfirmation = writeDrafts.confirm(admin, credential, classDraftId, "AdminPass!234");
        writeDrafts.execute(admin, credential, classDraftId, classConfirmation.get("confirmationToken").toString(), "scope-class-once");
        assertThat(db.queryForList("SELECT CAST(class_id AS CHAR) FROM staff_class_scope WHERE staff_account_id=2", String.class))
                .containsExactly("12");

        Map<String, Object> courseDraft = writeDrafts.prepare(admin, credential, conversation.id(), "COURSE_SCOPE_REPLACE",
                Map.of("accountId", "2", "role", "TEACHER", "courseIds", List.of("22")));
        UUID courseDraftId = UUID.fromString(courseDraft.get("draftId").toString());
        var courseConfirmation = writeDrafts.confirm(admin, credential, courseDraftId, "AdminPass!234");
        writeDrafts.execute(admin, credential, courseDraftId, courseConfirmation.get("confirmationToken").toString(), "scope-course-once");
        assertThat(db.queryForList("SELECT CAST(course_id AS CHAR) FROM teacher_course_scope WHERE teacher_account_id=2", String.class))
                .containsExactly("22");

        Map<String, Object> clearCourseDraft = writeDrafts.prepare(admin, credential, conversation.id(), "COURSE_SCOPE_REPLACE",
                Map.of("accountId", "2", "role", "TEACHER", "courseIds", List.of()));
        assertThat((Map<String, Object>) clearCourseDraft.get("after")).containsEntry("grants", List.of());
        UUID clearCourseDraftId = UUID.fromString(clearCourseDraft.get("draftId").toString());
        var clearCourseConfirmation = writeDrafts.confirm(admin, credential, clearCourseDraftId, "AdminPass!234");
        writeDrafts.execute(admin, credential, clearCourseDraftId,
                clearCourseConfirmation.get("confirmationToken").toString(), "scope-course-clear-once");
        assertThat(db.queryForList("SELECT course_id FROM teacher_course_scope WHERE teacher_account_id=2", Long.class))
                .isEmpty();

        int draftsBeforeMissingCourse = db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class);
        ApiException missingCourse = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "COURSE_SCOPE_REPLACE", Map.of("accountId", "2", "role", "TEACHER",
                        "courseIds", List.of("999999"))));
        assertThat(missingCourse.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_write_draft", Integer.class)).isEqualTo(draftsBeforeMissingCourse);
        assertThat(db.queryForList("SELECT CAST(course_id AS CHAR) FROM teacher_course_scope WHERE teacher_account_id=2", String.class))
                .isEmpty();

        ApiException counselorCourseDenied = assertThrows(ApiException.class, () -> writeDrafts.prepare(admin, credential,
                conversation.id(), "COURSE_SCOPE_REPLACE", Map.of("accountId", "3", "role", "COUNSELOR", "courseIds", List.of("21"))));
        assertThat(counselorCourseDenied.code()).isEqualTo("INVALID_SCOPE");
    }

    @Test
    void administrativeDraftsRejectConcurrentProfileAccountAndGrantChanges() {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=1", passwordEncoder.encode("AdminPass!234"));
        String adminToken = jwt.issue(admin);
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(admin, jwt.parse(adminToken));
        var conversation = conversations.create(admin, credential);

        Map<String, Object> studentChange = writeDrafts.prepare(admin, credential, conversation.id(), "STUDENT_UPDATE",
                Map.of("studentId", "43", "fields", Map.of("fullName", "Requested Student Name", "major", "Math")));
        UUID studentDraftId = UUID.fromString(studentChange.get("draftId").toString());
        var studentConfirmation = writeDrafts.confirm(admin, credential, studentDraftId, "AdminPass!234");
        db.update("UPDATE student_profile SET full_name='Concurrent Student Name' WHERE id=43");
        ApiException studentConflict = assertThrows(ApiException.class, () -> writeDrafts.execute(admin, credential,
                studentDraftId, studentConfirmation.get("confirmationToken").toString(), "admin-student-race"));
        assertThat(studentConflict.code()).isEqualTo("AI_WRITE_DRAFT_STALE");
        assertThat(db.queryForObject("SELECT full_name FROM student_profile WHERE id=43", String.class))
                .isEqualTo("Concurrent Student Name");
        assertAdministrativeDraftInvalidated(studentDraftId);

        Map<String, Object> transferDraft = writeDrafts.prepare(admin, credential, conversation.id(), "STUDENT_UPDATE",
                Map.of("studentId", "43", "fields", Map.of("fullName", "Requested Before Transfer")));
        UUID transferDraftId = UUID.fromString(transferDraft.get("draftId").toString());
        var transferConfirmation = writeDrafts.confirm(admin, credential, transferDraftId, "AdminPass!234");
        studentAdmin.updateStudent(admin, 43, Map.of("classId", "12"));
        ApiException transferConflict = assertThrows(ApiException.class, () -> writeDrafts.execute(admin, credential,
                transferDraftId, transferConfirmation.get("confirmationToken").toString(), "admin-student-class-race"));
        assertThat(transferConflict.code()).isEqualTo("AI_WRITE_DRAFT_STALE");
        assertThat(db.queryForMap("SELECT class_id,full_name FROM student_profile WHERE id=43"))
                .containsEntry("class_id", 12L).containsEntry("full_name", "Concurrent Student Name");
        assertAdministrativeDraftInvalidated(transferDraftId);

        Map<String, Object> accountChange = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_UPDATE",
                Map.of("accountId", "2", "role", "TEACHER", "fields", Map.of("realName", "Requested Teacher Name")));
        UUID accountDraftId = UUID.fromString(accountChange.get("draftId").toString());
        var accountConfirmation = writeDrafts.confirm(admin, credential, accountDraftId, "AdminPass!234");
        db.update("UPDATE iam_account SET real_name='Concurrent Teacher Name',auth_version=auth_version+1 WHERE id=2");
        ApiException accountConflict = assertThrows(ApiException.class, () -> writeDrafts.execute(admin, credential,
                accountDraftId, accountConfirmation.get("confirmationToken").toString(), "admin-account-race"));
        assertThat(accountConflict.code()).isEqualTo("AI_WRITE_DRAFT_STALE");
        assertThat(db.queryForObject("SELECT real_name FROM iam_account WHERE id=2", String.class))
                .isEqualTo("Concurrent Teacher Name");
        assertAdministrativeDraftInvalidated(accountDraftId);

        Map<String, Object> profileDraft = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_UPDATE",
                Map.of("accountId", "2", "role", "TEACHER", "fields", Map.of("realName", "Requested Teacher Profile Name")));
        UUID profileDraftId = UUID.fromString(profileDraft.get("draftId").toString());
        var profileConfirmation = writeDrafts.confirm(admin, credential, profileDraftId, "AdminPass!234");
        identity.updateAdminAccountProfile(admin, 2, Map.of("realName", "Concurrent Teacher Profile Name"));
        ApiException profileConflict = assertThrows(ApiException.class, () -> writeDrafts.execute(admin, credential,
                profileDraftId, profileConfirmation.get("confirmationToken").toString(), "admin-account-profile-race"));
        assertThat(profileConflict.code()).isEqualTo("AI_WRITE_DRAFT_STALE");
        assertThat(db.queryForObject("SELECT real_name FROM iam_account WHERE id=2", String.class))
                .isEqualTo("Concurrent Teacher Profile Name");
        assertAdministrativeDraftInvalidated(profileDraftId);

        Map<String, Object> statusDraft = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_UPDATE",
                Map.of("accountId", "2", "role", "TEACHER", "fields", Map.of("realName", "Must Not Overwrite Status Change")));
        UUID statusDraftId = UUID.fromString(statusDraft.get("draftId").toString());
        var statusConfirmation = writeDrafts.confirm(admin, credential, statusDraftId, "AdminPass!234");
        identity.changeStatus(admin, 2, "DISABLED");
        ApiException statusConflict = assertThrows(ApiException.class, () -> writeDrafts.execute(admin, credential,
                statusDraftId, statusConfirmation.get("confirmationToken").toString(), "admin-account-status-race"));
        assertThat(statusConflict.code()).isEqualTo("AI_WRITE_DRAFT_STALE");
        assertThat(db.queryForMap("SELECT real_name,status,auth_version FROM iam_account WHERE id=2"))
                .containsEntry("real_name", "Concurrent Teacher Profile Name")
                .containsEntry("status", "DISABLED");
        assertAdministrativeDraftInvalidated(statusDraftId);

        Map<String, Object> grantChange = writeDrafts.prepare(admin, credential, conversation.id(), "CLASS_SCOPE_REPLACE",
                Map.of("accountId", "2", "role", "TEACHER", "classIds", List.of()));
        UUID grantDraftId = UUID.fromString(grantChange.get("draftId").toString());
        var grantConfirmation = writeDrafts.confirm(admin, credential, grantDraftId, "AdminPass!234");
        db.update("DELETE FROM staff_class_scope WHERE staff_account_id=2");
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(2,12)");
        ApiException grantConflict = assertThrows(ApiException.class, () -> writeDrafts.execute(admin, credential,
                grantDraftId, grantConfirmation.get("confirmationToken").toString(), "admin-grant-race"));
        assertThat(grantConflict.code()).isEqualTo("AI_WRITE_DRAFT_STALE");
        assertThat(db.queryForObject("SELECT class_id FROM staff_class_scope WHERE staff_account_id=2", Long.class))
                .isEqualTo(12L);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=2", Integer.class))
                .isEqualTo(1);
        assertAdministrativeDraftInvalidated(grantDraftId);

        Map<String, Object> roleChange = writeDrafts.prepare(admin, credential, conversation.id(), "ACCOUNT_UPDATE",
                Map.of("accountId", "2", "role", "TEACHER", "fields", Map.of("realName", "Stale Teacher Draft")));
        UUID roleDraftId = UUID.fromString(roleChange.get("draftId").toString());
        var roleConfirmation = writeDrafts.confirm(admin, credential, roleDraftId, "AdminPass!234");
        db.update("UPDATE iam_account SET role='COUNSELOR',auth_version=auth_version+1 WHERE id=2");
        ApiException roleConflict = assertThrows(ApiException.class, () -> writeDrafts.execute(admin, credential,
                roleDraftId, roleConfirmation.get("confirmationToken").toString(), "admin-role-race"));
        assertThat(roleConflict.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(db.queryForObject("SELECT role FROM iam_account WHERE id=2", String.class)).isEqualTo("COUNSELOR");
        assertThat(db.queryForObject("SELECT real_name FROM iam_account WHERE id=2", String.class))
                .isEqualTo("Concurrent Teacher Profile Name");
        assertAdministrativeDraftInvalidated(roleDraftId);
    }

    private void assertAdministrativeDraftInvalidated(UUID draftId) {
        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId.toString()))
                .isEqualTo("INVALIDATED");
        assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class, draftId.toString()))
                .isEqualTo("INVALIDATED");
    }

    @Test
    void passwordConfirmationFailuresKeepDraftUnconfirmedAndLockFurtherAttempts() {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=2", passwordEncoder.encode("TeacherPass!234"));
        String failureKey = "auth:sensitive:account:" + teacher.id() + ":failures";
        String lockKey = "auth:sensitive:account:" + teacher.id() + ":locked";
        redis.delete(List.of(failureKey, lockKey));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(teacher,
                jwt.parse(jwt.issue(teacher)));
        var conversation = conversations.create(teacher, credential);
        Map<String, Object> preview = writeDrafts.prepare(teacher, credential, conversation.id(), "GRADE_CREATE",
                Map.of("studentId", "43", "courseId", "21", "termId", "31", "score", "88", "assessmentType", "EXAM"));
        UUID draftId = UUID.fromString(preview.get("draftId").toString());
        int gradesBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        try {
            for (int attempt = 0; attempt < 3; attempt++) {
                ApiException failure = assertThrows(ApiException.class,
                        () -> writeDrafts.confirm(teacher, credential, draftId, "WrongConfirm!234"));
                assertThat(failure.code()).isEqualTo("CURRENT_PASSWORD_INVALID");
            }
            assertThat(redis.opsForValue().get(failureKey)).isEqualTo("3");
            assertThat(redis.hasKey(lockKey)).isTrue();

            ApiException locked = assertThrows(ApiException.class,
                    () -> writeDrafts.confirm(teacher, credential, draftId, "TeacherPass!234"));
            assertThat(locked.code()).isEqualTo("SENSITIVE_VERIFICATION_LOCKED");

            assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId.toString()))
                    .isEqualTo("PREPARED");
            assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_confirmation WHERE draft_id=?", Integer.class, draftId.toString()))
                    .isZero();
            assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class)).isEqualTo(gradesBefore);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class)).isEqualTo(summariesBefore);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class)).isEqualTo(rankingsBefore);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AI_WRITE_CONFIRM' "
                            + "AND outcome='FAILURE' AND error_code='CURRENT_PASSWORD_INVALID'", Integer.class, teacher.id()))
                    .isEqualTo(3);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AI_WRITE_CONFIRM' "
                            + "AND outcome='FAILURE' AND error_code='SENSITIVE_VERIFICATION_LOCKED'", Integer.class, teacher.id()))
                    .isEqualTo(1);
            String audit = db.queryForObject("SELECT GROUP_CONCAT(CONCAT_WS('|',actor_name,role,action,target_type,"
                            + "COALESCE(target_id,''),outcome,COALESCE(error_code,''),trace_id)) FROM audit_event "
                            + "WHERE actor_id=? AND action='AI_WRITE_CONFIRM'", String.class, teacher.id());
            assertThat(audit).doesNotContain("WrongConfirm!234").doesNotContain("TeacherPass!234");
        } finally {
            redis.delete(List.of(failureKey, lockKey));
        }
    }

    @Test
    void temporaryPasswordIsAcceptedOnlyForStaffAccountCreation() {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=2", passwordEncoder.encode("TeacherPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(teacher, jwt.parse(jwt.issue(teacher)));
        var conversation = conversations.create(teacher, credential);
        Map<String, Object> draft = writeDrafts.prepare(teacher, credential, conversation.id(), "GRADE_CREATE",
                Map.of("studentId", "43", "courseId", "21", "termId", "31", "score", "87", "assessmentType", "EXAM"));
        UUID draftId = UUID.fromString(draft.get("draftId").toString());
        var confirmation = writeDrafts.confirm(teacher, credential, draftId, "TeacherPass!234");
        ApiException failure = assertThrows(ApiException.class, () -> writeDrafts.execute(teacher, credential, draftId,
                confirmation.get("confirmationToken").toString(), "grade-extra-password", "ShouldNotBeAccepted!234"));
        assertThat(failure.code()).isEqualTo("AI_WRITE_INVALID_CONFIRMATION");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=43 AND course_id=21 AND term_id=31", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT password_hash FROM iam_account WHERE id=2", String.class))
                .isNotEqualTo("ShouldNotBeAccepted!234");
    }

    @Test
    void teacherGradeDraftUsesPasswordBoundConfirmationAndIdempotentExecution() throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=2", passwordEncoder.encode("TeacherPass!234"));
        String bearer = jwt.issue(teacher);
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(teacher, jwt.parse(bearer));
        var conversation = conversations.create(teacher, credential);

        Map<String, Object> preview = writeDrafts.prepare(teacher, credential, conversation.id(), "GRADE_CREATE",
                Map.of("studentId", "43", "courseId", "21", "termId", "31", "score", "88", "assessmentType", "EXAM"));
        assertThat(preview.get("state")).isEqualTo("PREPARED");
        assertThat(((Map<?, ?>) preview.get("targetAfter")).get("student"))
                .isEqualTo(Map.of("id", "43", "name", "No Grade Student"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=43 AND course_id=21 AND term_id=31", Integer.class)).isZero();

        UUID draftId = UUID.fromString(preview.get("draftId").toString());
        String confirmationToken = writeDrafts.confirm(teacher, credential, draftId, "TeacherPass!234")
                .get("confirmationToken").toString();
        String executeBody = "{\"confirmationToken\":\"" + confirmationToken
                + "\",\"requestId\":\"req-http-response-lost\"}";
        mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/execute", draftId)
                        .header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(executeBody))
                .andExpect(status().isOk());
        // The first HTTP response is intentionally discarded to model a client that did not receive it.
        Integer summaryRowsAfterFirstExecute = db.queryForObject(
                "SELECT COUNT(*) FROM student_term_summary WHERE student_id=43 AND term_id=31", Integer.class);
        Integer rankingRowsAfterFirstExecute = db.queryForObject(
                "SELECT COUNT(*) FROM class_term_ranking WHERE class_id=11 AND term_id=31", Integer.class);
        mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/execute", draftId)
                        .header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(executeBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(true));
        ApiException reused = assertThrows(ApiException.class, () ->
                writeDrafts.execute(teacher, credential, draftId, confirmationToken, "req-write-2"));
        assertThat(reused.code()).isEqualTo("AI_CONFIRMATION_CONSUMED");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=43 AND course_id=21 AND term_id=31", Integer.class)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=43 AND term_id=31", Integer.class))
                .isEqualTo(summaryRowsAfterFirstExecute);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE class_id=11 AND term_id=31", Integer.class))
                .isEqualTo(rankingRowsAfterFirstExecute);
        assertThat(db.queryForObject("SELECT token_hash FROM ai_confirmation WHERE draft_id=?", String.class, draftId.toString()))
                .isNotEqualTo(confirmationToken);
        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId.toString())).isEqualTo("EXECUTED");

        long gradeId = db.queryForObject("SELECT id FROM grade_record WHERE student_id=43 AND course_id=21 AND term_id=31", Long.class);
        Map<String, Object> updatePreview = writeDrafts.prepare(teacher, credential, conversation.id(), "GRADE_UPDATE",
                Map.of("gradeId", Long.toString(gradeId), "version", "0", "score", "91"));
        UUID updateDraftId = UUID.fromString(updatePreview.get("draftId").toString());
        String updateToken = writeDrafts.confirm(teacher, credential, updateDraftId, "TeacherPass!234")
                .get("confirmationToken").toString();
        writeDrafts.execute(teacher, credential, updateDraftId, updateToken, "req-write-update");
        assertThat(db.queryForObject("SELECT version FROM grade_record WHERE id=?", Integer.class, gradeId)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT score_value FROM grade_record WHERE id=?", java.math.BigDecimal.class, gradeId))
                .isEqualByComparingTo("91.00");

        Map<String, Object> deletePreview = writeDrafts.prepare(teacher, credential, conversation.id(), "GRADE_DELETE",
                Map.of("gradeId", Long.toString(gradeId), "version", "1"));
        UUID deleteDraftId = UUID.fromString(deletePreview.get("draftId").toString());
        String deleteToken = writeDrafts.confirm(teacher, credential, deleteDraftId, "TeacherPass!234")
                .get("confirmationToken").toString();
        writeDrafts.execute(teacher, credential, deleteDraftId, deleteToken, "req-write-delete");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE id=?", Integer.class, gradeId)).isZero();
    }

    @Test
    void realTcpResponseLossAfterGradeCommitReplaysTheOriginalHttpResultOnce() throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=2", passwordEncoder.encode("TeacherPass!234"));
        String bearer = jwt.issue(teacher);
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(teacher, jwt.parse(bearer));
        var conversation = conversations.create(teacher, credential);
        Map<String, Object> preview = writeDrafts.prepare(teacher, credential, conversation.id(), "GRADE_CREATE",
                Map.of("studentId", "43", "courseId", "21", "termId", "31", "score", "88", "assessmentType", "EXAM"));
        UUID draftId = UUID.fromString(preview.get("draftId").toString());
        String confirmationToken = writeDrafts.confirm(teacher, credential, draftId, "TeacherPass!234")
                .get("confirmationToken").toString();
        String body = "{\"confirmationToken\":\"" + confirmationToken
                + "\",\"requestId\":\"tcp-response-reset-grade\"}";

        TestTransaction.flagForCommit();
        TestTransaction.end();
        boolean fixtureNeedsCleanup = true;
        try (var proxy = new TcpResponseDropProxy(apiPort)) {
            URI uri = URI.create("http://127.0.0.1:" + proxy.port()
                    + "/api/v1/ai/assistant/write-drafts/" + draftId + "/execute");
            assertThatThrownBy(() -> rawJsonPost(uri, bearer, body)).isInstanceOf(IOException.class);
            assertThat(proxy.firstCommitted.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(proxy.requestCount.get()).isEqualTo(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=43 AND course_id=21 AND term_id=31", Integer.class)).isEqualTo(1);
            Integer summariesAfterFirstCommit = db.queryForObject(
                    "SELECT COUNT(*) FROM student_term_summary WHERE student_id=43 AND term_id=31", Integer.class);
            Integer rankingsAfterFirstCommit = db.queryForObject(
                    "SELECT COUNT(*) FROM class_term_ranking WHERE class_id=11 AND term_id=31", Integer.class);

            String replay = rawJsonPost(uri, bearer, body);
            assertThat(replay).startsWith("HTTP/1.1 200 ").contains("\"created\":true");
            assertThat(proxy.requestCount.get()).isEqualTo(2);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=43 AND course_id=21 AND term_id=31", Integer.class)).isEqualTo(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=43 AND term_id=31", Integer.class))
                    .isEqualTo(summariesAfterFirstCommit);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE class_id=11 AND term_id=31", Integer.class))
                    .isEqualTo(rankingsAfterFirstCommit);
            assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId.toString())).isEqualTo("EXECUTED");
            assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class, draftId.toString())).isEqualTo("CONSUMED");
            cleanupCommittedConcurrencyFixture();
            fixtureNeedsCleanup = false;
        } finally {
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            if (fixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
        }
    }

    @Test
    void concurrentSameRequestIdConfirmationExecutesBusinessWriteOnce() throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=2", passwordEncoder.encode("TeacherPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(teacher,
                jwt.parse(jwt.issue(teacher)));
        var conversation = conversations.create(teacher, credential);
        Map<String, Object> preview = writeDrafts.prepare(teacher, credential, conversation.id(), "GRADE_CREATE",
                Map.of("studentId", "43", "courseId", "21", "termId", "31", "score", "88", "assessmentType", "EXAM"));
        UUID draftId = UUID.fromString(preview.get("draftId").toString());
        String confirmationToken = writeDrafts.confirm(teacher, credential, draftId, "TeacherPass!234")
                .get("confirmationToken").toString();
        int gradeCountBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summaryCountBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingCountBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);

        // Publish the setup so worker transactions can see the draft, then hold the confirmation row
        // to force both executions to contend at the same database lock before either can consume it.
        TestTransaction.flagForCommit();
        TestTransaction.end();
        boolean committedFixtureNeedsCleanup = true;
        boolean confirmationLockHeld = false;
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Map<String, Object>> first = null;
        Future<Map<String, Object>> second = null;
        try {
            TestTransaction.start();
            db.queryForObject("SELECT id FROM ai_confirmation WHERE draft_id=? AND state='ACTIVE' FOR UPDATE",
                    String.class, draftId.toString());
            confirmationLockHeld = true;

            first = pool.submit(() -> executeAtBarrier(ready, start, credential, draftId, confirmationToken,
                    "req-concurrent-same"));
            second = pool.submit(() -> executeAtBarrier(ready, start, credential, draftId, confirmationToken,
                    "req-concurrent-same"));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            awaitConfirmationLockWaiters(2, Duration.ofSeconds(10));

            TestTransaction.flagForRollback();
            TestTransaction.end();
            confirmationLockHeld = false;

            Map<String, Object> firstResult = first.get(20, TimeUnit.SECONDS);
            Map<String, Object> secondResult = second.get(20, TimeUnit.SECONDS);
            assertThat(firstResult).isEqualTo(secondResult);
            assertThat(firstResult.get("created")).isEqualTo(true);

            TestTransaction.start();
            assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=43 AND course_id=21 AND term_id=31",
                    Integer.class)).isEqualTo(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class)).isEqualTo(gradeCountBefore + 1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class))
                    .isEqualTo(summaryCountBefore + 2);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class))
                    .isEqualTo(rankingCountBefore + 2);
            assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class,
                    draftId.toString())).isEqualTo("CONSUMED");
            assertThat(db.queryForObject("SELECT execution_request_id FROM ai_confirmation WHERE draft_id=?",
                    String.class, draftId.toString())).isEqualTo("req-concurrent-same");
            assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class,
                    draftId.toString())).isEqualTo("EXECUTED");
            assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AI_WRITE_EXECUTE' "
                            + "AND outcome='SUCCESS' AND target_id=?", Integer.class, teacher.id(), draftId.toString()))
                    .isEqualTo(2);

            cleanupCommittedConcurrencyFixture();
            committedFixtureNeedsCleanup = false;
        } finally {
            start.countDown();
            if (confirmationLockHeld && TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
                confirmationLockHeld = false;
            }
            awaitWorker(first);
            awaitWorker(second);
            pool.shutdownNow();
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            if (committedFixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
        }
    }

    @Test
    void concurrentDifferentRequestIdsCannotReuseConfirmation() throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=2", passwordEncoder.encode("TeacherPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(teacher,
                jwt.parse(jwt.issue(teacher)));
        var conversation = conversations.create(teacher, credential);
        Map<String, Object> preview = writeDrafts.prepare(teacher, credential, conversation.id(), "GRADE_CREATE",
                Map.of("studentId", "43", "courseId", "21", "termId", "31", "score", "88", "assessmentType", "EXAM"));
        UUID draftId = UUID.fromString(preview.get("draftId").toString());
        String confirmationToken = writeDrafts.confirm(teacher, credential, draftId, "TeacherPass!234")
                .get("confirmationToken").toString();
        int gradeCountBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summaryCountBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingCountBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);

        TestTransaction.flagForCommit();
        TestTransaction.end();
        boolean committedFixtureNeedsCleanup = true;
        boolean confirmationLockHeld = false;
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Map<String, Object>> first = null;
        Future<Map<String, Object>> second = null;
        try {
            TestTransaction.start();
            db.queryForObject("SELECT id FROM ai_confirmation WHERE draft_id=? AND state='ACTIVE' FOR UPDATE",
                    String.class, draftId.toString());
            confirmationLockHeld = true;

            first = pool.submit(() -> executeAtBarrier(ready, start, credential, draftId, confirmationToken,
                    "req-concurrent-distinct-a"));
            second = pool.submit(() -> executeAtBarrier(ready, start, credential, draftId, confirmationToken,
                    "req-concurrent-distinct-b"));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            awaitConfirmationLockWaiters(2, Duration.ofSeconds(10));

            TestTransaction.flagForRollback();
            TestTransaction.end();
            confirmationLockHeld = false;

            List<Map<String, Object>> successes = new java.util.ArrayList<>();
            List<ApiException> failures = new java.util.ArrayList<>();
            for (Future<Map<String, Object>> worker : List.of(first, second)) {
                try {
                    successes.add(worker.get(20, TimeUnit.SECONDS));
                } catch (java.util.concurrent.ExecutionException executionFailure) {
                    assertThat(executionFailure.getCause()).isInstanceOf(ApiException.class);
                    failures.add((ApiException) executionFailure.getCause());
                }
            }
            assertThat(successes).hasSize(1);
            assertThat(successes.getFirst().get("created")).isEqualTo(true);
            assertThat(failures).singleElement().extracting(ApiException::code).isEqualTo("AI_CONFIRMATION_CONSUMED");

            TestTransaction.start();
            assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=43 AND course_id=21 AND term_id=31",
                    Integer.class)).isEqualTo(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class)).isEqualTo(gradeCountBefore + 1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class))
                    .isEqualTo(summaryCountBefore + 2);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class))
                    .isEqualTo(rankingCountBefore + 2);
            String winningRequestId = db.queryForObject("SELECT execution_request_id FROM ai_confirmation WHERE draft_id=?",
                    String.class, draftId.toString());
            assertThat(winningRequestId).isIn("req-concurrent-distinct-a", "req-concurrent-distinct-b");
            assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class,
                    draftId.toString())).isEqualTo("CONSUMED");
            assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class,
                    draftId.toString())).isEqualTo("EXECUTED");
            assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AI_WRITE_EXECUTE' "
                            + "AND outcome='SUCCESS' AND target_id=?", Integer.class, teacher.id(), draftId.toString()))
                    .isEqualTo(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AI_WRITE_EXECUTE' "
                            + "AND outcome='FAILURE' AND error_code='AI_CONFIRMATION_CONSUMED' AND target_id=?",
                    Integer.class, teacher.id(), draftId.toString())).isEqualTo(1);

            cleanupCommittedConcurrencyFixture();
            committedFixtureNeedsCleanup = false;
        } finally {
            start.countDown();
            if (confirmationLockHeld && TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
                confirmationLockHeld = false;
            }
            awaitWorker(first);
            awaitWorker(second);
            pool.shutdownNow();
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            if (committedFixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
        }
    }

    private Map<String, Object> executeAtBarrier(CountDownLatch ready, CountDownLatch start,
            AiCredentialReference credential, UUID draftId, String token, String requestId) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("concurrent execution start timed out");
        return writeDrafts.execute(teacher, credential, draftId, token, requestId);
    }

    private void awaitConfirmationLockWaiters(int expected, Duration timeout) throws Exception {
        long deadline = System.nanoTime() + timeout.toNanos();
        int waiters = 0;
        while (System.nanoTime() < deadline) {
            waiters = db.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits", Integer.class);
            if (waiters >= expected) return;
            Thread.sleep(10);
        }
        throw new AssertionError("expected " + expected + " concurrent confirmation row-lock waiters, found " + waiters);
    }

    private static void awaitWorker(Future<?> worker) {
        if (worker == null || worker.isDone()) return;
        try {
            worker.get(20, TimeUnit.SECONDS);
        } catch (Exception ignoredDuringCleanup) {
            worker.cancel(true);
        }
    }

    private void cleanupCommittedConcurrencyFixture() {
        if (!TestTransaction.isActive()) TestTransaction.start();
        db.update("DELETE FROM ai_conversation");
        db.update("DELETE FROM token_revocation");
        db.update("DELETE FROM class_term_ranking");
        db.update("DELETE FROM student_term_summary");
        db.update("DELETE FROM grade_record");
        db.update("DELETE FROM audit_event");
        db.update("DELETE FROM iam_login_identifier");
        db.update("UPDATE iam_account SET student_id=NULL");
        db.update("UPDATE student_profile SET account_id=NULL");
        db.update("DELETE FROM staff_class_scope");
        db.update("DELETE FROM teacher_course_scope");
        db.update("DELETE FROM student_profile");
        db.update("DELETE FROM iam_account");
        db.update("DELETE FROM course_catalog");
        db.update("DELETE FROM academic_term");
        db.update("DELETE FROM academic_class");
        db.update("DELETE FROM academic_department");
        TestTransaction.flagForCommit();
        TestTransaction.end();
    }

    private static String rawJsonPost(URI uri, String bearer, String body) throws IOException {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        try (Socket socket = new Socket(uri.getHost(), uri.getPort())) {
            socket.setSoTimeout(10_000);
            OutputStream output = socket.getOutputStream();
            String headers = "POST " + uri.getRawPath() + " HTTP/1.1\r\n"
                    + "Host: " + uri.getHost() + ":" + uri.getPort() + "\r\n"
                    + "Authorization: Bearer " + bearer + "\r\n"
                    + "Content-Type: application/json\r\n"
                    + "Content-Length: " + payload.length + "\r\n"
                    + "Connection: close\r\n\r\n";
            output.write(headers.getBytes(StandardCharsets.US_ASCII));
            output.write(payload);
            output.flush();
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private HttpResponse<String> rawJsonGet(String path, String bearer) throws IOException, InterruptedException {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + apiPort + path))
                        .header("Authorization", "Bearer " + bearer).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> rawJsonPost(String path, String bearer, String body)
            throws IOException, InterruptedException {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + apiPort + path))
                        .header("Authorization", "Bearer " + bearer)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static final class TcpResponseDropProxy implements AutoCloseable {
        private static final byte[] HEADER_END = "\r\n\r\n".getBytes(StandardCharsets.US_ASCII);
        private final int upstreamPort;
        private final ServerSocket listener;
        private final ExecutorService handlers = Executors.newCachedThreadPool();
        private final Thread acceptor;
        private final HttpClient upstream = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
        private final AtomicBoolean closed = new AtomicBoolean();
        private final AtomicReference<Throwable> failure = new AtomicReference<>();
        private final AtomicInteger requestCount = new AtomicInteger();
        private final CountDownLatch firstCommitted = new CountDownLatch(1);

        private TcpResponseDropProxy(int upstreamPort) throws IOException {
            this.upstreamPort = upstreamPort;
            listener = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
            acceptor = new Thread(this::acceptConnections, "ai-write-tcp-response-drop-proxy");
            acceptor.setDaemon(true);
            acceptor.start();
        }

        private int port() { return listener.getLocalPort(); }

        private void acceptConnections() {
            while (!closed.get()) {
                try {
                    Socket downstream = listener.accept();
                    handlers.execute(() -> relay(downstream));
                } catch (IOException stopped) {
                    if (!closed.get()) failure.compareAndSet(null, stopped);
                    return;
                }
            }
        }

        private void relay(Socket downstream) {
            try (downstream) {
                downstream.setSoTimeout(10_000);
                InputStream input = downstream.getInputStream();
                ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
                while (!endsWith(headerBytes, HEADER_END)) {
                    int next = input.read();
                    if (next < 0) throw new IOException("Client closed before HTTP headers completed");
                    headerBytes.write(next);
                    if (headerBytes.size() > 16_384) throw new IOException("HTTP headers exceeded test proxy limit");
                }
                String headerText = headerBytes.toString(StandardCharsets.US_ASCII);
                String[] lines = headerText.split("\r\n");
                String[] requestLine = lines[0].split(" ");
                if (requestLine.length < 2 || !"POST".equals(requestLine[0])) throw new IOException("Unexpected proxy method");
                int contentLength = 0;
                String authorization = null;
                for (int index = 1; index < lines.length; index++) {
                    int colon = lines[index].indexOf(':');
                    if (colon <= 0) continue;
                    String name = lines[index].substring(0, colon).trim();
                    String value = lines[index].substring(colon + 1).trim();
                    if ("Content-Length".equalsIgnoreCase(name)) contentLength = Integer.parseInt(value);
                    if ("Authorization".equalsIgnoreCase(name)) authorization = value;
                }
                byte[] payload = input.readNBytes(contentLength);
                if (payload.length != contentLength || authorization == null) throw new IOException("Incomplete or unauthenticated proxy request");
                HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + upstreamPort + requestLine[1]))
                        .header("Authorization", authorization)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
                        .build();
                HttpResponse<byte[]> response = upstream.send(request, HttpResponse.BodyHandlers.ofByteArray());
                int attempt = requestCount.incrementAndGet();
                if (attempt == 1) {
                    firstCommitted.countDown();
                    downstream.setSoLinger(true, 0);
                    return;
                }
                byte[] responseBody = response.body();
                String reason = response.statusCode() == 200 ? "OK" : "Error";
                OutputStream output = downstream.getOutputStream();
                output.write(("HTTP/1.1 " + response.statusCode() + " " + reason + "\r\n"
                        + "Content-Type: application/json; charset=utf-8\r\n"
                        + "Cache-Control: no-store\r\n"
                        + "Content-Length: " + responseBody.length + "\r\n"
                        + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                output.write(responseBody);
                output.flush();
            } catch (IOException | InterruptedException problem) {
                if (problem instanceof InterruptedException) Thread.currentThread().interrupt();
                if (!closed.get()) failure.compareAndSet(null, problem);
            }
        }

        private static boolean endsWith(ByteArrayOutputStream buffer, byte[] suffix) {
            byte[] bytes = buffer.toByteArray();
            if (bytes.length < suffix.length) return false;
            for (int i = 0; i < suffix.length; i++) {
                if (bytes[bytes.length - suffix.length + i] != suffix[i]) return false;
            }
            return true;
        }

        @Override public void close() {
            if (!closed.compareAndSet(false, true)) return;
            try { listener.close(); } catch (IOException ignored) { }
            handlers.shutdownNow();
            acceptor.interrupt();
        }
    }

    @Test
    void expiredGradeDraftConfirmationIsInvalidatedAndAuditedWithoutWritingGrade() {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=2", passwordEncoder.encode("TeacherPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(teacher,
                jwt.parse(jwt.issue(teacher)));
        var conversation = conversations.create(teacher, credential);
        Map<String, Object> preview = writeDrafts.prepare(teacher, credential, conversation.id(), "GRADE_CREATE",
                Map.of("studentId", "43", "courseId", "21", "termId", "31", "score", "88", "assessmentType", "EXAM"));
        UUID draftId = UUID.fromString(preview.get("draftId").toString());
        String confirmationToken = writeDrafts.confirm(teacher, credential, draftId, "TeacherPass!234")
                .get("confirmationToken").toString();
        db.update("UPDATE ai_confirmation SET expires_at=DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 SECOND) WHERE draft_id=?",
                draftId.toString());

        ApiException failure = assertThrows(ApiException.class,
                () -> writeDrafts.execute(teacher, credential, draftId, confirmationToken, "req-expired-confirmation"));

        assertThat(failure.code()).isEqualTo("AI_CONFIRMATION_CONSUMED");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=43 AND course_id=21 AND term_id=31",
                Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class, draftId.toString()))
                .isEqualTo("INVALIDATED");
        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId.toString()))
                .isEqualTo("INVALIDATED");
        assertThat(db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='AI_WRITE_EXECUTE' "
                        + "AND outcome='FAILURE' ORDER BY id DESC LIMIT 1", String.class, teacher.id()))
                .isEqualTo("AI_CONFIRMATION_CONSUMED");
        assertThat(db.queryForObject("SELECT CONCAT_WS('|',actor_name,role,action,target_type,COALESCE(target_id,''),"
                        + "outcome,COALESCE(error_code,''),trace_id) FROM audit_event WHERE actor_id=? "
                        + "AND action='AI_WRITE_EXECUTE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, teacher.id())).doesNotContain(confirmationToken);
    }

    @Test
    void tamperedGradeDraftDigestInvalidatesConfirmationAndAuditsWithoutWritingGrade() throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=2", passwordEncoder.encode("TeacherPass!234"));
        String bearer = jwt.issue(teacher);
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(teacher,
                jwt.parse(bearer));
        var conversation = conversations.create(teacher, credential);
        Map<String, Object> preview = writeDrafts.prepare(teacher, credential, conversation.id(), "GRADE_CREATE",
                Map.of("studentId", "43", "courseId", "21", "termId", "31", "score", "88", "assessmentType", "EXAM"));
        UUID draftId = UUID.fromString(preview.get("draftId").toString());
        String confirmationToken = writeDrafts.confirm(teacher, credential, draftId, "TeacherPass!234")
                .get("confirmationToken").toString();
        String originalDigest = db.queryForObject("SELECT digest FROM ai_write_draft WHERE id=?", String.class, draftId.toString());
        String confirmationDigest = db.queryForObject("SELECT digest FROM ai_confirmation WHERE draft_id=?", String.class, draftId.toString());
        assertThat(confirmationDigest).isEqualTo(originalDigest);
        String tamperedDigest = (originalDigest.charAt(0) == '0' ? "1" : "0") + originalDigest.substring(1);
        int gradesBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        db.update("UPDATE ai_write_draft SET digest=? WHERE id=?", tamperedDigest, draftId.toString());

        mvc.perform(post("/api/v1/ai/assistant/write-drafts/{id}/execute", draftId)
                        .header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationToken\":\"" + confirmationToken
                                + "\",\"requestId\":\"req-tampered-draft\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AI_WRITE_DRAFT_STALE"))
                .andExpect(jsonPath("$.data").doesNotExist());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class)).isEqualTo(gradesBefore);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class)).isEqualTo(summariesBefore);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class)).isEqualTo(rankingsBefore);
        assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class, draftId.toString()))
                .isEqualTo("INVALIDATED");
        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId.toString()))
                .isEqualTo("INVALIDATED");
        assertThat(db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='AI_WRITE_EXECUTE' "
                        + "AND outcome='FAILURE' ORDER BY id DESC LIMIT 1", String.class, teacher.id()))
                .isEqualTo("AI_WRITE_DRAFT_STALE");
        assertThat(db.queryForObject("SELECT CONCAT_WS('|',actor_name,role,action,target_type,COALESCE(target_id,''),"
                        + "outcome,COALESCE(error_code,''),trace_id) FROM audit_event WHERE actor_id=? "
                        + "AND action='AI_WRITE_EXECUTE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, teacher.id())).doesNotContain(confirmationToken);
    }

    @Test
    void tamperedConfirmationTokenIsRejectedWithoutInvalidatingValidConfirmation() {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=2", passwordEncoder.encode("TeacherPass!234"));
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(teacher,
                jwt.parse(jwt.issue(teacher)));
        var conversation = conversations.create(teacher, credential);
        Map<String, Object> preview = writeDrafts.prepare(teacher, credential, conversation.id(), "GRADE_CREATE",
                Map.of("studentId", "43", "courseId", "21", "termId", "31", "score", "88", "assessmentType", "EXAM"));
        UUID draftId = UUID.fromString(preview.get("draftId").toString());
        String confirmationToken = writeDrafts.confirm(teacher, credential, draftId, "TeacherPass!234")
                .get("confirmationToken").toString();
        String tamperedToken = (confirmationToken.charAt(0) == 'A' ? "B" : "A") + confirmationToken.substring(1);
        int gradesBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);

        ApiException failure = assertThrows(ApiException.class,
                () -> writeDrafts.execute(teacher, credential, draftId, tamperedToken, "req-tampered-token"));

        assertThat(failure.code()).isEqualTo("AI_WRITE_DRAFT_UNAVAILABLE");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class)).isEqualTo(gradesBefore);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class)).isEqualTo(summariesBefore);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class)).isEqualTo(rankingsBefore);
        assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class, draftId.toString()))
                .isEqualTo("ACTIVE");
        assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, draftId.toString()))
                .isEqualTo("CONFIRMED");
        assertThat(db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='AI_WRITE_EXECUTE' "
                        + "AND outcome='FAILURE' ORDER BY id DESC LIMIT 1", String.class, teacher.id()))
                .isEqualTo("AI_WRITE_DRAFT_UNAVAILABLE");
        String failureAudit = db.queryForObject("SELECT CONCAT_WS('|',actor_name,role,action,target_type,COALESCE(target_id,''),"
                        + "outcome,COALESCE(error_code,''),trace_id) FROM audit_event WHERE actor_id=? "
                        + "AND action='AI_WRITE_EXECUTE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, teacher.id());
        assertThat(failureAudit).doesNotContain(confirmationToken).doesNotContain(tamperedToken);
    }

    @Test
    void teacherUsesClassCourseIntersectionForPagesDetailsAndMetrics() {
        var page = queries.grades(teacher, null, null, null, null, 1, 20);
        assertThat(ids(page)).containsExactly("101");
        var detail = queries.studentDetail(teacher, 41L, 31L, null);
        assertThat(rowIds(detail.get("records"))).containsExactly("101");
        var overview = queries.overview(teacher, 31L, null, null);
        assertThat(overview.get("recordCount")).isEqualTo(1);
        assertThat(overview.get("studentCount")).isEqualTo(1);
        assertThat(((List<?>) detail.get("summaries"))).hasSize(1);
        assertThat(((Map<?, ?>) ((List<?>) detail.get("summaries")).getFirst()).get("classRank")).isNull();
    }

    @Test
    void teacherFindsStudentsWhoHaveNoGradesWithoutGainingOtherCourses() {
        assertThat(ids(queries.students(teacher, null, null, 1, 20))).containsExactly("41", "43");
        assertThat((List<?>) queries.studentDetail(teacher, 43L, 31L, 21L).get("records")).isEmpty();
        unavailable(() -> queries.studentDetail(teacher, 41L, 31L, 22L));
        assertThat(assertThrows(ApiException.class, () -> queries.rankings(teacher, 11, 31L)).code()).isEqualTo("AI_OPERATION_DENIED");
    }

    @Test
    void counselorSeesAssignedClassesAndBothVisibleCoursesButNotOtherClasses() {
        assertThat(ids(queries.grades(counselor, null, null, null, null, 1, 20))).containsExactly("101", "102");
        assertThat(ids(queries.students(counselor, null, null, 1, 20))).containsExactly("41", "43");
        assertThat(queries.overview(counselor, 31L, null, null).get("recordCount")).isEqualTo(2);
        assertThat(ids(queries.options(counselor, ScopeResource.COURSE, null, 1, 20))).containsExactlyInAnyOrder("21", "22");
        assertThat(queries.rankings(counselor, 11, 31L)).hasSize(2);
        unavailable(() -> queries.rankings(counselor, 12, 31L));
        unavailable(() -> queries.studentDetail(counselor, 42L, 31L, null));
    }

    @Test
    void studentsSeeOnlySelfAndExplicitForeignTargetsAreRejected() {
        assertThat(ids(queries.students(student, null, null, 1, 20))).containsExactly("41");
        assertThat(ids(queries.grades(student, null, null, null, null, 1, 20))).containsExactly("101", "102");
        assertThat((List<?>) queries.studentDetail(student, null, 31L, null).get("records")).hasSize(2);
        assertThat(queries.rankings(student, 11, 31L)).extracting(row -> row.get("student_id")).containsExactly("41");
        assertThat(queries.rankings(student, 11, null)).allMatch(row -> "41".equals(row.get("student_id")));
        unavailable(() -> queries.studentDetail(student, 42L, null, null));
        unavailable(() -> queries.grades(student, null, null, 12L, null, 1, 20));
        unavailable(() -> queries.grades(student, null, null, null, 23L, 1, 20));
    }

    @Test
    void adminUsesExistingDomainQueriesAndKnownEmptyCoursesAreValid() {
        assertThat(ids(queries.grades(admin, null, null, null, null, 1, 20))).hasSize(3);
        assertThat(ids(queries.students(admin, null, null, 1, 20))).hasSize(3);
        assertThat(queries.overview(admin, 31L, null, null).get("recordCount")).isEqualTo(3);
        assertThat(ids(queries.options(admin, ScopeResource.COURSE, null, 1, 20))).hasSize(3);
        assertThat(ids(queries.grades(admin, null, null, null, 23L, 1, 20))).isEmpty();
    }

    @Test
    void classAnalyticsUseEachRolesGradeScopeAndKeepRecordAndStudentDenominatorsSeparate() {
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(2,12)");

        var adminClasses = (List<Map<String, Object>>) queries.overview(admin, 31L, null, null).get("classes");
        assertThat(adminClasses).extracting(row -> row.get("className")).containsExactly("Hidden", "Visible");
        assertThat(adminClasses).extracting(row -> ((Number) row.get("recordCount")).longValue()).containsExactly(1L, 2L);

        var teacherClasses = (List<Map<String, Object>>) queries.overview(teacher, 31L, null, null).get("classes");
        assertThat(teacherClasses).extracting(row -> row.get("className")).containsExactly("Hidden", "Visible");
        assertThat(teacherClasses).extracting(row -> ((Number) row.get("recordCount")).longValue()).containsExactly(1L, 1L);
        assertThat(teacherClasses).allSatisfy(row -> assertThat(row.get("recordCount")).isNotEqualTo(2L));

        var counselorClasses = (List<Map<String, Object>>) queries.overview(counselor, 31L, null, null).get("classes");
        assertThat(counselorClasses).extracting(row -> row.get("className")).containsExactly("Visible");
        assertThat(((Number) counselorClasses.getFirst().get("recordCount")).longValue()).isEqualTo(2L);
        assertThat(((Number) counselorClasses.getFirst().get("studentCount")).longValue()).isEqualTo(1L);

        var studentClasses = (List<Map<String, Object>>) queries.overview(student, 31L, null, null).get("classes");
        assertThat(studentClasses).isEmpty();
    }

    @Test
    void classComparisonChartUsesOnlyTheRequestingRolesVisibleGradeRows() throws Exception {
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(2,12),(3,12)");
        List<CurrentUser> actors = List.of(syntheticAdminForChart(), teacher, counselor);
        List<List<String>> expectedCategories = List.of(List.of("Hidden", "Visible"),
                List.of("Hidden", "Visible"), List.of("Hidden", "Visible"));
        List<List<Long>> expectedRecords = List.of(List.of(1L, 2L), List.of(1L, 1L), List.of(1L, 2L));
        List<List<Double>> expectedAverages = List.of(List.of(60.0, 90.0), List.of(60.0, 80.0), List.of(60.0, 90.0));

        for (int index = 0; index < actors.size(); index++) {
            CurrentUser actor = actors.get(index);
            String token = jwt.issue(actor);
            var credential = AiCredentialReference.fromAuthenticatedClaims(actor, jwt.parse(token));
            var conversation = conversations.create(actor, credential);
            var message = conversations.beginMessage(actor, credential, conversation.id(),
                    "class-chart-" + actor.role(), "比较当前可见班级的均分");
            UUID blockId = UUID.randomUUID();
            assertThat(chartBlocks.insert(blockId, conversation.id(), message.id(), 1,
                    AiChartIntent.ChartType.BAR, AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE,
                    AiChartIntent.ChartGroup.CLASS)).isTrue();

            var result = mvc.perform(get("/api/v1/ai/assistant/conversations/{id}/charts/{blockId}", conversation.id(), blockId)
                            .with(isolatedChartClientAddress())
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk()).andReturn();
            String response = result.getResponse().getContentAsString();
            assertThat((List<String>) com.jayway.jsonpath.JsonPath.read(response, "$.data.categories"))
                    .containsExactlyElementsOf(expectedCategories.get(index));
            List<Number> recordCounts = com.jayway.jsonpath.JsonPath.read(response, "$.data.series[0].recordCounts");
            assertThat(recordCounts.stream().map(Number::longValue).toList()).containsExactlyElementsOf(expectedRecords.get(index));
            List<Number> values = com.jayway.jsonpath.JsonPath.read(response, "$.data.series[0].values");
            assertThat(values.stream().map(Number::doubleValue).toList()).containsExactlyElementsOf(expectedAverages.get(index));
        }

        String studentToken = jwt.issue(student);
        var studentCredential = AiCredentialReference.fromAuthenticatedClaims(student, jwt.parse(studentToken));
        var studentConversation = conversations.create(student, studentCredential);
        var studentMessage = conversations.beginMessage(student, studentCredential, studentConversation.id(),
                "student-class-chart", "比较班级均分");
        UUID studentBlockId = UUID.randomUUID();
        assertThat(chartBlocks.insert(studentBlockId, studentConversation.id(), studentMessage.id(), 1,
                AiChartIntent.ChartType.BAR, AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE,
                AiChartIntent.ChartGroup.CLASS)).isTrue();
        mvc.perform(get("/api/v1/ai/assistant/conversations/{id}/charts/{blockId}", studentConversation.id(), studentBlockId)
                        .with(isolatedChartClientAddress())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AI_CHART_UNSUPPORTED"));
    }

    @Test
    void chartIntentHttpMatrixEnforcesRoleCombinationScopeAndEmptyData() throws Exception {
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(2,12),(3,12)");
        assertChartIntent(admin, AiChartIntent.ChartType.BAR, AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE,
                AiChartIntent.ChartGroup.CLASS, 3, List.of("Hidden", "Visible"));
        assertChartIntent(teacher, AiChartIntent.ChartType.BAR, AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE,
                AiChartIntent.ChartGroup.CLASS, 2, List.of("Hidden", "Visible"));
        assertChartIntent(counselor, AiChartIntent.ChartType.BAR, AiChartIntent.ChartMetric.RECORD_COUNT,
                AiChartIntent.ChartGroup.CLASS, 3, List.of("Hidden", "Visible"));
        assertChartIntent(student, AiChartIntent.ChartType.BAR, AiChartIntent.ChartMetric.TERM_GPA,
                AiChartIntent.ChartGroup.TERM, 2, List.of("Synthetic term 1"));

        assertChartIntentRejected(admin, AiChartIntent.ChartType.LINE, AiChartIntent.ChartMetric.TERM_GPA,
                AiChartIntent.ChartGroup.TERM, "AI_CHART_UNSUPPORTED");
        assertChartIntentRejected(admin, AiChartIntent.ChartType.LINE, AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE,
                AiChartIntent.ChartGroup.COURSE, "AI_CHART_UNSUPPORTED");
        assertChartIntentRejected(admin, AiChartIntent.ChartType.DISTRIBUTION, AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE,
                AiChartIntent.ChartGroup.TERM, "AI_CHART_UNSUPPORTED");
        assertChartIntentRejected(admin, AiChartIntent.ChartType.LINE, AiChartIntent.ChartMetric.SCORE_DISTRIBUTION,
                AiChartIntent.ChartGroup.TERM, "AI_CHART_UNSUPPORTED");
        assertChartIntentRejected(student, AiChartIntent.ChartType.BAR, AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE,
                AiChartIntent.ChartGroup.CLASS, "AI_CHART_UNSUPPORTED");

        db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=2");
        String teacherToken = jwt.issue(teacher);
        TestTransaction.flagForCommit();
        TestTransaction.end();
        boolean fixtureNeedsCleanup = true;
        try {
            var emptySummary = rawJsonGet("/api/v1/ai/assistant/summary", teacherToken);
            assertThat(emptySummary.statusCode()).isEqualTo(200);
            String teacherSnapshot = com.jayway.jsonpath.JsonPath.read(emptySummary.body(), "$.data.snapshotId");
            var emptyChart = rawJsonPost("/api/v1/ai/assistant/charts", teacherToken,
                    chartIntentBody(teacherSnapshot, AiChartIntent.ChartType.DISTRIBUTION,
                            AiChartIntent.ChartMetric.SCORE_DISTRIBUTION, AiChartIntent.ChartGroup.TERM));
            assertThat(emptyChart.statusCode()).isEqualTo(400);
            assertThat(com.jayway.jsonpath.JsonPath.<String>read(emptyChart.body(), "$.code"))
                    .isEqualTo("AI_CHART_INSUFFICIENT_DATA");
            assertThat(emptyChart.body()).doesNotContain("\"data\"");
            cleanupCommittedConcurrencyFixture();
            fixtureNeedsCleanup = false;
        } finally {
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            if (fixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
        }
    }

    @Test
    void chartHttpAccountRateLimitAllowsTenAndRejectsTheEleventhRequest() throws Exception {
        CurrentUser chartAdmin = syntheticAdminForChart();
        String token = jwt.issue(chartAdmin);
        for (int request = 1; request <= 10; request++) {
            String snapshotId = chartSnapshot(token);
            mvc.perform(post("/api/v1/ai/assistant/charts")
                            .with(isolatedChartClientAddress())
                            .header("Authorization", "Bearer " + token)
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content(chartIntentBody(snapshotId, AiChartIntent.ChartType.BAR,
                                    AiChartIntent.ChartMetric.RECORD_COUNT, AiChartIntent.ChartGroup.TERM)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.chartId").exists());
        }
        String eleventhSnapshot = chartSnapshot(token);
        mvc.perform(post("/api/v1/ai/assistant/charts")
                        .with(isolatedChartClientAddress())
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(chartIntentBody(eleventhSnapshot, AiChartIntent.ChartType.BAR,
                                AiChartIntent.ChartMetric.RECORD_COUNT, AiChartIntent.ChartGroup.TERM)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("AI_RATE_LIMITED"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void everyChartIntentCombinationIsValidatedForAllFourRolesAgainstScopedFacts() {
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(2,12),(3,12)");
        db.update("INSERT INTO teacher_course_scope(teacher_account_id,course_id) VALUES(2,22)");
        db.update("INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) "
                + "VALUES(104,41,21,32,3,'EXAM',72,2.70,1)");

        List<CurrentUser> actors = List.of(admin, teacher, counselor, student);
        int totalCases = 0;
        for (CurrentUser actor : actors) {
            int supportedCases = 0;
            int rejectedCases = 0;
            for (AiChartIntent.ChartType chartType : AiChartIntent.ChartType.values()) {
                for (AiChartIntent.ChartMetric metric : AiChartIntent.ChartMetric.values()) {
                    for (AiChartIntent.ChartGroup group : AiChartIntent.ChartGroup.values()) {
                        String role = actor.role();
                        String token = jwt.issue(actor);
                        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(actor, jwt.parse(token));
                        Long classFilter = metric == AiChartIntent.ChartMetric.TERM_GPA && !"STUDENT".equals(role) ? 11L : null;
                        var snapshot = summarySnapshots.create(actor, credential, null, classFilter, null);
                        if (metric == AiChartIntent.ChartMetric.TERM_GPA && group == AiChartIntent.ChartGroup.TERM
                                && (chartType == AiChartIntent.ChartType.LINE || chartType == AiChartIntent.ChartType.BAR)) {
                            assertThat(((Number) snapshot.metrics().get("studentCount")).longValue()).isEqualTo(1L);
                        }
                        var intent = new AiChartIntent(snapshot.snapshotId(), chartType, metric, group);
                        boolean supported = chartIntentCombinationSupported(role, chartType, metric, group);
                        String caseLabel = role + "/" + chartType + "/" + metric + "/" + group;

                        if (supported) {
                            var spec = aiCharts.createForAssistant(actor, credential, intent);
                            supportedCases++;
                            assertThat(spec.schemaVersion()).as(caseLabel).isEqualTo(1);
                            assertThat(spec.chartType()).as(caseLabel).isEqualTo(chartType);
                            assertThat(spec.metric()).as(caseLabel).isEqualTo(metric);
                            assertThat(spec.unit()).as(caseLabel).isEqualTo(chartMetricUnit(metric));
                            assertThat(spec.categories()).as(caseLabel).isNotEmpty();
                            assertThat(spec.series()).as(caseLabel).isNotEmpty();
                            int dimensionSize = spec.categories().size();
                            for (var series : spec.series()) {
                                assertThat(series.values()).as(caseLabel + " values").hasSize(dimensionSize);
                                assertThat(series.recordCounts()).as(caseLabel + " recordCounts").hasSize(dimensionSize);
                                assertThat(series.studentCounts()).as(caseLabel + " studentCounts").hasSize(dimensionSize);
                                assertThat(series.recordCounts()).allSatisfy(count -> assertThat(count).isNotNegative());
                                assertThat(series.studentCounts()).allSatisfy(count -> assertThat(count).isNotNegative());
                            }
                            if (chartType == AiChartIntent.ChartType.DISTRIBUTION) {
                                assertThat(spec.categories()).as(caseLabel).containsExactly(
                                        "[0,60)", "[60,70)", "[70,80)", "[80,90)", "[90,100]");
                                assertThat(spec.series()).as(caseLabel).hasSize(2);
                            }
                        } else {
                            ApiException failure = assertThrows(ApiException.class,
                                    () -> aiCharts.createForAssistant(actor, credential, intent), caseLabel);
                            rejectedCases++;
                            assertThat(failure.code()).as(caseLabel).isEqualTo("AI_CHART_UNSUPPORTED");
                        }
                        totalCases++;
                    }
                }
            }
            assertThat(supportedCases).as(actor.role() + " supported combinations")
                    .isEqualTo("STUDENT".equals(actor.role()) ? 12 : 15);
            assertThat(rejectedCases).as(actor.role() + " rejected combinations")
                    .isEqualTo("STUDENT".equals(actor.role()) ? 33 : 30);
        }
        assertThat(totalCases).isEqualTo(180);
    }

    private static boolean chartIntentCombinationSupported(String role, AiChartIntent.ChartType type,
            AiChartIntent.ChartMetric metric, AiChartIntent.ChartGroup group) {
        if (group == AiChartIntent.ChartGroup.CLASS) {
            return !"STUDENT".equals(role) && type == AiChartIntent.ChartType.BAR
                    && List.of(AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE,
                            AiChartIntent.ChartMetric.RECORD_COUNT, AiChartIntent.ChartMetric.PASS_RATE).contains(metric);
        }
        if (type == AiChartIntent.ChartType.DISTRIBUTION) {
            return group == AiChartIntent.ChartGroup.TERM && metric == AiChartIntent.ChartMetric.SCORE_DISTRIBUTION;
        }
        if (metric == AiChartIntent.ChartMetric.SCORE_DISTRIBUTION) return false;
        if (group == AiChartIntent.ChartGroup.TERM) {
            return type == AiChartIntent.ChartType.LINE || type == AiChartIntent.ChartType.BAR;
        }
        return group == AiChartIntent.ChartGroup.COURSE && type == AiChartIntent.ChartType.BAR
                && metric != AiChartIntent.ChartMetric.TERM_GPA;
    }

    private static String chartMetricUnit(AiChartIntent.ChartMetric metric) {
        if (metric == AiChartIntent.ChartMetric.TERM_GPA) return "GPA";
        if (metric == AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE) return "分";
        if (metric == AiChartIntent.ChartMetric.RECORD_COUNT || metric == AiChartIntent.ChartMetric.SCORE_DISTRIBUTION) return "条";
        return "%";
    }

    @Test
    void everyChartIntentCombinationIsEnforcedThroughChartsHttpForAllFourRoles() throws Exception {
        List<String> roles = List.of("ADMIN", "TEACHER", "COUNSELOR", "STUDENT");
        for (int courseOrdinal = 0; courseOrdinal < 8; courseOrdinal++) {
            long courseId = 100L + courseOrdinal;
            db.update("INSERT INTO course_catalog(id,name,default_credits,department_id) VALUES(?,?,3,10)",
                    courseId, "Chart HTTP GPA Course " + courseOrdinal);
        }

        int totalCases = 0;
        for (int roleIndex = 0; roleIndex < roles.size(); roleIndex++) {
            String role = roles.get(roleIndex);
            List<ChartHttpActor> actors = new ArrayList<>();
            for (int actorIndex = 0; actorIndex < 5; actorIndex++) {
                actors.add(createChartHttpActor(role, roleIndex, actorIndex));
            }
            int caseNumber = 0;
            int supportedCases = 0;
            int rejectedCases = 0;
            for (AiChartIntent.ChartType chartType : AiChartIntent.ChartType.values()) {
                for (AiChartIntent.ChartMetric metric : AiChartIntent.ChartMetric.values()) {
                    for (AiChartIntent.ChartGroup group : AiChartIntent.ChartGroup.values()) {
                        ChartHttpActor actor = actors.get(caseNumber / 9);
                        boolean gpaTrend = metric == AiChartIntent.ChartMetric.TERM_GPA
                                && group == AiChartIntent.ChartGroup.TERM
                                && (chartType == AiChartIntent.ChartType.LINE || chartType == AiChartIntent.ChartType.BAR);
                        if (gpaTrend) assertThat(actor.singleStudentCourseId()).as(role + " isolated GPA actor").isNotNull();
                        String snapshotId = chartSnapshot(actor.token(), gpaTrend ? actor.singleStudentCourseId() : null);
                        var intent = new AiChartIntent(UUID.fromString(snapshotId), chartType, metric, group);
                        boolean supported = chartIntentCombinationSupported(role, chartType, metric, group);
                        String caseLabel = role + "/" + chartType + "/" + metric + "/" + group;
                        var response = mvc.perform(post("/api/v1/ai/assistant/charts")
                                        .with(isolatedChartClientAddress())
                                        .header("Authorization", "Bearer " + actor.token())
                                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                                        .content(chartIntentBody(snapshotId, chartType, metric, group)))
                                .andReturn().getResponse();
                        String body = response.getContentAsString();

                        if (supported) {
                            supportedCases++;
                            assertThat(response.getStatus()).as(caseLabel).isEqualTo(200);
                            assertThat(com.jayway.jsonpath.JsonPath.<Integer>read(body, "$.data.schemaVersion")).isEqualTo(1);
                            assertThat(com.jayway.jsonpath.JsonPath.<String>read(body, "$.data.chartType")).isEqualTo(chartType.name());
                            assertThat(com.jayway.jsonpath.JsonPath.<String>read(body, "$.data.metric")).isEqualTo(metric.name());
                            assertThat(com.jayway.jsonpath.JsonPath.<String>read(body, "$.data.unit")).isEqualTo(chartMetricUnit(metric));
                            List<String> categories = com.jayway.jsonpath.JsonPath.read(body, "$.data.categories");
                            List<Map<String, Object>> series = com.jayway.jsonpath.JsonPath.read(body, "$.data.series");
                            assertThat(categories).as(caseLabel).isNotEmpty();
                            assertThat(series).as(caseLabel).hasSize(chartType == AiChartIntent.ChartType.DISTRIBUTION ? 2 : 1);
                            for (Map<String, Object> dataSeries : series) {
                                assertThat((List<?>) dataSeries.get("values")).as(caseLabel + " values").hasSize(categories.size());
                                assertThat((List<?>) dataSeries.get("recordCounts")).as(caseLabel + " recordCounts").hasSize(categories.size());
                                assertThat((List<?>) dataSeries.get("studentCounts")).as(caseLabel + " studentCounts").hasSize(categories.size());
                            }
                            if (group == AiChartIntent.ChartGroup.CLASS) {
                                assertThat(categories).as(caseLabel).containsExactly("Hidden", "Visible");
                            }
                            if (group == AiChartIntent.ChartGroup.COURSE && "TEACHER".equals(role)) {
                                assertThat(categories).as(caseLabel).contains("Granted course", "Other course");
                                assertThat(categories).as(caseLabel).allSatisfy(name -> {
                                    if (name.startsWith("Chart HTTP GPA Course")) {
                                        assertThat(name).isEqualTo("Chart HTTP GPA Course " + (actor.singleStudentCourseId() - 100));
                                    }
                                });
                            }
                            if (chartType == AiChartIntent.ChartType.DISTRIBUTION) {
                                assertThat(categories).as(caseLabel).containsExactly(
                                        "[0,60)", "[60,70)", "[70,80)", "[80,90)", "[90,100]");
                            }
                        } else {
                            rejectedCases++;
                            assertThat(response.getStatus()).as(caseLabel).isEqualTo(400);
                            assertThat(com.jayway.jsonpath.JsonPath.<String>read(body, "$.code"))
                                    .as(caseLabel).isEqualTo("AI_CHART_UNSUPPORTED");
                        }
                        caseNumber++;
                        totalCases++;
                    }
                }
            }
            assertThat(caseNumber).as(role + " HTTP combinations").isEqualTo(45);
            assertThat(supportedCases).as(role + " HTTP supported").isEqualTo("STUDENT".equals(role) ? 12 : 15);
            assertThat(rejectedCases).as(role + " HTTP rejected").isEqualTo("STUDENT".equals(role) ? 33 : 30);
        }
        assertThat(totalCases).isEqualTo(180);
    }

    private ChartHttpActor createChartHttpActor(String role, int roleIndex, int actorIndex) {
        long accountId = TEST_CHART_HTTP_ACTOR_ID_SEQUENCE.getAndIncrement();
        long studentId = 30000L + accountId;
        long gradeId = 150000L + (accountId - 12000L) * 10L;
        Long singleStudentCourseId = actorIndex < 2 ? 100L + roleIndex * 2L + actorIndex : null;
        String identitySuffix = role.toLowerCase() + "-" + accountId;
        db.update("INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role) VALUES(?,?,?,?,?,?)",
                accountId, "chart-http-" + identitySuffix, "chart-http-" + identitySuffix,
                "not-a-login-hash", "Chart HTTP " + identitySuffix, role);
        db.update("INSERT INTO student_profile(id,student_no,full_name,department_id,class_id,major,account_id) "
                        + "VALUES(?,?,?,10,11,'Synthetic',?)",
                studentId, "SYN-CHT-" + accountId, "Chart HTTP Student " + identitySuffix,
                "STUDENT".equals(role) ? accountId : null);
        if ("STUDENT".equals(role)) {
            db.update("UPDATE iam_account SET student_id=? WHERE id=?", studentId, accountId);
        } else if ("TEACHER".equals(role) || "COUNSELOR".equals(role)) {
            db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(?,11),(?,12)", accountId, accountId);
            if ("TEACHER".equals(role)) {
                db.update("INSERT INTO teacher_course_scope(teacher_account_id,course_id) VALUES(?,21),(?,22)", accountId, accountId);
                if (singleStudentCourseId != null) {
                    db.update("INSERT INTO teacher_course_scope(teacher_account_id,course_id) VALUES(?,?)",
                            accountId, singleStudentCourseId);
                }
            }
        }
        db.update("INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) "
                        + "VALUES(?,?,21,31,3,'EXAM',81,3.10,1),(?,?,22,31,2,'ASSESSMENT',91,4.10,1),"
                        + "(?,?,21,32,3,'EXAM',73,2.70,1),(?,?,22,32,2,'ASSESSMENT',100,5.00,1)",
                gradeId, studentId, gradeId + 1, studentId, gradeId + 2, studentId, gradeId + 3, studentId);
        if (singleStudentCourseId != null) {
            db.update("INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) "
                            + "VALUES(?,?,?,31,3,'EXAM',84,3.40,1),(?,?,?,32,3,'EXAM',92,4.20,1)",
                    gradeId + 4, studentId, singleStudentCourseId, gradeId + 5, studentId, singleStudentCourseId);
        }
        CurrentUser user = identity.currentUser(accountId);
        return new ChartHttpActor(user, jwt.issue(user), singleStudentCourseId);
    }

    private record ChartHttpActor(CurrentUser user, String token, Long singleStudentCourseId) {}

    @Test
    void chartRefreshRejectsChangedFactsInsteadOfReturningThePriorDataset() throws Exception {
        CurrentUser chartAdmin = syntheticAdminForChart();
        String token = jwt.issue(chartAdmin);
        String snapshotId = chartSnapshot(token);
        var created = mvc.perform(post("/api/v1/ai/assistant/charts")
                        .with(isolatedChartClientAddress())
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(chartIntentBody(snapshotId, AiChartIntent.ChartType.DISTRIBUTION,
                                AiChartIntent.ChartMetric.SCORE_DISTRIBUTION, AiChartIntent.ChartGroup.TERM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chartId").exists())
                .andExpect(jsonPath("$.data.datasetId").exists())
                .andReturn();
        String chartId = com.jayway.jsonpath.JsonPath.read(
                created.getResponse().getContentAsString(), "$.data.chartId");

        TestTransaction.flagForCommit();
        TestTransaction.end();
        boolean fixtureNeedsCleanup = true;
        try {
            db.update("UPDATE grade_record SET score_value=85 WHERE id=101");
            var refreshed = rawJsonGet("/api/v1/ai/assistant/charts/" + chartId, token);
            assertThat(refreshed.statusCode()).isEqualTo(409);
            assertThat(com.jayway.jsonpath.JsonPath.<String>read(refreshed.body(), "$.code"))
                    .isEqualTo("AI_SNAPSHOT_STALE");
            assertThat(refreshed.body()).doesNotContain("\"data\"");
            cleanupCommittedConcurrencyFixture();
            fixtureNeedsCleanup = false;
        } finally {
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            if (fixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
        }
    }

    @Test
    void classChartHttpRejectsMoreThanEightVisibleClassesWithoutTruncation() throws Exception {
        for (int index = 0; index < 9; index++) {
            long classId = 100 + index;
            long studentId = 200 + index;
            long gradeId = 300 + index;
            db.update("INSERT INTO academic_class(id,name,entry_year,department_id) VALUES(?,?,2026,10)",
                    classId, "Chart Limit Class " + index);
            db.update("INSERT INTO student_profile(id,student_no,full_name,department_id,class_id,major,account_id) "
                            + "VALUES(?,?,?,10,?,'Synthetic',NULL)",
                    studentId, "SYN-CHART-LIMIT-" + index, "Synthetic Chart Student " + index, classId);
            db.update("INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) "
                            + "VALUES(?,?,21,31,3,'EXAM',80,3,1)",
                    gradeId, studentId);
        }

        String token = jwt.issue(syntheticAdminForChart());
        String snapshotId = chartSnapshot(token);
        mvc.perform(post("/api/v1/ai/assistant/charts")
                        .with(isolatedChartClientAddress())
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(chartIntentBody(snapshotId, AiChartIntent.ChartType.BAR,
                                AiChartIntent.ChartMetric.RECORD_COUNT, AiChartIntent.ChartGroup.CLASS)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AI_LIMIT_EXCEEDED"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "AI_REDIS_OUTAGE_ACCEPTANCE", matches = "true")
    void chartAndSummaryExplanationFailClosedWhenDedicatedRedisStops() throws Exception {
        String token = jwt.issue(syntheticAdminForChart());
        String snapshotId = chartSnapshot(token);
        var conversationResponse = mvc.perform(post("/api/v1/ai/assistant/conversations")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        String conversationId = com.jayway.jsonpath.JsonPath.read(
                conversationResponse.getResponse().getContentAsString(), "$.data.conversationId");
        int messagesBeforeOutage = db.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class);
        redis.getConnectionFactory().getConnection().serverCommands().shutdown();

        mvc.perform(post("/api/v1/ai/assistant/stream")
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"conversationId\":\"" + conversationId + "\",\"clientRequestId\":\"redis-down\","
                                + "\"message\":\"GPA如何计算\",\"consentToExternalProcessing\":true}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_UNAVAILABLE"))
                .andExpect(jsonPath("$.data").doesNotExist());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class)).isEqualTo(messagesBeforeOutage);

        mvc.perform(post("/api/v1/ai/assistant/summary/explanation")
                        .with(isolatedChartClientAddress())
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"snapshotId\":\"" + snapshotId + "\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_UNAVAILABLE"))
                .andExpect(jsonPath("$.data").doesNotExist());

        mvc.perform(post("/api/v1/ai/assistant/charts")
                        .with(isolatedChartClientAddress())
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(chartIntentBody(snapshotId, AiChartIntent.ChartType.DISTRIBUTION,
                                AiChartIntent.ChartMetric.SCORE_DISTRIBUTION, AiChartIntent.ChartGroup.TERM)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_UNAVAILABLE"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "AI_MYSQL_OUTAGE_ACCEPTANCE", matches = "true")
    void assistantChartEndpointFailsClosedWhenDedicatedMysqlStops() throws Exception {
        String token = jwt.issue(syntheticAdminForChart());
        String snapshotId = chartSnapshot(token);
        var conversationResponse = mvc.perform(post("/api/v1/ai/assistant/conversations")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        String conversationId = com.jayway.jsonpath.JsonPath.read(
                conversationResponse.getResponse().getContentAsString(), "$.data.conversationId");
        TestTransaction.flagForCommit();
        TestTransaction.end();

        String username = System.getenv("AI_MYSQL_TEST_USERNAME");
        String password = System.getenv("AI_MYSQL_TEST_PASSWORD");
        try (var connection = DriverManager.getConnection(URL, username, password);
                var statement = connection.createStatement()) {
            try {
                statement.execute("SHUTDOWN");
            } catch (SQLException expectedDisconnectDuringShutdown) {
                // MySQL may close the issuing connection before the driver receives a final OK packet.
            }
        }

        boolean databaseStopped = false;
        for (int attempt = 0; attempt < 50; attempt++) {
            try (var ignored = DriverManager.getConnection(URL, username, password)) {
                Thread.sleep(100);
            } catch (SQLException unavailable) {
                databaseStopped = true;
                break;
            }
        }
        assertThat(databaseStopped).isTrue();

        mvc.perform(post("/api/v1/ai/assistant/charts")
                        .with(isolatedChartClientAddress())
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(chartIntentBody(snapshotId, AiChartIntent.ChartType.DISTRIBUTION,
                                AiChartIntent.ChartMetric.SCORE_DISTRIBUTION, AiChartIntent.ChartGroup.TERM)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AUTH_STATE_UNAVAILABLE"))
                .andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(post("/api/v1/ai/assistant/stream")
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"conversationId\":\"" + conversationId + "\",\"clientRequestId\":\"mysql-down\","
                                + "\"message\":\"GPA如何计算\",\"consentToExternalProcessing\":true}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AUTH_STATE_UNAVAILABLE"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    private void assertChartIntent(CurrentUser actor, AiChartIntent.ChartType chartType,
            AiChartIntent.ChartMetric metric, AiChartIntent.ChartGroup group, long recordCount,
            List<String> expectedCategories) throws Exception {
        if ("ADMIN".equals(actor.role())) actor = syntheticAdminForChart();
        String token = jwt.issue(actor);
        String snapshotId = chartSnapshot(token);
        var response = mvc.perform(post("/api/v1/ai/assistant/charts")
                        .with(isolatedChartClientAddress())
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(chartIntentBody(snapshotId, chartType, metric, group)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chartId").exists())
                .andExpect(jsonPath("$.data.datasetId").exists())
                .andExpect(jsonPath("$.data.scopeLabel").exists())
                .andExpect(jsonPath("$.data.categories").isArray())
                .andExpect(jsonPath("$.data.series[0].recordCounts").isArray())
                .andExpect(jsonPath("$.data.series[0].studentCounts").isArray())
                .andExpect(jsonPath("$.data.series[0].values").isArray())
                .andReturn();
        String body = response.getResponse().getContentAsString();
        assertThat((List<String>) com.jayway.jsonpath.JsonPath.read(body, "$.data.categories"))
                .containsExactlyElementsOf(expectedCategories);
        List<Number> counts = com.jayway.jsonpath.JsonPath.read(body, "$.data.series[0].recordCounts");
        assertThat(counts.stream().mapToLong(Number::longValue).sum()).isEqualTo(recordCount);
    }

    private void assertChartIntentRejected(CurrentUser actor, AiChartIntent.ChartType chartType,
            AiChartIntent.ChartMetric metric, AiChartIntent.ChartGroup group, String expectedCode) throws Exception {
        if ("ADMIN".equals(actor.role())) actor = syntheticAdminForChart();
        String token = jwt.issue(actor);
        String snapshotId = chartSnapshot(token);
        mvc.perform(post("/api/v1/ai/assistant/charts")
                        .with(isolatedChartClientAddress())
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(chartIntentBody(snapshotId, chartType, metric, group)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(expectedCode))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    private String fetchSummaryBody(String token, Map<String, String> filters) throws Exception {
        var request = get("/api/v1/ai/assistant/summary").header("Authorization", "Bearer " + token);
        filters.forEach((key, value) -> request.param(key, value));
        return mvc.perform(request).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
    }

    private void assertSummaryFilter(String token, Map<String, String> filters, long records,
            long students, Double arithmeticAverage) throws Exception {
        String body = fetchSummaryBody(token, filters);
        Map<String, Object> metrics = com.jayway.jsonpath.JsonPath.read(body, "$.data.metrics");
        assertThat(((Number) metrics.get("recordCount")).longValue()).isEqualTo(records);
        assertThat(((Number) metrics.get("studentCount")).longValue()).isEqualTo(students);
        if (arithmeticAverage == null) {
            assertThat(metrics.get("arithmeticAverage")).isNull();
            assertThat(metrics.get("weightedAverage")).isNull();
            assertThat(metrics.get("gpa")).isNull();
            assertThat(metrics.get("passRate")).isNull();
        } else {
            assertThat(((Number) metrics.get("arithmeticAverage")).doubleValue())
                    .isCloseTo(arithmeticAverage, org.assertj.core.data.Offset.offset(0.001));
        }
    }

    private void assertSummaryFilterUnavailable(String token, Map<String, String> filters) throws Exception {
        var request = get("/api/v1/ai/assistant/summary").header("Authorization", "Bearer " + token);
        filters.forEach((key, value) -> request.param(key, value));
        mvc.perform(request).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AI_TARGET_UNAVAILABLE"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    private String chartSnapshot(String token) throws Exception {
        return chartSnapshot(token, null);
    }

    private String chartSnapshot(String token, Long courseId) throws Exception {
        var request = get("/api/v1/ai/assistant/summary").header("Authorization", "Bearer " + token);
        if (courseId != null) request.param("courseId", courseId.toString());
        var response = mvc.perform(request)
                .andExpect(status().isOk()).andReturn();
        return com.jayway.jsonpath.JsonPath.read(response.getResponse().getContentAsString(), "$.data.snapshotId");
    }

    private CurrentUser syntheticAdminForChart() {
        long id = TEST_ADMIN_ID_SEQUENCE.getAndIncrement();
        db.update("INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role) VALUES(?,?,?,?,?,'ADMIN')",
                id, "synthetic-chart-admin-" + id, "synthetic-chart-admin-" + id, "not-a-login-hash", "Synthetic Chart Admin");
        return identity.currentUser(id);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor isolatedChartClientAddress() {
        int octet = 1 + Math.floorMod(TEST_CLIENT_ADDRESS_SEQUENCE.getAndIncrement(), 250);
        String address = "198.51.100." + octet;
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private static String chartIntentBody(String snapshotId, AiChartIntent.ChartType chartType,
            AiChartIntent.ChartMetric metric, AiChartIntent.ChartGroup group) {
        return "{\"snapshotId\":\"" + snapshotId + "\",\"chartType\":\"" + chartType
                + "\",\"metric\":\"" + metric + "\",\"groupBy\":\"" + group + "\"}";
    }

    @Test
    void aiOverviewToolUsesExactCurrentScopeAndOmitsIndividualRecords() throws Exception {
        String token = jwt.issue(teacher);
        var credential = AiCredentialReference.fromAuthenticatedClaims(teacher, jwt.parse(token));
        var callback = gradeOverviewTool.callback(teacher, credential);
        String overview = callback.call("{\"courseName\":\"Granted course\",\"termName\":\"Synthetic term 1\"}");
        assertThat(overview).contains("\"recordCount\":1", "\"studentCount\":1", "\"arithmeticAverage\":80.0",
                "已限定学期", "已限定课程", "课程1", "学期1")
                .doesNotContain("Synthetic term", "Granted course", "studentId", "student_id", "full_name");
        assertThat(callback.call("{\"courseName\":\"Other course\"}")).contains("查询未能完成")
                .doesNotContain("Other course", "Hidden");
    }

    @Test
    void nonexistentAndOutOfScopeObjectsAreIndistinguishableAcrossAllFilters() {
        for (long id : new long[]{42, 999999, -1}) unavailable(() -> queries.grades(teacher, id, null, null, null, 1, 20));
        for (long id : new long[]{12, 999999, -1}) unavailable(() -> queries.grades(teacher, null, null, id, null, 1, 20));
        for (long id : new long[]{22, 999999, -1}) unavailable(() -> queries.grades(teacher, null, null, null, id, 1, 20));
        unavailable(() -> queries.grades(teacher, null, 999999L, null, null, 1, 20));
    }

    @Test
    void emptyClassAssignmentsNeverBecomeAnUnrestrictedQuery() {
        db.update("DELETE FROM staff_class_scope WHERE staff_account_id IN (2,3)");
        for (var user : List.of(teacher, counselor)) {
            assertThat(ids(queries.grades(user, null, null, null, null, 1, 20))).isEmpty();
            assertThat(ids(queries.students(user, null, null, 1, 20))).isEmpty();
            assertThat(queries.overview(user, null, null, null).get("recordCount")).isEqualTo(0);
            for (var resource : ScopeResource.values()) assertThat(ids(queries.options(user, resource, null, 1, 20))).isEmpty();
            unavailable(() -> queries.studentDetail(user, 41L, 31L, null));
        }
    }

    @Test
    void teacherWithoutCoursesRetainsDirectoryButHasNoGradeFactsOrGradeOptions() {
        db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=2");
        assertThat(ids(queries.students(teacher, null, null, 1, 20))).containsExactly("41", "43");
        assertThat(ids(queries.grades(teacher, null, null, null, null, 1, 20))).isEmpty();
        assertThat(queries.overview(teacher, null, null, null).get("recordCount")).isEqualTo(0);
        assertThat(ids(queries.options(teacher, ScopeResource.COURSE, null, 1, 20))).isEmpty();
        assertThat(ids(queries.options(teacher, ScopeResource.TERM, null, 1, 20))).isEmpty();
    }

    @Test
    void authorizationChangesAndStudentTransferTakeEffectOnNextRead() {
        assertThat(ids(queries.grades(teacher, null, null, null, null, 1, 20))).hasSize(1);
        db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=2");
        mybatisSession.clearCache();
        assertThat(ids(queries.grades(teacher, null, null, null, null, 1, 20))).isEmpty();
        db.update("UPDATE student_profile SET class_id=12 WHERE id=41");
        mybatisSession.clearCache();
        unavailable(() -> queries.studentDetail(counselor, 41L, 31L, null));
        assertThat(ids(queries.grades(counselor, null, null, null, null, 1, 20))).isEmpty();
        unavailable(() -> queries.rankings(student, 11, 31L));
    }

    @Test
    void versionRoleAndStatusChangesRejectStaleIdentity() {
        db.update("UPDATE iam_account SET auth_version=auth_version+1 WHERE id=2");
        mybatisSession.clearCache();
        assertThat(assertThrows(ApiException.class, () -> queries.grades(teacher, null, null, null, null, 1, 20)).status().value()).isEqualTo(401);
        db.update("UPDATE iam_account SET role='COUNSELOR' WHERE id=2");
        mybatisSession.clearCache();
        assertThat(assertThrows(ApiException.class, () -> queries.students(teacher, null, null, 1, 20)).status().value()).isEqualTo(401);
        db.update("UPDATE iam_account SET status='DISABLED' WHERE id=3");
        mybatisSession.clearCache();
        assertThat(assertThrows(ApiException.class, () -> queries.overview(counselor, null, null, null)).status().value()).isEqualTo(401);
    }

    @Test
    void passwordChangeDuringBoundedAiWorkStopsWorkerBeforeReturningItsResult() throws Exception {
        db.update("UPDATE iam_account SET password_hash=? WHERE id=2", passwordEncoder.encode("TeacherPass!234"));
        String token = jwt.issue(teacher);
        AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(teacher, jwt.parse(token));

        TestTransaction.flagForCommit();
        TestTransaction.end();

        assertCredentialLossInterruptsWorker(credential,
                () -> identity.changePassword(teacher, "TeacherPass!234", "TeacherNewPass!234"), "password-change");
        CurrentUser currentTeacher = identity.currentUser(2);
        AiCredentialReference statusCredential = issueCredential(currentTeacher);
        assertCredentialLossInterruptsWorker(statusCredential,
                () -> identity.changeStatus(admin, 2, "DISABLED"), "account-disable");

        identity.changeStatus(admin, 2, "ACTIVE");
        CurrentUser reactivatedTeacher = identity.currentUser(2);
        AiCredentialReference roleCredential = issueCredential(reactivatedTeacher);
        assertCredentialLossInterruptsWorker(roleCredential,
                () -> identity.changeRole(admin, 2, "COUNSELOR"), "account-role-change");

        assertThat(db.queryForMap("SELECT role,status,must_change_password FROM iam_account WHERE id=2"))
                .containsEntry("role", "COUNSELOR").containsEntry("status", "ACTIVE")
                .containsEntry("must_change_password", false);
        cleanupCommittedConcurrencyFixture();
    }

    private AiCredentialReference issueCredential(CurrentUser actor) {
        return AiCredentialReference.fromAuthenticatedClaims(actor, jwt.parse(jwt.issue(actor)));
    }

    private void assertCredentialLossInterruptsWorker(AiCredentialReference credential, Runnable identityMutation,
            String requestId) throws Exception {
        CountDownLatch workerStarted = new CountDownLatch(1);
        CountDownLatch holdModelResponse = new CountDownLatch(1);
        AtomicBoolean workerInterrupted = new AtomicBoolean();
        CompletableFuture<String> pending = credentialExecutor.submit(credential, () -> {
            workerStarted.countDown();
            try {
                holdModelResponse.await();
                return "synthetic model answer must not be delivered";
            } catch (InterruptedException cancelled) {
                workerInterrupted.set(true);
                Thread.currentThread().interrupt();
                throw cancelled;
            }
        });
        assertThat(workerStarted.await(5, TimeUnit.SECONDS)).isTrue();

        identityMutation.run();

        ExecutionException rejected = assertThrows(ExecutionException.class,
                () -> pending.get(8, TimeUnit.SECONDS));
        assertThat(rejected.getCause()).isInstanceOf(ApiException.class);
        assertThat(((ApiException) rejected.getCause()).code()).isEqualTo("INVALID_CREDENTIALS");
        for (int attempt = 0; attempt < 50 && !workerInterrupted.get(); attempt++) Thread.sleep(20);
        assertThat(workerInterrupted).isTrue();
    }

    @Test
    void optionPagesUseStableStringIdsBusinessTermOrderAndLiteralKeywords() {
        var page = queries.options(admin, ScopeResource.TERM, null, 1, 1);
        assertThat(ids(page)).containsExactly("31");
        assertThat(page.get("total")).isEqualTo(2L);
        assertThat(ids(queries.options(admin, ScopeResource.TERM, null, 2, 1))).containsExactly("32");
        assertThat(ids(queries.options(teacher, ScopeResource.STUDENT, "%' OR 1=1 --", 1, 20))).isEmpty();
        assertThat(ids(queries.options(admin, ScopeResource.STUDENT, "%", 1, 20))).isEmpty();
        assertThat(ids(queries.options(teacher, ScopeResource.STUDENT, "Grade", 1, 20))).containsExactly("43");
    }

    @Test
    void allTermRankingIsBoundedInSqlAndStudentFilterDoesNotLoadClassmates() {
        var studentRows = new java.util.ArrayList<Object[]>();
        var termRows = new java.util.ArrayList<Object[]>();
        for (int i = 0; i < 100; i++) {
            studentRows.add(new Object[]{1000 + i, "SYN-RANK-" + i, "Synthetic Rank " + i});
            String year = String.format(java.util.Locale.ROOT, "%04d-%04d", 1800 + i, 1801 + i);
            termRows.add(new Object[]{1000 + i, "SYN-RANK-TERM-" + i, "Synthetic Term " + i, year});
        }
        db.batchUpdate("INSERT INTO student_profile(id,student_no,full_name,department_id,class_id,major) VALUES(?,?,?,10,11,'Synthetic')", studentRows);
        db.batchUpdate("INSERT INTO academic_term(id,code,name,academic_year,term_order) VALUES(?,?,?,?,1)", termRows);
        assertThat(gradeReads.scopedRankings(new edu.stusystem.mapper.grade.GradeReadMapper.RankingFilter("ADMIN", 1, null, 11, null), 3)).hasSize(3);
        assertThat(assertThrows(ApiException.class, () -> queries.rankings(admin, 11, null)).code()).isEqualTo("AI_LIMIT_EXCEEDED");
        assertThat(queries.rankings(student, 11, null)).hasSize(102).allMatch(row -> "41".equals(row.get("student_id")));
    }

    @Test
    void permissionRulesRequireAuthenticationAndIgnoreForgedActorAndRole() throws Exception {
        mvc.perform(get("/api/v1/ai/assistant/permissions")).andExpect(status().isUnauthorized());
        for (var user : List.of(admin, teacher, counselor, student)) {
            mvc.perform(get("/api/v1/ai/assistant/permissions").param("actorId", "1").param("role", "ADMIN")
                            .header("Authorization", "Bearer " + jwt.issue(user)))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.data.role").value(user.role()))
                    .andExpect(jsonPath("$.data.writeOperationsEnabled").value(List.of("ADMIN", "TEACHER").contains(user.role())))
                    .andExpect(jsonPath("$.data.passwordExpandsPermissions").value(false))
                    .andExpect(jsonPath("$.data.classIds").doesNotExist())
                    .andExpect(jsonPath("$.data.unavailableTargetMessage").value(QueryScopeGuard.TARGET_UNAVAILABLE_MESSAGE));
        }
    }

    @Test
    void permissionEndpointRejectsRevocationAndReportsCurrentEmptyAssignments() throws Exception {
        String token = jwt.issue(teacher);
        identity.revoke(teacher, jwt.parse(token));
        mvc.perform(get("/api/v1/ai/assistant/permissions").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        db.update("DELETE FROM staff_class_scope WHERE staff_account_id=2");
        mvc.perform(get("/api/v1/ai/assistant/permissions").header("Authorization", "Bearer " + jwt.issue(teacher)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.directoryScopeAvailable").value(false))
                .andExpect(jsonPath("$.data.gradeScopeAvailable").value(false))
                .andExpect(jsonPath("$.data.scopeNotice").value("当前账户暂无可查询范围，可联系管理员核查授权。"));
    }

    @Test
    void conversationRoutesBindOwnershipAndDeletePersistedHistory() throws Exception {
        String adminToken = jwt.issue(admin);
        String teacherToken = jwt.issue(teacher);
        var created = mvc.perform(post("/api/v1/ai/assistant/conversations")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.conversationId").exists())
                .andExpect(jsonPath("$.data.messageCount").value(0)).andReturn();
        String conversationId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.data.conversationId");
        mvc.perform(get("/api/v1/ai/assistant/conversations").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].conversationId").value(conversationId));
        // A new login for the same account receives a different jti but must still see the history.
        String secondAdminToken = jwt.issue(admin);
        mvc.perform(get("/api/v1/ai/assistant/conversations").header("Authorization", "Bearer " + secondAdminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].conversationId").value(conversationId));
        mvc.perform(get("/api/v1/ai/assistant/conversations/{id}", conversationId)
                        .header("Authorization", "Bearer " + secondAdminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.title").value("新会话"));
        var secondCredential = AiCredentialReference.fromAuthenticatedClaims(admin, jwt.parse(secondAdminToken));
        var continued = conversations.beginMessage(admin, secondCredential, UUID.fromString(conversationId),
                "second-login-message", "继续历史会话");
        assertThat(continued.sequence()).isEqualTo(1);
        mvc.perform(get("/api/v1/ai/assistant/conversations/{id}", conversationId).header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("AI_CONVERSATION_UNAVAILABLE"));
        mvc.perform(delete("/api/v1/ai/assistant/conversations/{id}", conversationId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.deleted").value(true));
        mvc.perform(get("/api/v1/ai/assistant/conversations/{id}", conversationId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void scopedHistoryAnswerIsReplayedOnlyWhileCurrentScopeMatches() throws Exception {
        String teacherToken = jwt.issue(teacher);
        var credential = AiCredentialReference.fromAuthenticatedClaims(teacher, jwt.parse(teacherToken));
        var conversation = conversations.create(teacher, credential);
        var message = conversations.beginMessage(teacher, credential, conversation.id(), "scope-replay",
                "查询当前授权范围内学生的成绩平均分");
        assertThat(conversations.claimMessage(teacher, credential, conversation.id(), message.id())).isTrue();
        var snapshot = queryScopes.open(teacher);
        String scopeHash = edu.stusystem.service.common.ai.AiScopeFingerprint.of(snapshot.user(), snapshot.keys());
        conversations.completeMessage(teacher, credential, conversation.id(), message.id(),
                "当前授权范围内学生的成绩平均分为 80 分。", scopeHash);

        mvc.perform(get("/api/v1/ai/assistant/conversations/{id}", conversation.id())
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.messages[0].responseText").value("当前授权范围内学生的成绩平均分为 80 分。"))
                .andExpect(jsonPath("$.data.messages[0].responseHidden").doesNotExist());

        db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=2 AND course_id=21");
        mybatisSession.clearCache();
        mvc.perform(get("/api/v1/ai/assistant/conversations/{id}", conversation.id())
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.messages[0].responseText").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.messages[0].responseHidden").value(true));
    }

    @Test
    void singleStudentChartBlockKeepsStudentScopeForHistoryRequery() {
        db.update("INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) VALUES"
                + "(104,41,21,32,3,'EXAM',90,4,1)");
        mybatisSession.clearCache();
        CurrentUser chartAdmin = syntheticAdminForChart();
        String token = jwt.issue(chartAdmin);
        var credential = AiCredentialReference.fromAuthenticatedClaims(chartAdmin, jwt.parse(token));
        var conversation = conversations.create(chartAdmin, credential);
        var message = conversations.beginMessage(chartAdmin, credential, conversation.id(),
                "student-line-history", "测试学生的成绩给我折线图");
        var snapshot = summarySnapshots.create(chartAdmin, credential, null, null, null, 41L);
        var intent = new AiChartIntent(snapshot.snapshotId(), AiChartIntent.ChartType.LINE,
                AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE, AiChartIntent.ChartGroup.TERM);
        var spec = aiCharts.createForAssistant(chartAdmin, credential, intent);
        chartHistory.save(chartAdmin, credential, conversation.id(), message.id(), spec, intent, 41L);

        var block = chartBlocks.findOwned(conversation.id(), spec.chartId(), chartAdmin.id()).orElseThrow();
        assertThat(block.studentId()).isEqualTo(41L);
        var refreshed = chartHistory.refresh(chartAdmin, credential, conversation.id(), spec.chartId(), "198.51.100.250");
        assertThat(refreshed.chartType()).isEqualTo(AiChartIntent.ChartType.LINE);
        assertThat(refreshed.scopeLabel()).contains("指定学生");
        assertThat(refreshed.categories()).containsExactly("Synthetic term 1", "Synthetic term 2");
    }

    @Test
    void historicalChartIntentIsOwnerBoundRequeriedAndCascadesOnConversationDelete() throws Exception {
        CurrentUser chartAdmin = syntheticAdminForChart();
        String adminToken = jwt.issue(chartAdmin);
        var credential = AiCredentialReference.fromAuthenticatedClaims(chartAdmin, jwt.parse(adminToken));
        var conversation = conversations.create(chartAdmin, credential);
        var message = conversations.beginMessage(chartAdmin, credential, conversation.id(),
                "chart-history", "请绘制成绩分布图");
        UUID blockId = UUID.randomUUID();
        assertThat(chartBlocks.insert(blockId, conversation.id(), message.id(), 1,
                AiChartIntent.ChartType.DISTRIBUTION, AiChartIntent.ChartMetric.SCORE_DISTRIBUTION,
                AiChartIntent.ChartGroup.TERM)).isTrue();

        mvc.perform(get("/api/v1/ai/assistant/conversations/{id}", conversation.id())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.messages[0].chartBlocks[0].blockId").value(blockId.toString()));

        String teacherToken = jwt.issue(teacher);
        mvc.perform(get("/api/v1/ai/assistant/conversations/{id}/charts/{blockId}", conversation.id(), blockId)
                        .with(isolatedChartClientAddress())
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isNotFound());

        var refreshed = mvc.perform(get("/api/v1/ai/assistant/conversations/{id}/charts/{blockId}", conversation.id(), blockId)
                        .with(isolatedChartClientAddress())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chartId").exists())
                .andExpect(jsonPath("$.data.datasetId").exists())
                .andReturn();
        String refreshedChartId = com.jayway.jsonpath.JsonPath.read(
                refreshed.getResponse().getContentAsString(), "$.data.chartId");
        assertThat(refreshedChartId).isNotEqualTo(blockId.toString());

        TestTransaction.flagForCommit();
        TestTransaction.end();
        boolean fixtureNeedsCleanup = true;
        try {
            db.update("UPDATE ai_conversation SET expires_at=DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 SECOND) WHERE id=?",
                    conversation.id().toString());
            var expiredConversation = rawJsonGet("/api/v1/ai/assistant/conversations/" + conversation.id(), adminToken);
            assertThat(expiredConversation.statusCode()).isEqualTo(410);
            assertThat(com.jayway.jsonpath.JsonPath.<String>read(expiredConversation.body(), "$.code"))
                    .isEqualTo("AI_CONVERSATION_EXPIRED");
            var expiredChart = rawJsonGet("/api/v1/ai/assistant/conversations/" + conversation.id()
                    + "/charts/" + blockId, adminToken);
            assertThat(expiredChart.statusCode()).isEqualTo(410);
            assertThat(com.jayway.jsonpath.JsonPath.<String>read(expiredChart.body(), "$.code"))
                    .isEqualTo("AI_CONVERSATION_EXPIRED");

            conversations.delete(chartAdmin, credential, conversation.id());
            assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_chart_block WHERE id=?", Integer.class, blockId.toString())).isZero();
            cleanupCommittedConcurrencyFixture();
            fixtureNeedsCleanup = false;
        } finally {
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            if (fixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
        }
    }

    @Test
    void historicalChartRefreshUsesEachRolesCurrentScopeAndStopsAfterTeacherGrantRevocation() throws Exception {
        List<CurrentUser> actors = List.of(syntheticAdminForChart(), teacher, counselor, student);
        long[] expectedRecordCounts = {3, 1, 2, 2};
        long[][] expectedBeforeFactChange = {
                {0, 1, 0, 1, 1},
                {0, 0, 0, 1, 0},
                {0, 0, 0, 1, 1},
                {0, 0, 0, 1, 1}
        };
        long[][] expectedAfterFactChange = {
                {1, 1, 0, 0, 1},
                {1, 0, 0, 0, 0},
                {1, 0, 0, 0, 1},
                {1, 0, 0, 0, 1}
        };
        List<HistoricalChartRead> historicalReads = new ArrayList<>();
        UUID teacherConversationId = null;
        UUID teacherBlockId = null;
        String teacherToken = null;

        for (int i = 0; i < actors.size(); i++) {
            CurrentUser actor = actors.get(i);
            String token = jwt.issue(actor);
            var credential = AiCredentialReference.fromAuthenticatedClaims(actor, jwt.parse(token));
            var conversation = conversations.create(actor, credential);
            var message = conversations.beginMessage(actor, credential, conversation.id(),
                    "role-chart-history-" + actor.role(), "绘制当前范围的成绩分布");
            UUID blockId = UUID.randomUUID();
            assertThat(chartBlocks.insert(blockId, conversation.id(), message.id(), 1,
                    AiChartIntent.ChartType.DISTRIBUTION, AiChartIntent.ChartMetric.SCORE_DISTRIBUTION,
                    AiChartIntent.ChartGroup.TERM)).isTrue();

            var response = mvc.perform(get("/api/v1/ai/assistant/conversations/{id}/charts/{blockId}",
                            conversation.id(), blockId)
                            .with(isolatedChartClientAddress())
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk()).andReturn();
            List<Number> counts = com.jayway.jsonpath.JsonPath.read(
                    response.getResponse().getContentAsString(), "$.data.series[0].recordCounts");
            assertThat(counts.stream().mapToLong(Number::longValue).sum()).isEqualTo(expectedRecordCounts[i]);
            assertThat(counts.stream().mapToLong(Number::longValue).toArray()).containsExactly(expectedBeforeFactChange[i]);
            historicalReads.add(new HistoricalChartRead(token, conversation.id(), blockId,
                    com.jayway.jsonpath.JsonPath.read(response.getResponse().getContentAsString(), "$.data.chartId"),
                    com.jayway.jsonpath.JsonPath.read(response.getResponse().getContentAsString(), "$.data.datasetId")));

            if (actor.role().equals("TEACHER")) {
                teacherConversationId = conversation.id();
                teacherBlockId = blockId;
                teacherToken = token;
            }
        }

        TestTransaction.flagForCommit();
        TestTransaction.end();
        boolean fixtureNeedsCleanup = true;
        try {
            db.update("UPDATE grade_record SET score_value=59,grade_point=0 WHERE id=101");
            for (int index = 0; index < historicalReads.size(); index++) {
                HistoricalChartRead old = historicalReads.get(index);
                var response = rawJsonGet("/api/v1/ai/assistant/conversations/" + old.conversationId()
                        + "/charts/" + old.blockId(), old.token());
                assertThat(response.statusCode()).isEqualTo(200);
                List<Number> counts = com.jayway.jsonpath.JsonPath.read(response.body(), "$.data.series[0].recordCounts");
                assertThat(counts.stream().mapToLong(Number::longValue).toArray()).containsExactly(expectedAfterFactChange[index]);
                assertThat(com.jayway.jsonpath.JsonPath.<String>read(response.body(), "$.data.chartId")).isNotEqualTo(old.chartId());
                assertThat(com.jayway.jsonpath.JsonPath.<String>read(response.body(), "$.data.datasetId")).isNotEqualTo(old.datasetId());
                assertThat(counts.stream().mapToLong(Number::longValue).sum()).isEqualTo(expectedRecordCounts[index]);
            }

            db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=2");
            var revokedTeacherChart = rawJsonGet("/api/v1/ai/assistant/conversations/" + teacherConversationId
                    + "/charts/" + teacherBlockId, teacherToken);
            assertThat(revokedTeacherChart.statusCode()).isEqualTo(400);
            assertThat(com.jayway.jsonpath.JsonPath.<String>read(revokedTeacherChart.body(), "$.code"))
                    .isEqualTo("AI_CHART_INSUFFICIENT_DATA");
            cleanupCommittedConcurrencyFixture();
            fixtureNeedsCleanup = false;
        } finally {
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            if (fixtureNeedsCleanup) cleanupCommittedConcurrencyFixture();
        }
    }

    private record HistoricalChartRead(String token, UUID conversationId, UUID blockId, String chartId, String datasetId) {}

    @Test
    void chatStreamRequiresConsentAndDisabledProviderDoesNotPersistOrQueryAnything() throws Exception {
        mvc.perform(post("/api/v1/ai/assistant/stream").contentType("application/json")
                        .content("{\"conversationId\":\"" + UUID.randomUUID() + "\",\"clientRequestId\":\"anon\",\"message\":\"GPA如何计算\",\"consentToExternalProcessing\":true}"))
                .andExpect(status().isUnauthorized());

        String token = "Bearer " + jwt.issue(admin);
        var created = mvc.perform(post("/api/v1/ai/assistant/conversations").header("Authorization", token))
                .andExpect(status().isOk()).andReturn();
        String conversationId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.data.conversationId");

        mvc.perform(post("/api/v1/ai/assistant/stream").header("Authorization", token).contentType("application/json")
                        .content("{\"conversationId\":\"" + conversationId + "\",\"clientRequestId\":\"no-consent\",\"message\":\"GPA如何计算\",\"consentToExternalProcessing\":false}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AI_CONSENT_REQUIRED"));

        mvc.perform(post("/api/v1/ai/assistant/stream").header("Authorization", token).contentType("application/json")
                        .content("{\"conversationId\":\"" + conversationId + "\",\"clientRequestId\":\"grades\",\"message\":\"查询我的成绩\",\"consentToExternalProcessing\":true}"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AI_DISABLED"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class)).isZero();

        mvc.perform(post("/api/v1/ai/assistant/stream").header("Authorization", token).contentType("application/json")
                        .content("{\"conversationId\":\"" + conversationId + "\",\"clientRequestId\":\"generic\",\"message\":\"GPA 如何计算？\",\"consentToExternalProcessing\":true}"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AI_DISABLED"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ai_message", Integer.class)).isZero();
    }

    @Test
    void servletAsyncRedispatchCanCompleteAnAlreadyAuthorizedSseRequest() throws Exception {
        mvc.perform(post("/api/v1/ai/assistant/stream")
                        .with(request -> { request.setDispatcherType(DispatcherType.ASYNC); return request; })
                        .contentType("application/json")
                        .content("{\"conversationId\":\"" + UUID.randomUUID() + "\",\"clientRequestId\":\"async-dispatch\",\"message\":\"GPA 如何计算？\",\"consentToExternalProcessing\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AI_CONSENT_REQUIRED"));
    }

    @Test
    void messageClaimAndTerminalTransitionAreAtomicAndIdempotent() {
        String token = jwt.issue(admin);
        var credential = AiCredentialReference.fromAuthenticatedClaims(admin, jwt.parse(token));
        var conversation = conversations.create(admin, credential);
        var first = conversations.beginMessage(admin, credential, conversation.id(), "idempotent-request", "GPA 如何计算？");
        assertThat(conversations.claimMessage(admin, credential, conversation.id(), first.id())).isTrue();
        assertThat(conversations.claimMessage(admin, credential, conversation.id(), first.id())).isFalse();
        conversations.finishMessage(credential, conversation.id(), first.id(), AiMessageStatus.COMPLETED);
        assertThat(db.queryForObject("SELECT status FROM ai_message WHERE id=?", String.class, first.id().toString())).isEqualTo("COMPLETED");
        var duplicate = conversations.beginMessage(admin, credential, conversation.id(), "idempotent-request", "GPA 如何计算？");
        assertThat(duplicate.id()).isEqualTo(first.id());
        assertThat(conversations.claimMessage(admin, credential, conversation.id(), duplicate.id())).isFalse();
    }

    private static void unavailable(Runnable action) {
        var error = assertThrows(ApiException.class, action::run);
        assertThat(error.status().value()).isEqualTo(404);
        assertThat(error.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
        assertThat(error.getMessage()).isEqualTo("该对象不存在或不在你的可访问范围");
    }
    private static List<Object> ids(Map<String, Object> page) { return rowIds(page.get("items")); }
    @SuppressWarnings("unchecked")
    private static List<Object> rowIds(Object rows) { return ((List<Map<String, Object>>) rows).stream().map(row -> row.get("id")).toList(); }
}
