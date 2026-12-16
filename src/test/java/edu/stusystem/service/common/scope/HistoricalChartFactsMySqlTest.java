package edu.stusystem.service.common.scope;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.ai.AiConversationService;
import edu.stusystem.dto.ai.AiChartIntent;
import edu.stusystem.mapper.ai.AiChartBlockRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "AI_MYSQL_TEST_URL", matches = "jdbc:mysql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/stu_ai_test_[A-Za-z0-9_]+(?:\\?.*)?")
class HistoricalChartFactsMySqlTest {
    private static final String URL = System.getenv("AI_MYSQL_TEST_URL");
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

    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired AiConversationService conversations;
    @Autowired AiChartBlockRepository chartBlocks;

    @Test
    void historicalChartRefreshRequeriesCommittedGradeChanges() throws Exception {
        long suffix = Math.abs(UUID.randomUUID().getLeastSignificantBits() % 1_000_000_000L) + 1_000_000_000L;
        long accountId = suffix;
        long departmentId = suffix;
        long classId = suffix;
        long termId = suffix;
        long courseId = suffix;
        long studentId = suffix;
        long gradeId = suffix;
        UUID conversationId = null;
        UUID blockId = null;
        String token = null;
        try {
            db.update("INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role) VALUES(?,?,?,'not-a-login-hash','AI chart test','ADMIN')",
                    accountId, "ai-chart-" + suffix, "ai-chart-" + suffix);
            db.update("INSERT INTO academic_department(id,name) VALUES(?,?)", departmentId, "AI chart test " + suffix);
            db.update("INSERT INTO academic_class(id,name,entry_year,department_id) VALUES(?,?,2026,?)", classId, "AI chart test " + suffix, departmentId);
            db.update("INSERT INTO academic_term(id,code,name,academic_year,term_order) VALUES(?,?,?,'2026-2027',1)",
                    termId, "AI-CHART-" + suffix, "AI chart test term " + suffix);
            db.update("INSERT INTO course_catalog(id,name,default_credits,department_id) VALUES(?,?,3,?)", courseId, "AI chart test " + suffix, departmentId);
            db.update("INSERT INTO student_profile(id,student_no,full_name,department_id,class_id,major) VALUES(?,?,?, ?,?,'Synthetic')",
                    studentId, "AI-CHART-" + suffix, "AI chart test " + suffix, departmentId, classId);
            db.update("INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) VALUES(?,?,?,?,3,'EXAM',80,3,?)",
                    gradeId, studentId, courseId, termId, accountId);

            CurrentUser admin = new CurrentUser(accountId, "ai-chart-" + suffix, "AI chart test", "ADMIN", 0, null);
            token = jwt.issue(admin);
            var credential = AiCredentialReference.fromAuthenticatedClaims(admin, jwt.parse(token));
            var conversation = conversations.create(admin, credential);
            conversationId = conversation.id();
            var message = conversations.beginMessage(admin, credential, conversationId, "changed-grade-facts", "请绘制成绩分布图");
            blockId = UUID.randomUUID();
            assertThat(chartBlocks.insert(blockId, conversationId, message.id(), 1,
                    AiChartIntent.ChartType.DISTRIBUTION, AiChartIntent.ChartMetric.SCORE_DISTRIBUTION,
                    AiChartIntent.ChartGroup.TERM)).isTrue();

            var before = mvc.perform(get("/api/v1/ai/assistant/conversations/{id}/charts/{blockId}", conversationId, blockId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk()).andReturn();
            List<Number> initialCounts = com.jayway.jsonpath.JsonPath.read(
                    before.getResponse().getContentAsString(), "$.data.series[0].recordCounts");
            assertThat(initialCounts.stream().mapToLong(Number::longValue).sum()).isEqualTo(1);
            assertThat(initialCounts.get(3).longValue()).isEqualTo(1);

            db.update("UPDATE grade_record SET score_value=75,grade_point=2.5 WHERE id=?", gradeId);
            var after = mvc.perform(get("/api/v1/ai/assistant/conversations/{id}/charts/{blockId}", conversationId, blockId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk()).andReturn();
            List<Number> refreshedCounts = com.jayway.jsonpath.JsonPath.read(
                    after.getResponse().getContentAsString(), "$.data.series[0].recordCounts");
            assertThat(refreshedCounts.stream().mapToLong(Number::longValue).sum()).isEqualTo(1);
            assertThat(refreshedCounts.get(2).longValue()).isEqualTo(1);
            assertThat(refreshedCounts.get(4).longValue()).isZero();
            assertThat((String) com.jayway.jsonpath.JsonPath.read(after.getResponse().getContentAsString(), "$.data.chartId"))
                    .isNotEqualTo((String) com.jayway.jsonpath.JsonPath.read(before.getResponse().getContentAsString(), "$.data.chartId"));
        } finally {
            if (conversationId != null) db.update("DELETE FROM ai_conversation WHERE id=?", conversationId.toString());
            db.update("DELETE FROM grade_record WHERE id=?", gradeId);
            db.update("DELETE FROM student_profile WHERE id=?", studentId);
            db.update("DELETE FROM course_catalog WHERE id=?", courseId);
            db.update("DELETE FROM academic_term WHERE id=?", termId);
            db.update("DELETE FROM academic_class WHERE id=?", classId);
            db.update("DELETE FROM academic_department WHERE id=?", departmentId);
            db.update("DELETE FROM iam_account WHERE id=?", accountId);
        }
    }
}
