package edu.stusystem.service.common.scope;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.ai.AiConversationService;
import edu.stusystem.service.common.ai.AiWriteDraftService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "AI_MYSQL_TEST_URL", matches = "jdbc:mysql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/stu_ai_test_[A-Za-z0-9_]+(?:\\?.*)?")
class AiGradeWriteRollbackMySqlTest {
    private static final String URL = System.getenv("AI_MYSQL_TEST_URL");

    @DynamicPropertySource
    static void isolatedProperties(DynamicPropertyRegistry properties) {
        String redisPort = System.getenv("AI_REDIS_TEST_PORT");
        properties.add("spring.datasource.url", () -> URL);
        properties.add("spring.datasource.username", () -> System.getenv("AI_MYSQL_TEST_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("AI_MYSQL_TEST_PASSWORD"));
        properties.add("spring.data.redis.host", () -> "127.0.0.1");
        properties.add("spring.data.redis.port", () -> redisPort);
        properties.add("security.jwt.secret", () -> "synthetic-ai-write-rollback-secret-at-least-32-bytes");
        properties.add("ai.assistant.enabled", () -> "false");
        properties.add("ai.assistant.api-key", () -> "");
    }

    @Autowired JdbcTemplate db;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JwtService jwt;
    @Autowired AiConversationService conversations;
    @Autowired AiWriteDraftService drafts;

    @Test
    void gradeFactAndOneTimeConfirmationRollbackTogetherWhenDerivedRankingFails() {
        long suffix = Math.abs(UUID.randomUUID().getLeastSignificantBits() % 1_000_000_000L) + 1_000_000_000L;
        long accountId = suffix, departmentId = suffix, classId = suffix, termId = suffix,
                courseId = suffix, studentId = suffix;
        String trigger = "ai_write_fail_rank_" + suffix;
        UUID conversationId = null;
        UUID draftId = null;
        String confirmationToken = null;
        try {
            db.update("INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role) VALUES(?,?,?,?,?,'TEACHER')",
                    accountId, "ai-write-" + suffix, "ai-write-" + suffix,
                    passwordEncoder.encode("TeacherPass!234"), "Synthetic Teacher");
            db.update("INSERT INTO academic_department(id,name) VALUES(?,?)", departmentId, "AI write department " + suffix);
            db.update("INSERT INTO academic_class(id,name,entry_year,department_id) VALUES(?,?,2026,?)",
                    classId, "AI write class " + suffix, departmentId);
            db.update("INSERT INTO academic_term(id,code,name,academic_year,term_order) VALUES(?,?,?,'2026-2027',1)",
                    termId, "AI-WRITE-" + suffix, "AI write term " + suffix);
            db.update("INSERT INTO course_catalog(id,name,default_credits,department_id) VALUES(?,?,3,?)",
                    courseId, "AI write course " + suffix, departmentId);
            db.update("INSERT INTO student_profile(id,student_no,full_name,department_id,class_id,major) VALUES(?,?,?,?,?,'Synthetic')",
                    studentId, "AI-WRITE-" + suffix, "Visible Test Student", departmentId, classId);
            db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(?,?)", accountId, classId);
            db.update("INSERT INTO teacher_course_scope(teacher_account_id,course_id) VALUES(?,?)", accountId, courseId);

            CurrentUser actor = new CurrentUser(accountId, "ai-write-" + suffix, "Synthetic Teacher", "TEACHER", 0, null);
            String bearer = jwt.issue(actor);
            AiCredentialReference credential = AiCredentialReference.fromAuthenticatedClaims(actor, jwt.parse(bearer));
            var conversation = conversations.create(actor, credential);
            conversationId = conversation.id();
            Map<String, Object> preview = drafts.prepare(actor, credential, conversationId, "GRADE_CREATE",
                    Map.of("studentId", Long.toString(studentId), "courseId", Long.toString(courseId),
                            "termId", Long.toString(termId), "score", "88", "assessmentType", "EXAM"));
            draftId = UUID.fromString(preview.get("draftId").toString());
            assertThat(db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='AI_WRITE_DRAFT_PREPARE' ORDER BY id DESC LIMIT 1",String.class,accountId)).isEqualTo("SUCCESS");
            confirmationToken = drafts.confirm(actor, credential, draftId, "TeacherPass!234")
                    .get("confirmationToken").toString();
            assertThat(db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='AI_WRITE_CONFIRM' ORDER BY id DESC LIMIT 1",String.class,accountId)).isEqualTo("SUCCESS");
            assertThat(db.queryForObject("SELECT target_id FROM audit_event WHERE actor_id=? AND action='AI_WRITE_CONFIRM' ORDER BY id DESC LIMIT 1",String.class,accountId)).isEqualTo(draftId.toString());
            assertThat(db.queryForObject("SELECT CONCAT_WS('|',actor_name,role,action,target_type,COALESCE(target_id,''),outcome,COALESCE(error_code,''),trace_id) FROM audit_event WHERE actor_id=? AND action='AI_WRITE_CONFIRM' ORDER BY id DESC LIMIT 1",String.class,accountId)).doesNotContain(confirmationToken);

            db.execute("CREATE TRIGGER " + trigger + " BEFORE INSERT ON class_term_ranking FOR EACH ROW "
                    + "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic derived ranking failure'");
            UUID confirmedDraftId = draftId;
            String oneTimeToken = confirmationToken;
            try {
                assertThrows(RuntimeException.class,
                        () -> drafts.execute(actor, credential, confirmedDraftId, oneTimeToken, "write-rollback"));
            } finally {
                db.execute("DROP TRIGGER IF EXISTS " + trigger);
            }
            assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=?", Integer.class, studentId)).isZero();
            assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class, confirmedDraftId.toString()))
                    .isEqualTo("ACTIVE");
            assertThat(db.queryForObject("SELECT state FROM ai_write_draft WHERE id=?", String.class, confirmedDraftId.toString()))
                    .isEqualTo("CONFIRMED");
            assertThat(db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='AI_WRITE_EXECUTE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",String.class,accountId)).isEqualTo("FAILURE");
            assertThat(db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='AI_WRITE_EXECUTE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",String.class,accountId)).isEqualTo("OPERATION_FAILED");
            assertThat(db.queryForObject("SELECT target_id FROM audit_event WHERE actor_id=? AND action='AI_WRITE_EXECUTE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",String.class,accountId)).isEqualTo(confirmedDraftId.toString());

            assertThat(drafts.execute(actor, credential, confirmedDraftId, oneTimeToken, "write-rollback").get("created"))
                    .isEqualTo(true);
            assertThat(db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='AI_WRITE_EXECUTE' AND outcome='SUCCESS' ORDER BY id DESC LIMIT 1",String.class,accountId)).isEqualTo("SUCCESS");
            assertThat(db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=?", Integer.class, studentId)).isEqualTo(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE student_id=? AND term_id=?",
                    Integer.class, studentId, termId)).isEqualTo(1);
            assertThat(db.queryForObject("SELECT state FROM ai_confirmation WHERE draft_id=?", String.class, confirmedDraftId.toString()))
                    .isEqualTo("CONSUMED");
        } finally {
            db.execute("DROP TRIGGER IF EXISTS " + trigger);
            if (conversationId != null) db.update("DELETE FROM ai_conversation WHERE id=?", conversationId.toString());
            if (studentId > 0) {
                db.update("DELETE FROM grade_record WHERE student_id=?", studentId);
                db.update("DELETE FROM student_term_summary WHERE student_id=?", studentId);
                db.update("DELETE FROM class_term_ranking WHERE student_id=?", studentId);
                db.update("DELETE FROM student_profile WHERE id=?", studentId);
            }
            db.update("DELETE FROM staff_class_scope WHERE staff_account_id=?", accountId);
            db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=?", accountId);
            db.update("DELETE FROM course_catalog WHERE id=?", courseId);
            db.update("DELETE FROM academic_term WHERE id=?", termId);
            db.update("DELETE FROM academic_class WHERE id=?", classId);
            db.update("DELETE FROM academic_department WHERE id=?", departmentId);
            db.update("DELETE FROM iam_account WHERE id=?", accountId);
        }
    }
}
