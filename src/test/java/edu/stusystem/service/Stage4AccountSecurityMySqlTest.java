package edu.stusystem.service;

import edu.stusystem.StudentSystemApplication;

import edu.stusystem.service.admin.AccountImportService;
import edu.stusystem.service.common.avatar.AvatarMetadataService;
import edu.stusystem.service.common.avatar.AvatarImageValidator;
import edu.stusystem.service.common.avatar.AvatarService;
import edu.stusystem.service.common.avatar.AvatarStorageProperties;
import edu.stusystem.service.common.identity.AtomicRateLimitService;
import edu.stusystem.service.common.identity.IdentityService;
import edu.stusystem.service.teacher.GradeImportService;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import java.io.ByteArrayOutputStream;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.ByteBuffer;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.CRC32;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".*stu_stage4_test.*")
class Stage4AccountSecurityMySqlTest {
    private static final String URL = System.getenv("MYSQL_TEST_URL");
    private static final String FIXTURE_GUARD = "jdbc:mysql://[^/]+/stu_stage4_test(?:_[A-Za-z0-9]+)*(?:\\?.*)?";
    private static final String REDIS_HOST = System.getenv().getOrDefault("REDIS_TEST_HOST", "127.0.0.1");
    private static final String REDIS_PORT = System.getenv().getOrDefault("REDIS_TEST_PORT", "6379");

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        if (URL == null || !URL.matches(FIXTURE_GUARD)) {
            throw new IllegalStateException("MYSQL_TEST_URL must target a dedicated stu_stage4_test database");
        }
        registry.add("spring.datasource.url", () -> URL);
        registry.add("spring.datasource.username", () -> System.getenv("MYSQL_TEST_USERNAME"));
        registry.add("spring.datasource.password", () -> System.getenv("MYSQL_TEST_PASSWORD"));
        registry.add("security.jwt.secret", () -> "stage-4-integration-secret-at-least-32-bytes");
        registry.add("spring.data.redis.host", () -> REDIS_HOST);
        registry.add("spring.data.redis.port", () -> REDIS_PORT);
    }

    @Autowired JdbcTemplate db;
    @Autowired IdentityService identity;
    @Autowired JwtService jwt;
    @Autowired PasswordEncoder passwords;
    @Autowired MockMvc mvc;
    @Autowired AtomicRateLimitService rateLimits;
    @Autowired StringRedisTemplate redis;
    @Autowired AccountImportService accountImports;
    @Autowired GradeImportService gradeImports;
    @Autowired AvatarService avatars;
    @Autowired AvatarMetadataService avatarMetadata;
    @Autowired AvatarStorageProperties avatarProperties;

    private long adminId;
    private long teacherId;
    private long studentId;
    private long studentAccountId;
    private long classId;
    private long courseId;
    private long termId;

    @BeforeEach
    void seedDedicatedSchema() {
        db.update("DELETE FROM avatar_cleanup_job");
        db.update("DELETE FROM avatar_asset");
        db.update("UPDATE student_profile SET account_id=NULL");
        db.update("UPDATE iam_account SET student_id=NULL");
        db.update("DELETE FROM token_revocation");
        db.update("DELETE FROM grade_record");
        db.update("DELETE FROM student_term_summary");
        db.update("DELETE FROM class_term_ranking");
        db.update("DELETE FROM student_profile");
        db.update("DELETE FROM staff_class_scope");
        db.update("DELETE FROM teacher_course_scope");
        db.update("DELETE FROM audit_event");
        db.update("DELETE FROM iam_account");
        db.update("DELETE FROM course_catalog");
        db.update("DELETE FROM academic_term");
        db.update("DELETE FROM academic_class");
        db.update("DELETE FROM academic_department");

        adminId = insertAccount("stage4-admin", "admin", "ADMIN", "AdminPass!234");
        insertAccount("stage4-admin-two", "admin-two", "ADMIN", "OtherAdmin!234");
        teacherId = insertAccount("stage4-teacher", "teacher", "TEACHER", "TeacherPass!234");
        db.update("INSERT INTO academic_department(name) VALUES('Stage 4 Test Department')");
        long departmentId = db.queryForObject("SELECT id FROM academic_department WHERE name='Stage 4 Test Department'", Long.class);
        db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES('Stage 4 Test Class',2099,?)", departmentId);
        classId = db.queryForObject("SELECT id FROM academic_class WHERE name='Stage 4 Test Class'", Long.class);
        db.update("INSERT INTO course_catalog(name,default_credits,department_id) VALUES('Stage 4 Test Course',3,?)", departmentId);
        courseId = db.queryForObject("SELECT id FROM course_catalog WHERE name='Stage 4 Test Course'", Long.class);
        db.update("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES('stage4-2099-fall','Stage 4 Fall','2099-2100',1)");
        termId=db.queryForObject("SELECT id FROM academic_term WHERE code='stage4-2099-fall'",Long.class);
        db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES('stage4-student','Stage 4 Student',?,?, 'Testing')", departmentId, classId);
        studentId = db.queryForObject("SELECT id FROM student_profile WHERE student_no='stage4-student'", Long.class);
        studentAccountId = insertLinkedStudentAccount(studentId);
        db.update("INSERT INTO teacher_course_scope(teacher_account_id,course_id) VALUES(?,?)", teacherId, courseId);
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(?,?)", teacherId, classId);
    }

    @Test
    void roleChangeRemovesGrantsAndInvalidatesOldToken() throws Exception {
        String token = tokenFor(teacherId);

        mvc.perform(put("/api/v1/admin/accounts/{id}/role", teacherId)
                        .header("Authorization", "Bearer " + tokenFor(adminId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"COUNSELOR\"}"))
                .andExpect(status().isOk());

        Map<String, Object> roleAudit = db.queryForMap(
                "SELECT outcome,error_code,target_id FROM audit_event WHERE actor_id=? AND action='ACCOUNT_ROLE_CHANGE' ORDER BY id DESC LIMIT 1",
                adminId);
        assertEquals("SUCCESS", roleAudit.get("outcome"));
        assertEquals(null, roleAudit.get("error_code"));
        assertEquals(Long.toString(teacherId), roleAudit.get("target_id").toString());

        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId));
        assertEquals(1L, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, teacherId));
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void adminCanReadReplaceAndClearTeacherAndCounselorScopes() throws Exception {
        long counselorId = insertAccount("stage4-counselor", "counselor", "COUNSELOR", "CounselorPass!234");
        String adminToken = tokenFor(adminId);

        mvc.perform(get("/api/v1/admin/accounts/{id}/course-scope", teacherId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.courseIds.length()").value(1))
                .andExpect(jsonPath("$.data.courseIds[0]").value(Long.toString(courseId)));

        mvc.perform(put("/api/v1/admin/accounts/{id}/course-scope", teacherId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseIds\":[" + courseId + "," + courseId + "]}"))
                .andExpect(status().isOk());
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals("SUCCESS", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND target_id=? ORDER BY id DESC LIMIT 1",
                String.class, adminId, Long.toString(teacherId)));

        mvc.perform(put("/api/v1/admin/accounts/{id}/course-scope", teacherId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseIds\":[]}"))
                .andExpect(status().isOk());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND outcome='SUCCESS' AND target_id=?",
                Integer.class, adminId, Long.toString(teacherId)));

        mvc.perform(put("/api/v1/admin/accounts/{id}/class-scope", counselorId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"classIds\":[" + classId + "," + classId + "]}"))
                .andExpect(status().isOk());
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, counselorId));
        assertEquals("SUCCESS", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND target_id=? ORDER BY id DESC LIMIT 1",
                String.class, adminId, Long.toString(counselorId)));
        mvc.perform(get("/api/v1/admin/accounts/{id}/class-scope", counselorId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.classIds.length()").value(1))
                .andExpect(jsonPath("$.data.classIds[0]").value(Long.toString(classId)));
        mvc.perform(put("/api/v1/admin/accounts/{id}/class-scope", counselorId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"classIds\":[]}"))
                .andExpect(status().isOk());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, counselorId));
    }

    @Test
    void scopeReplacementRejectsInvalidTargetsRolesAndNonAdminWithoutChangingExistingGrants() throws Exception {
        long counselorId = insertAccount("stage4-counselor-scope", "counselor-scope", "COUNSELOR", "CounselorPass!234");
        String adminToken = tokenFor(adminId);
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(?,?)", counselorId, classId);
        int courseGrantFailuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='SCOPE_REPLACE' AND outcome='FAILURE'", Integer.class);

        mvc.perform(put("/api/v1/admin/accounts/{id}/course-scope", teacherId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseIds\":[" + courseId + "," + Long.MAX_VALUE + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SCOPE_TARGET_NOT_FOUND"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=? AND course_id=?", Integer.class, teacherId, courseId));
        assertEquals("SCOPE_TARGET_NOT_FOUND", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
        mvc.perform(put("/api/v1/admin/accounts/{id}/course-scope", teacherId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"courseIds\":[0]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_SCOPE"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=? AND course_id=?", Integer.class, teacherId, courseId));
        assertEquals(courseGrantFailuresBefore + 2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='SCOPE_REPLACE' AND outcome='FAILURE'", Integer.class));

        mvc.perform(put("/api/v1/admin/accounts/{id}/class-scope", counselorId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"classIds\":[" + classId + "," + Long.MAX_VALUE + "]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SCOPE_TARGET_NOT_FOUND"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=? AND class_id=?", Integer.class, counselorId, classId));
        mvc.perform(put("/api/v1/admin/accounts/{id}/class-scope", counselorId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"classIds\":[-1]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_SCOPE"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=? AND class_id=?", Integer.class, counselorId, classId));

        mvc.perform(put("/api/v1/admin/accounts/{id}/course-scope", counselorId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseIds\":[" + courseId + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SCOPE"));
        assertEquals("INVALID_SCOPE", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));

        mvc.perform(get("/api/v1/admin/accounts/{id}/class-scope", teacherId)
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isForbidden());
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=? AND course_id=?", Integer.class, teacherId, courseId));
    }

    @Test
    void nonAdministratorsCannotChangeAccountPrivilegesCredentialsOrScopes() throws Exception {
        long counselorId = insertAccount("stage4-admin-routes-counselor", "admin-routes-counselor", "COUNSELOR", "CounselorPass!234");
        List<Long> nonAdminIds = List.of(teacherId, counselorId, studentAccountId);
        Map<String, Object> before = db.queryForMap(
                "SELECT role,status,password_hash,auth_version,must_change_password FROM iam_account WHERE id=?", teacherId);
        int classGrantsBefore = db.queryForObject("SELECT COUNT(*) FROM staff_class_scope", Integer.class);
        int courseGrantsBefore = db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope", Integer.class);
        int accountCountBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE deleted_at IS NULL", Integer.class);
        int domainCreateAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_CREATE' AND target_id='accounts' AND outcome='SUCCESS'", Integer.class);
        Map<String, Integer> successAuditsBefore = Map.of(
                "ACCOUNT_ROLE_CHANGE", db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_ROLE_CHANGE' AND outcome='SUCCESS'", Integer.class),
                "ACCOUNT_STATUS_CHANGE", db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_STATUS_CHANGE' AND outcome='SUCCESS'", Integer.class),
                "ACCOUNT_PASSWORD_RESET", db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_PASSWORD_RESET' AND outcome='SUCCESS'", Integer.class),
                "SCOPE_REPLACE", db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='SCOPE_REPLACE' AND outcome='SUCCESS'", Integer.class),
                "SCOPE_ASSIGN", db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='SCOPE_ASSIGN' AND outcome='SUCCESS'", Integer.class));

        for (long actorId : nonAdminIds) {
            String authorization = "Bearer " + tokenFor(actorId);
            mvc.perform(get("/api/v1/admin/accounts").header("Authorization", authorization))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(post("/api/v1/admin/accounts").header("Authorization", authorization)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"businessNo\":\"forbidden-account-" + actorId
                                    + "\",\"username\":\"forbidden-user-" + actorId
                                    + "\",\"password\":\"ForbiddenTemp!234\",\"realName\":\"Forbidden\",\"role\":\"TEACHER\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(put("/api/v1/admin/accounts/{id}/role", teacherId).header("Authorization", authorization)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"COUNSELOR\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(put("/api/v1/admin/accounts/{id}/status", teacherId).header("Authorization", authorization)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DISABLED\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(put("/api/v1/admin/accounts/{id}/password", teacherId).header("Authorization", authorization)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"ResetTemp!234\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(get("/api/v1/admin/accounts/{id}/course-scope", teacherId).header("Authorization", authorization))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(get("/api/v1/admin/accounts/{id}/class-scope", teacherId).header("Authorization", authorization))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(put("/api/v1/admin/accounts/{id}/course-scope", teacherId).header("Authorization", authorization)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"courseIds\":[]}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(put("/api/v1/admin/accounts/{id}/class-scope", teacherId).header("Authorization", authorization)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"classIds\":[]}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(put("/api/v1/admin/accounts/{id}/course/{targetId}", teacherId, courseId).header("Authorization", authorization))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(put("/api/v1/admin/accounts/{id}/class/{targetId}", teacherId, classId).header("Authorization", authorization))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        assertEquals(before, db.queryForMap(
                "SELECT role,status,password_hash,auth_version,must_change_password FROM iam_account WHERE id=?", teacherId));
        assertEquals(classGrantsBefore, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope", Integer.class));
        assertEquals(courseGrantsBefore, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope", Integer.class));
        assertEquals(accountCountBefore, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE deleted_at IS NULL", Integer.class));
        assertEquals(domainCreateAuditsBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_CREATE' AND target_id='accounts' AND outcome='SUCCESS'", Integer.class));
        for (var entry : successAuditsBefore.entrySet()) {
            assertEquals(entry.getValue(), db.queryForObject(
                    "SELECT COUNT(*) FROM audit_event WHERE action=? AND outcome='SUCCESS'", Integer.class, entry.getKey()));
        }
    }

    @Test
    void individualScopeAssignmentAuditsSuccessAndRoleMismatchFailure() throws Exception {
        long counselorId = insertAccount("stage4-counselor-assign", "counselor-assign", "COUNSELOR", "CounselorPass!234");
        String adminToken = tokenFor(adminId);

        mvc.perform(put("/api/v1/admin/accounts/{id}/class/{targetId}", counselorId, classId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        Map<String, Object> success = db.queryForMap(
                "SELECT outcome,error_code,target_id FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' ORDER BY id DESC LIMIT 1",
                adminId);
        assertEquals("SUCCESS", success.get("outcome"));
        assertEquals(null, success.get("error_code"));
        assertEquals(Long.toString(counselorId), success.get("target_id").toString());
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=? AND class_id=?", Integer.class, counselorId, classId));

        mvc.perform(put("/api/v1/admin/accounts/{id}/course/{targetId}", counselorId, courseId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SCOPE"));
        Map<String, Object> failure = db.queryForMap(
                "SELECT outcome,error_code,target_id FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' ORDER BY id DESC LIMIT 1",
                adminId);
        assertEquals("FAILURE", failure.get("outcome"));
        assertEquals("INVALID_SCOPE", failure.get("error_code"));
        assertEquals(Long.toString(counselorId), failure.get("target_id").toString());
    }

    @Test
    void individualScopeAssignmentRejectsMissingCourseAndClassTargetsWithoutMutation() throws Exception {
        long counselorId = insertAccount("stage4-counselor-missing-target", "counselor-missing-target", "COUNSELOR", "CounselorMissing!234");
        String adminToken = tokenFor(adminId);
        int teacherCourseGrantsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId);
        int counselorClassGrantsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, counselorId);
        int scopeAssignAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='SCOPE_ASSIGN'", Integer.class);

        mvc.perform(put("/api/v1/admin/accounts/{id}/course/{targetId}", teacherId, Long.MAX_VALUE)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SCOPE_TARGET_NOT_FOUND"));
        mvc.perform(put("/api/v1/admin/accounts/{id}/class/{targetId}", counselorId, Long.MAX_VALUE)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SCOPE_TARGET_NOT_FOUND"));

        assertEquals(teacherCourseGrantsBefore, db.queryForObject(
                "SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(counselorClassGrantsBefore, db.queryForObject(
                "SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, counselorId));
        assertEquals(scopeAssignAuditsBefore + 2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='SCOPE_ASSIGN'", Integer.class));
        assertEquals(2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' AND outcome='FAILURE' AND error_code='SCOPE_TARGET_NOT_FOUND'",
                Integer.class, adminId));
    }

    @Test
    void concurrentSingleCourseGrantAndRoleChangeNeverLeavesGrantOnCounselor() throws Exception {
        db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=?", teacherId);
        String adminToken = tokenFor(adminId);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        org.springframework.test.web.servlet.MvcResult scopeResult;
        org.springframework.test.web.servlet.MvcResult roleResult;
        try (var pool = Executors.newFixedThreadPool(2)) {
            var scope = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return mvc.perform(put("/api/v1/admin/accounts/{id}/course/{targetId}", teacherId, courseId)
                                .header("Authorization", "Bearer " + adminToken))
                        .andReturn();
            });
            var role = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return mvc.perform(put("/api/v1/admin/accounts/{id}/role", teacherId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"COUNSELOR\"}"))
                        .andReturn();
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            scopeResult = scope.get(15, TimeUnit.SECONDS);
            roleResult = role.get(15, TimeUnit.SECONDS);
        }

        assertEquals(200, roleResult.getResponse().getStatus(), roleResult.getResponse().getContentAsString());
        assertEquals("COUNSELOR", db.queryForObject("SELECT role FROM iam_account WHERE id=?", String.class, teacherId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_ROLE_CHANGE' AND target_id=? AND outcome='SUCCESS'",
                Integer.class, adminId, Long.toString(teacherId)));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' AND target_id=?",
                Integer.class, adminId, Long.toString(teacherId)));

        int scopeStatus = scopeResult.getResponse().getStatus();
        if (scopeStatus == 400) {
            org.junit.jupiter.api.Assertions.assertTrue(scopeResult.getResponse().getContentAsString().contains("INVALID_SCOPE"));
            assertEquals("FAILURE", db.queryForObject(
                    "SELECT outcome FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' AND target_id=? ORDER BY id DESC LIMIT 1",
                    String.class, adminId, Long.toString(teacherId)));
            assertEquals("INVALID_SCOPE", db.queryForObject(
                    "SELECT error_code FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' AND target_id=? ORDER BY id DESC LIMIT 1",
                    String.class, adminId, Long.toString(teacherId)));
        } else {
            assertEquals(200, scopeStatus, scopeResult.getResponse().getContentAsString());
            assertEquals("SUCCESS", db.queryForObject(
                    "SELECT outcome FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' AND target_id=? ORDER BY id DESC LIMIT 1",
                    String.class, adminId, Long.toString(teacherId)));
        }
    }

    @Test
    void concurrentCourseScopeReplacementAndTeacherToCounselorChangeSerializeWithoutTeacherGrantLeak() throws Exception {
        db.update("INSERT INTO course_catalog(name,default_credits,department_id) VALUES('Stage 4 Replacement Course',2,(SELECT id FROM academic_department WHERE name='Stage 4 Test Department'))");
        long replacementCourseId = db.queryForObject(
                "SELECT id FROM course_catalog WHERE name='Stage 4 Replacement Course'", Long.class);
        String adminToken = tokenFor(adminId);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        org.springframework.test.web.servlet.MvcResult scopeResult;
        org.springframework.test.web.servlet.MvcResult roleResult;
        try (var pool = Executors.newFixedThreadPool(2)) {
            var replacement = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return mvc.perform(put("/api/v1/admin/accounts/{id}/course-scope", teacherId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"courseIds\":[" + courseId + "," + replacementCourseId + "]}"))
                        .andReturn();
            });
            var role = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return mvc.perform(put("/api/v1/admin/accounts/{id}/role", teacherId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"COUNSELOR\"}"))
                        .andReturn();
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            scopeResult = replacement.get(15, TimeUnit.SECONDS);
            roleResult = role.get(15, TimeUnit.SECONDS);
        }

        assertEquals(200, roleResult.getResponse().getStatus(), roleResult.getResponse().getContentAsString());
        assertTrue(scopeResult.getResponse().getStatus() == 200 || scopeResult.getResponse().getStatus() == 400,
                scopeResult.getResponse().getContentAsString());
        assertEquals("COUNSELOR", db.queryForObject("SELECT role FROM iam_account WHERE id=?", String.class, teacherId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_ROLE_CHANGE' AND target_id=? AND outcome='SUCCESS'",
                Integer.class, adminId, Long.toString(teacherId)));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND target_id=?",
                Integer.class, adminId, Long.toString(teacherId)));
        int scopeStatus = scopeResult.getResponse().getStatus();
        if (scopeStatus == 400) {
            assertTrue(scopeResult.getResponse().getContentAsString().contains("INVALID_SCOPE"));
            assertEquals("FAILURE", db.queryForObject(
                    "SELECT outcome FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND target_id=? ORDER BY id DESC LIMIT 1",
                    String.class, adminId, Long.toString(teacherId)));
            assertEquals("INVALID_SCOPE", db.queryForObject(
                    "SELECT error_code FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND target_id=? ORDER BY id DESC LIMIT 1",
                    String.class, adminId, Long.toString(teacherId)));
        } else {
            assertEquals(200, scopeStatus, scopeResult.getResponse().getContentAsString());
            assertEquals("SUCCESS", db.queryForObject(
                    "SELECT outcome FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND target_id=? ORDER BY id DESC LIMIT 1",
                    String.class, adminId, Long.toString(teacherId)));
        }
    }

    @Test
    void concurrentClassScopeReplacementAndTeacherToCounselorChangeLeaveOnlyValidCounselorGrants() throws Exception {
        db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES('Stage 4 Replacement Class',2099,(SELECT id FROM academic_department WHERE name='Stage 4 Test Department'))");
        long replacementClassId = db.queryForObject(
                "SELECT id FROM academic_class WHERE name='Stage 4 Replacement Class'", Long.class);
        String adminToken = tokenFor(adminId);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        org.springframework.test.web.servlet.MvcResult scopeResult;
        org.springframework.test.web.servlet.MvcResult roleResult;
        try (var pool = Executors.newFixedThreadPool(2)) {
            var replacement = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return mvc.perform(put("/api/v1/admin/accounts/{id}/class-scope", teacherId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"classIds\":[" + classId + "," + replacementClassId + "]}"))
                        .andReturn();
            });
            var role = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return mvc.perform(put("/api/v1/admin/accounts/{id}/role", teacherId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"COUNSELOR\"}"))
                        .andReturn();
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            scopeResult = replacement.get(15, TimeUnit.SECONDS);
            roleResult = role.get(15, TimeUnit.SECONDS);
        }

        assertEquals(200, roleResult.getResponse().getStatus(), roleResult.getResponse().getContentAsString());
        assertEquals(200, scopeResult.getResponse().getStatus(), scopeResult.getResponse().getContentAsString());
        assertEquals("COUNSELOR", db.queryForObject("SELECT role FROM iam_account WHERE id=?", String.class, teacherId));
        int finalClassGrants = db.queryForObject(
                "SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId);
        assertTrue(finalClassGrants == 0 || finalClassGrants == 2);
        assertEquals(0, db.queryForObject(
                "SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_ROLE_CHANGE' AND target_id=? AND outcome='SUCCESS'",
                Integer.class, adminId, Long.toString(teacherId)));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND target_id=? AND outcome='SUCCESS'",
                Integer.class, adminId, Long.toString(teacherId)));
        assertEquals(0, db.queryForObject(
                "SELECT COUNT(*) FROM staff_class_scope s LEFT JOIN academic_class c ON c.id=s.class_id WHERE s.staff_account_id=? AND c.id IS NULL",
                Integer.class, teacherId));
    }

    @Test
    void concurrentSingleClassGrantAndRoleChangeNeverLeavesGrantOnAdministrator() throws Exception {
        long counselorId = insertAccount("stage4-scope-race-counselor", "scope-race-counselor", "COUNSELOR", "ScopeRaceCounselor!234");
        String adminToken = tokenFor(adminId);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        org.springframework.test.web.servlet.MvcResult scopeResult;
        org.springframework.test.web.servlet.MvcResult roleResult;
        try (var pool = Executors.newFixedThreadPool(2)) {
            var scope = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return mvc.perform(put("/api/v1/admin/accounts/{id}/class/{targetId}", counselorId, classId)
                                .header("Authorization", "Bearer " + adminToken))
                        .andReturn();
            });
            var role = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return mvc.perform(put("/api/v1/admin/accounts/{id}/role", counselorId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                        .andReturn();
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            scopeResult = scope.get(15, TimeUnit.SECONDS);
            roleResult = role.get(15, TimeUnit.SECONDS);
        }

        assertEquals(200, roleResult.getResponse().getStatus(), roleResult.getResponse().getContentAsString());
        assertEquals("ADMIN", db.queryForObject("SELECT role FROM iam_account WHERE id=?", String.class, counselorId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, counselorId));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_ROLE_CHANGE' AND target_id=? AND outcome='SUCCESS'",
                Integer.class, adminId, Long.toString(counselorId)));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' AND target_id=?",
                Integer.class, adminId, Long.toString(counselorId)));

        int scopeStatus = scopeResult.getResponse().getStatus();
        if (scopeStatus == 400) {
            org.junit.jupiter.api.Assertions.assertTrue(scopeResult.getResponse().getContentAsString().contains("INVALID_SCOPE"));
            assertEquals("FAILURE", db.queryForObject(
                    "SELECT outcome FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' AND target_id=? ORDER BY id DESC LIMIT 1",
                    String.class, adminId, Long.toString(counselorId)));
            assertEquals("INVALID_SCOPE", db.queryForObject(
                    "SELECT error_code FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' AND target_id=? ORDER BY id DESC LIMIT 1",
                    String.class, adminId, Long.toString(counselorId)));
        } else {
            assertEquals(200, scopeStatus, scopeResult.getResponse().getContentAsString());
            assertEquals("SUCCESS", db.queryForObject(
                    "SELECT outcome FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' AND target_id=? ORDER BY id DESC LIMIT 1",
                    String.class, adminId, Long.toString(counselorId)));
        }
    }

    @Test
    void concurrentSingleClassGrantAndTeacherToCounselorChangeLeavesOnlyAValidSerializedGrant() throws Exception {
        db.update("DELETE FROM staff_class_scope WHERE staff_account_id=?", teacherId);
        String adminToken = tokenFor(adminId);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        org.springframework.test.web.servlet.MvcResult scopeResult;
        org.springframework.test.web.servlet.MvcResult roleResult;
        try (var pool = Executors.newFixedThreadPool(2)) {
            var scope = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return mvc.perform(put("/api/v1/admin/accounts/{id}/class/{targetId}", teacherId, classId)
                                .header("Authorization", "Bearer " + adminToken))
                        .andReturn();
            });
            var role = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return mvc.perform(put("/api/v1/admin/accounts/{id}/role", teacherId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"COUNSELOR\"}"))
                        .andReturn();
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            scopeResult = scope.get(15, TimeUnit.SECONDS);
            roleResult = role.get(15, TimeUnit.SECONDS);
        }

        assertEquals(200, roleResult.getResponse().getStatus(), roleResult.getResponse().getContentAsString());
        assertEquals(200, scopeResult.getResponse().getStatus(), scopeResult.getResponse().getContentAsString());
        assertEquals("COUNSELOR", db.queryForObject("SELECT role FROM iam_account WHERE id=?", String.class, teacherId));
        int remainingClassGrant = db.queryForObject(
                "SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=? AND class_id=?", Integer.class, teacherId, classId);
        assertTrue(remainingClassGrant <= 1);
        assertEquals(0, db.queryForObject(
                "SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_ROLE_CHANGE' AND target_id=? AND outcome='SUCCESS'",
                Integer.class, adminId, Long.toString(teacherId)));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='SCOPE_ASSIGN' AND target_id=? AND outcome='SUCCESS'",
                Integer.class, adminId, Long.toString(teacherId)));
        assertEquals(0, db.queryForObject(
                "SELECT COUNT(*) FROM staff_class_scope x LEFT JOIN academic_class c ON c.id=x.class_id WHERE x.staff_account_id=? AND c.id IS NULL",
                Integer.class, teacherId));
    }

    @Test
    void domainCreationAuditsSuccessAndUnknownKindFailure() throws Exception {
        mvc.perform(post("/api/v1/admin/departments")
                        .header("Authorization", "Bearer " + tokenFor(adminId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Audit Acceptance Department\"}"))
                .andExpect(status().isOk());
        Map<String, Object> success = db.queryForMap(
                "SELECT outcome,error_code,target_type,target_id FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' ORDER BY id DESC LIMIT 1",
                adminId);
        assertEquals("SUCCESS", success.get("outcome"));
        assertEquals(null, success.get("error_code"));
        assertEquals("domain", success.get("target_type"));
        assertEquals("departments", success.get("target_id"));

        mvc.perform(post("/api/v1/admin/unlisted-domain-kind")
                        .header("Authorization", "Bearer " + tokenFor(adminId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        Map<String, Object> failure = db.queryForMap(
                "SELECT outcome,error_code,target_type,target_id FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' ORDER BY id DESC LIMIT 1",
                adminId);
        assertEquals("FAILURE", failure.get("outcome"));
        assertEquals("NOT_FOUND", failure.get("error_code"));
        assertEquals("domain", failure.get("target_type"));
        assertEquals("unlisted-domain-kind", failure.get("target_id"));
    }

    @Test
    void counselorWithNoClassGrantsCannotReadOrWriteOutsideScope() throws Exception {
        long counselorId = insertAccount("stage4-counselor-empty", "counselor-empty", "COUNSELOR", "CounselorPass!234");
        String token = tokenFor(counselorId);
        int gradesBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);

        mvc.perform(get("/api/v1/students").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/v1/students").param("classId", Long.toString(classId))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/v1/grades").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/v1/grades").param("classId", Long.toString(classId))
                        .param("courseId", Long.toString(courseId)).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/v1/analytics/overview").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentCount").value(0))
                .andExpect(jsonPath("$.data.recordCount").value(0));
        mvc.perform(get("/api/v1/analytics/overview").param("classId", Long.toString(classId))
                        .param("courseId", Long.toString(courseId)).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.studentCount").value(0))
                .andExpect(jsonPath("$.data.recordCount").value(0));
        mvc.perform(get("/api/v1/scope/options").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.classes.length()").value(0))
                .andExpect(jsonPath("$.data.courses.length()").value(0));
        mvc.perform(get("/api/v1/students/{id}/grade-summary", studentId).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(get("/api/v1/classes/{id}/rankings", classId).param("termId", Long.toString(termId))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(get("/api/v1/grades/export").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ROLE_REQUIRED"));
        mvc.perform(get("/api/v1/grades/import-template").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/v1/grades/import")
                        .file(new MockMultipartFile("file", "grades.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[]{1}))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/grades").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentId\":" + studentId + ",\"courseId\":" + courseId + ",\"termId\":" + termId + ",\"score\":90}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(post("/api/v1/grades/batch").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"studentId\":" + studentId + ",\"courseId\":" + courseId + ",\"termId\":" + termId + ",\"score\":90,\"assessmentType\":\"EXAM\"}]"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        assertEquals(gradesBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBefore, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBefore, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, counselorId));
    }

    @Test
    void accountImportCreatesSafeRowAndRepeatedImportDoesNotReplacePassword() throws Exception {
        var file = accountWorkbook(List.of(List.of("stage4-import", "import-teacher", "Imported Teacher",
                "TEACHER@EXAMPLE.ORG", "13800138000", "TEACHER", "启用")));
        Map<String, Object> first = accountImports.importAccounts(admin(), file, "ImportPass!234");
        long importedId = db.queryForObject("SELECT id FROM iam_account WHERE business_no='stage4-import'", Long.class);
        String originalHash = db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, importedId);

        assertEquals(1, first.get("created"));
        assertEquals("teacher@example.org", db.queryForObject("SELECT email FROM iam_account WHERE id=?", String.class, importedId));
        assertEquals("13800138000", db.queryForObject("SELECT phone FROM iam_account WHERE id=?", String.class, importedId));
        assertEquals(true, db.queryForObject("SELECT must_change_password FROM iam_account WHERE id=?", Boolean.class, importedId));
        assertEquals("SUCCESS", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='ACCOUNT_IMPORT' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertFalse(db.queryForObject("SELECT CONCAT_WS('|',actor_name,role,action,target_type,COALESCE(target_id,''),outcome,COALESCE(error_code,''),trace_id) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_IMPORT' ORDER BY id DESC LIMIT 1",String.class,adminId).contains("ImportPass!234"));
        Map<String, Object> repeated = accountImports.importAccounts(admin(), file, "OtherPass!345");

        assertEquals(1, repeated.get("skipped"));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_IMPORT' AND outcome='SUCCESS'",Integer.class,adminId));
        assertEquals(originalHash, db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, importedId));
        assertTrue(!first.toString().contains("ImportPass!234"));
    }

    @Test
    void invalidAccountWorkbookRecordsFailureAuditWithoutFileContent() {
        var invalidFile = new MockMultipartFile("file", "invalid.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[]{1});
        ApiException error = assertThrows(ApiException.class,
                () -> accountImports.importAccounts(admin(), invalidFile, "ImportPass!234"));
        assertEquals("FILE_CONTENT_INVALID", error.code());
        assertEquals("FAILURE", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='ACCOUNT_IMPORT' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
        assertEquals("FILE_CONTENT_INVALID", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='ACCOUNT_IMPORT' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void accountImportSkipsCrossFieldLoginIdentifierCollision() throws Exception {
        var file = accountWorkbook(List.of(List.of("stage4-import-cross", "stage4-teacher", "Collision",
                "", "", "COUNSELOR", "启用")));

        Map<String, Object> result = accountImports.importAccounts(admin(), file, "ImportPass!234");

        assertEquals(1, result.get("skipped"));
        assertEquals(0, result.get("created"));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no='stage4-import-cross'", Integer.class));
        assertEquals("SUCCESS", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='ACCOUNT_IMPORT' ORDER BY id DESC LIMIT 1",String.class,adminId));
    }

    @Test
    void concurrentDuplicateAccountImportsCreateOnlyOneIdentity() throws Exception {
        var file=accountWorkbook(List.of(List.of("stage4-race-no","race-user","Race User","","","TEACHER","启用")));
        CountDownLatch ready=new CountDownLatch(2),start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)){
            var first=pool.submit(()->importAtBarrier(file,"RacePass!123",ready,start));
            var second=pool.submit(()->importAtBarrier(file,"RacePass!456",ready,start));
            assertTrue(ready.await(5,TimeUnit.SECONDS));start.countDown();
            var a=first.get(20,TimeUnit.SECONDS);var b=second.get(20,TimeUnit.SECONDS);
            assertEquals(1,((Number)a.get("created")).intValue()+((Number)b.get("created")).intValue());
            assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no='stage4-race-no' OR username='race-user'",Integer.class));
        }
    }

    private Map<String,Object> importAtBarrier(MockMultipartFile file,String temporaryPassword,CountDownLatch ready,CountDownLatch start)throws Exception{
        ready.countDown();if(!start.await(5,TimeUnit.SECONDS))throw new IllegalStateException("race start timed out");
        return accountImports.importAccounts(admin(),file,temporaryPassword);
    }

    @Test
    void accountImportRouteIsAdministratorOnly() throws Exception {
        long counselorId = insertAccount("stage4-route-counselor", "route-counselor", "COUNSELOR", "CounselorPass!234");
        int initialAccountCount = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int initialStudentCount = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int initialClassGrantCount = db.queryForObject("SELECT COUNT(*) FROM staff_class_scope", Integer.class);
        int initialCourseGrantCount = db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope", Integer.class);
        Map<String,Object> teacherBefore = db.queryForMap(
                "SELECT username,role,status,password_hash,auth_version,must_change_password FROM iam_account WHERE id=?", teacherId);
        List<Long> nonAdminIds = List.of(teacherId, counselorId, studentAccountId);
        for (long accountId : nonAdminIds) {
            String bearer = "Bearer " + tokenFor(accountId);
            mvc.perform(get("/api/v1/admin/accounts/import-template").header("Authorization", bearer))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(get("/api/v1/admin/accounts/export").header("Authorization", bearer))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(multipart("/api/v1/admin/accounts/import")
                            .file(accountWorkbook(List.of(List.of("forbidden-import-" + accountId,
                                    "forbidden-import-user-" + accountId, "Forbidden Import", "", "", "TEACHER", "启用"))))
                            .param("temporaryPassword", "ImportPass!234")
                            .header("Authorization", bearer))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no=? OR username=?",
                    Integer.class, "forbidden-import-" + accountId, "forbidden-import-user-" + accountId));
        }
        assertEquals(initialAccountCount, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(initialStudentCount, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(initialClassGrantCount, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope", Integer.class));
        assertEquals(initialCourseGrantCount, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope", Integer.class));
        assertEquals(teacherBefore, db.queryForMap(
                "SELECT username,role,status,password_hash,auth_version,must_change_password FROM iam_account WHERE id=?", teacherId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_IMPORT' AND outcome='SUCCESS'", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_EXPORT' AND outcome='SUCCESS'", Integer.class));
    }

    @Test
    void administratorCanImportAccountWorkbookOverHttpAndRetryWithoutReplacingPassword() throws Exception {
        var workbook = accountWorkbook(List.of(List.of("stage4-http-import", "http-import-user", "HTTP Imported", "", "", "TEACHER", "启用")));
        mvc.perform(multipart("/api/v1/admin/accounts/import").file(workbook)
                        .param("temporaryPassword", "ImportPass!234")
                        .header("Authorization", "Bearer " + tokenFor(adminId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.created").value(1))
                .andExpect(jsonPath("$.data.skipped").value(0))
                .andExpect(jsonPath("$.data.failed").value(0));
        long importedId = db.queryForObject("SELECT id FROM iam_account WHERE business_no='stage4-http-import'", Long.class);
        String firstHash = db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, importedId);
        assertEquals(true, db.queryForObject("SELECT must_change_password FROM iam_account WHERE id=?", Boolean.class, importedId));

        mvc.perform(multipart("/api/v1/admin/accounts/import").file(workbook)
                        .param("temporaryPassword", "DifferentImport!567")
                        .header("Authorization", "Bearer " + tokenFor(adminId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(0))
                .andExpect(jsonPath("$.data.skipped").value(1))
                .andExpect(jsonPath("$.data.failed").value(0));
        assertEquals(firstHash, db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, importedId));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_IMPORT' AND outcome='SUCCESS'", Integer.class, adminId));
    }

    @Test
    void accountCreationRejectsUsernameMatchingAnotherAccountsBusinessNumber() throws Exception {
        mvc.perform(post("/api/v1/admin/accounts").header("Authorization", "Bearer " + tokenFor(adminId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"businessNo\":\"new-employee\",\"username\":\"STAGE4-TEACHER\","
                                + "\"password\":\"NewAccount!234\",\"realName\":\"Collision\",\"role\":\"COUNSELOR\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LOGIN_IDENTIFIER_TAKEN"));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no='new-employee'", Integer.class));
    }

    @Test
    void databaseRejectsUsernameMatchingAnotherBusinessNumber() {
        assertThrows(org.springframework.dao.DuplicateKeyException.class,
                () -> db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES(?,?,?,?,?)",
                        "cross-new-business", "STAGE4-TEACHER", "not-a-login-hash", "Collision", "COUNSELOR"));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no='cross-new-business'", Integer.class));
    }

    @Test
    void concurrentCrossFieldIdentifierClaimsHaveOneDatabaseWinner() throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var successes = new java.util.concurrent.atomic.AtomicInteger();
        var conflicts = new java.util.concurrent.atomic.AtomicInteger();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var left = pool.submit(() -> insertCrossIdentifier("cross-left", "cross-shared", ready, start, successes, conflicts));
            var right = pool.submit(() -> insertCrossIdentifier("cross-shared", "cross-right", ready, start, successes, conflicts));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            left.get(10, TimeUnit.SECONDS);
            right.get(10, TimeUnit.SECONDS);
        }
        assertEquals(1, successes.get());
        assertEquals(1, conflicts.get());
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no IN ('cross-left','cross-shared') OR username IN ('cross-shared','cross-right')", Integer.class));
    }

    @Test
    void concurrentManualAccountCreationMapsIdentifierRaceToOneSuccessAndOneConflict() throws Exception {
        String token = tokenFor(adminId);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var left = pool.submit(() -> createAccountAtBarrier("api-cross-left", "api-cross-shared", token, ready, start));
            var right = pool.submit(() -> createAccountAtBarrier("api-cross-shared", "api-cross-right", token, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var leftResponse = left.get(15, TimeUnit.SECONDS).getResponse();
            var rightResponse = right.get(15, TimeUnit.SECONDS).getResponse();
            List<Integer> statuses = List.of(leftResponse.getStatus(), rightResponse.getStatus());
            assertEquals(1, statuses.stream().filter(status -> status == 200).count());
            assertEquals(1, statuses.stream().filter(status -> status == 409).count());
            assertEquals(1, List.of(leftResponse.getContentAsString(), rightResponse.getContentAsString()).stream()
                    .filter(body -> body.contains("LOGIN_IDENTIFIER_TAKEN")).count());
        }
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no IN ('api-cross-left','api-cross-shared') OR username IN ('api-cross-shared','api-cross-right')", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier WHERE identifier='api-cross-shared'", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='SUCCESS'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='LOGIN_IDENTIFIER_TAKEN'", Integer.class, adminId));
    }

    @Test
    void concurrentManualAccountCreationMapsEmailAndPhoneRacesToStableConflicts() throws Exception {
        assertConcurrentContactClaim("email", "RACE@EXAMPLE.ORG", "race@example.org", "EMAIL_TAKEN");
        assertConcurrentContactClaim("phone", "13812345678", "13812345678", "PHONE_TAKEN");
    }

    @Test
    void concurrentProfileAndAdminContactUpdatesMapDuplicateIndexesToFieldSpecificConflicts() throws Exception {
        long counselorId = insertAccount("stage4-contact-race-counselor", "contact-race-counselor", "COUNSELOR", "ContactCounselor!234");
        db.execute("CREATE TRIGGER trg_test_contact_update_delay BEFORE UPDATE ON iam_account FOR EACH ROW "
                + "BEGIN IF NOT (NEW.email <=> OLD.email) OR NOT (NEW.phone <=> OLD.phone) THEN DO SLEEP(2); END IF; END");
        try {
            assertConcurrentContactUpdate(false, adminId, teacherId, "email", "profile-email-race@example.org", "EMAIL_TAKEN");
            db.update("UPDATE iam_account SET email=NULL WHERE id IN (?,?)", adminId, teacherId);
            assertConcurrentContactUpdate(false, adminId, teacherId, "phone", "13855550001", "PHONE_TAKEN");
            db.update("UPDATE iam_account SET phone=NULL WHERE id IN (?,?)", adminId, teacherId);

            assertConcurrentContactUpdate(true, teacherId, counselorId, "email", "admin-email-race@example.org", "EMAIL_TAKEN");
            db.update("UPDATE iam_account SET email=NULL WHERE id IN (?,?)", teacherId, counselorId);
            assertConcurrentContactUpdate(true, teacherId, counselorId, "phone", "13855550002", "PHONE_TAKEN");
        } finally {
            db.execute("DROP TRIGGER IF EXISTS trg_test_contact_update_delay");
        }
    }

    private void assertConcurrentContactUpdate(boolean adminRoute, long leftTargetId, long rightTargetId,
                                               String field, String value, String conflictCode) throws Exception {
        String leftToken = adminRoute ? tokenFor(adminId) : tokenFor(leftTargetId);
        String rightToken = adminRoute ? tokenFor(adminId) : tokenFor(rightTargetId);
        String action = adminRoute ? "ACCOUNT_PROFILE_UPDATE" : "PROFILE_CONTACT_CHANGE";
        long leftActorId = adminRoute ? adminId : leftTargetId;
        long rightActorId = adminRoute ? adminId : rightTargetId;
        int successAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action=? AND outcome='SUCCESS' AND actor_id IN (?,?)",
                Integer.class, action, leftActorId, rightActorId);
        int conflictAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action=? AND outcome='FAILURE' AND error_code=? AND actor_id IN (?,?)",
                Integer.class, action, conflictCode, leftActorId, rightActorId);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var left = pool.submit(() -> contactUpdateAtBarrier(adminRoute, leftTargetId, leftToken, field, value, ready, start));
            var right = pool.submit(() -> contactUpdateAtBarrier(adminRoute, rightTargetId, rightToken, field, value, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var leftResponse = left.get(15, TimeUnit.SECONDS).getResponse();
            var rightResponse = right.get(15, TimeUnit.SECONDS).getResponse();
            List<Integer> statuses = List.of(leftResponse.getStatus(), rightResponse.getStatus());
            List<String> bodies = List.of(leftResponse.getContentAsString(), rightResponse.getContentAsString());
            assertEquals(1, statuses.stream().filter(status -> status == 200).count(), field + " update race " + bodies);
            assertEquals(1, statuses.stream().filter(status -> status == 409).count(), field + " update race " + bodies);
            assertEquals(1, bodies.stream().filter(body -> body.contains(conflictCode)).count(), field + " update conflict " + bodies);
        }
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE " + field + "=?", Integer.class, value));
        assertEquals(successAuditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action=? AND outcome='SUCCESS' AND actor_id IN (?,?)",
                Integer.class, action, leftActorId, rightActorId));
        assertEquals(conflictAuditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action=? AND outcome='FAILURE' AND error_code=? AND actor_id IN (?,?)",
                Integer.class, action, conflictCode, leftActorId, rightActorId));
    }

    private org.springframework.test.web.servlet.MvcResult contactUpdateAtBarrier(
            boolean adminRoute, long targetId, String token, String field, String value,
            CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        assertTrue(start.await(5, TimeUnit.SECONDS));
        var request = adminRoute
                ? patch("/api/v1/admin/accounts/{id}", targetId)
                : patch("/api/v1/me/contact");
        return mvc.perform(request.header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"" + field + "\":\"" + value + "\"}"))
                .andReturn();
    }

    private void assertConcurrentContactClaim(String field, String leftValue, String rightValue, String conflictCode) throws Exception {
        String prefix = "ct-" + ("email".equals(field) ? "e" : "p") + "-";
        String token = tokenFor(adminId);
        int accountsBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int registryBefore = db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier", Integer.class);
        int successAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='SUCCESS'", Integer.class, adminId);
        int failureAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code=?", Integer.class, adminId, conflictCode);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var left = pool.submit(() -> createAccountAtBarrier("b" + prefix + "l", "u" + prefix + "l", leftValue, field, token, ready, start));
            var right = pool.submit(() -> createAccountAtBarrier("b" + prefix + "r", "u" + prefix + "r", rightValue, field, token, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var leftResponse = left.get(15, TimeUnit.SECONDS).getResponse();
            var rightResponse = right.get(15, TimeUnit.SECONDS).getResponse();
            List<Integer> statuses = List.of(leftResponse.getStatus(), rightResponse.getStatus());
            List<String> bodies = List.of(leftResponse.getContentAsString(), rightResponse.getContentAsString());
            assertEquals(1, statuses.stream().filter(status -> status == 200).count(), field + " race responses " + statuses + " " + bodies);
            assertEquals(1, statuses.stream().filter(status -> status == 409).count(), field + " race responses " + statuses + " " + bodies);
            assertEquals(1, bodies.stream().filter(body -> body.contains(conflictCode)).count(), field + " conflict body " + bodies);
        }

        assertEquals(accountsBefore + 1, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE " + field + "=?", Integer.class,
                "email".equals(field) ? leftValue.toLowerCase(java.util.Locale.ROOT) : leftValue));
        assertEquals(registryBefore + 2, db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier", Integer.class));
        assertEquals(successAuditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='SUCCESS'", Integer.class, adminId));
        assertEquals(failureAuditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code=?",
                Integer.class, adminId, conflictCode));
    }

    @Test
    void studentNumberRenameCannotCollideWithAnotherAccountsUsername() throws Exception {
        mvc.perform(patch("/api/v1/admin/students/{id}", studentId)
                        .header("Authorization", "Bearer " + tokenFor(adminId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNo\":\"teacher\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDENT_NUMBER_EXISTS"));
        assertEquals("stage4-student", db.queryForObject("SELECT student_no FROM student_profile WHERE id=?", String.class, studentId));
        assertEquals("stage4-student", db.queryForObject("SELECT business_no FROM iam_account WHERE id=?", String.class, studentAccountId));
    }

    @Test
    void usernameChangeRejectsAnotherAccountsBusinessNumber() throws Exception {
        mvc.perform(patch("/api/v1/me/username").header("Authorization", "Bearer " + tokenFor(teacherId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"stage4-admin\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"));
        assertEquals("teacher", db.queryForObject("SELECT username FROM iam_account WHERE id=?", String.class, teacherId));
    }

    @Test
    void localAdministratorBootstrapRejectsAnotherAccountsUsernameOrBusinessNumber() {
        ApiException conflict = assertThrows(ApiException.class,
                () -> identity.initializeAdmin("new-local-admin", "STAGE4-TEACHER", "Collision", "Bootstrap!234"));

        assertEquals("LOGIN_IDENTIFIER_TAKEN", conflict.code());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no='new-local-admin'", Integer.class));
    }

    private void insertCrossIdentifier(String businessNo, String username, CountDownLatch ready,
                                       CountDownLatch start, java.util.concurrent.atomic.AtomicInteger successes,
                                       java.util.concurrent.atomic.AtomicInteger conflicts) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("cross-identifier race did not start");
            db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES(?,?,?,?,?)",
                    businessNo, username, "not-a-login-hash", "Race", "COUNSELOR");
            successes.incrementAndGet();
        } catch (org.springframework.dao.DuplicateKeyException collision) {
            conflicts.incrementAndGet();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    private org.springframework.test.web.servlet.MvcResult createAccountAtBarrier(String businessNo, String username, String token,
                                       CountDownLatch ready, CountDownLatch start) throws Exception {
        return createAccountAtBarrier(businessNo, username, null, null, token, ready, start);
    }

    private org.springframework.test.web.servlet.MvcResult createAccountAtBarrier(String businessNo, String username,
                                       String contactValue, String contactField, String token,
                                       CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("account API race did not start");
        String contact = contactValue == null ? "" : ",\"" + contactField + "\":\"" + contactValue + "\"";
        return mvc.perform(post("/api/v1/admin/accounts").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"businessNo\":\"" + businessNo + "\",\"username\":\"" + username + "\","
                                + "\"password\":\"NewAccount!234\",\"realName\":\"Race\",\"role\":\"COUNSELOR\"" + contact + "}"))
                .andReturn();
    }

    @Test
    void accountTemplateAndFilteredExportAreXlsxAndExcludeCredentialColumns() throws Exception {
        byte[] template=mvc.perform(get("/api/v1/admin/accounts/import-template").header("Authorization","Bearer "+tokenFor(adminId)))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn().getResponse().getContentAsByteArray();
        try(var workbook=WorkbookFactory.create(new java.io.ByteArrayInputStream(template))){
            var header=workbook.getSheetAt(0).getRow(0);
            assertEquals("学号/工号",header.getCell(0).getStringCellValue());
            assertEquals("状态",header.getCell(6).getStringCellValue());
        }
        byte[] export=mvc.perform(get("/api/v1/admin/accounts/export").param("role","TEACHER").header("Authorization","Bearer "+tokenFor(adminId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertEquals("SUCCESS", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='ACCOUNT_EXPORT' ORDER BY id DESC LIMIT 1", String.class, adminId));
        try(var workbook=WorkbookFactory.create(new java.io.ByteArrayInputStream(export))){
            var sheet=workbook.getSheetAt(0);
            assertEquals("学号/工号",sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("stage4-teacher",sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals(7,sheet.getRow(0).getLastCellNum());
            assertEquals(org.apache.poi.ss.usermodel.CellType.STRING,sheet.getRow(1).getCell(0).getCellType());
        }
        mvc.perform(get("/api/v1/admin/accounts/export").param("role","INVALID").header("Authorization","Bearer "+tokenFor(adminId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ROLE"));
        assertEquals("FAILURE", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='ACCOUNT_EXPORT' ORDER BY id DESC LIMIT 1", String.class, adminId));
        assertEquals("INVALID_ROLE", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='ACCOUNT_EXPORT' ORDER BY id DESC LIMIT 1", String.class, adminId));
        mvc.perform(get("/api/v1/admin/accounts/export").header("Authorization","Bearer "+tokenFor(teacherId)))
                .andExpect(status().isForbidden());
    }

    @Test
    void openApiListsStageFourFileAndProfileOperations() throws Exception {
        String document=mvc.perform(get("/v3/api-docs").header("Authorization","Bearer "+tokenFor(adminId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(document.contains("/api/v1/admin/accounts/import"));
        assertTrue(document.contains("/api/v1/grades/export"));
        assertTrue(document.contains("/api/v1/me/password-verifications"));
        assertTrue(document.contains("/api/v1/me/avatar"));
    }

    @Test
    void gradeExportUsesScopedFullFilterAndDoesNotRequirePageParameters() throws Exception {
        var gradeRows=new java.util.ArrayList<List<String>>();
        for(int index=0;index<25;index++){
            String studentNo="stage4-export-"+index;
            db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES(?,?,(SELECT id FROM academic_department WHERE name='Stage 4 Test Department'),?,'Testing')",studentNo,"Export Student "+index,classId);
            gradeRows.add(List.of(studentNo,"Stage 4 Test Course","3","考试","stage4-2099-fall",Integer.toString(70+index%31)));
        }
        gradeImports.importGrades(identity.currentUser(teacherId),gradeWorkbook(gradeRows));
        String formulaLikeName = "=HYPERLINK(\"https://invalid.example\",\"open\")";
        db.update("UPDATE student_profile SET full_name=? WHERE student_no=?", formulaLikeName, "stage4-export-0");
        long departmentId = db.queryForObject("SELECT id FROM academic_department WHERE name='Stage 4 Test Department'", Long.class);
        db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES('Stage 4 Export Outside Class',2098,?)", departmentId);
        long outsideClassId = db.queryForObject("SELECT id FROM academic_class WHERE name='Stage 4 Export Outside Class'", Long.class);
        db.update("INSERT INTO course_catalog(name,default_credits,department_id) VALUES('Stage 4 Export Outside Course',3,?)", departmentId);
        long outsideCourseId = db.queryForObject("SELECT id FROM course_catalog WHERE name='Stage 4 Export Outside Course'", Long.class);
        db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES('stage4-export-outside-class','Outside Class Student',?,?,'Testing')",
                departmentId, outsideClassId);
        long outsideClassStudentId = db.queryForObject("SELECT id FROM student_profile WHERE student_no='stage4-export-outside-class'", Long.class);
        db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES('stage4-export-outside-course','Outside Course Student',?,?,'Testing')",
                departmentId, classId);
        long outsideCourseStudentId = db.queryForObject("SELECT id FROM student_profile WHERE student_no='stage4-export-outside-course'", Long.class);
        db.update("INSERT INTO grade_record(student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) "
                        + "VALUES(?,?,?,3,'EXAM',85,3.5,?),(?,?,?,3,'EXAM',90,4,?)",
                outsideClassStudentId, courseId, termId, adminId, outsideCourseStudentId, outsideCourseId, termId, adminId);

        byte[] export=mvc.perform(get("/api/v1/grades/export").param("termId",Long.toString(termId))
                        .header("Authorization","Bearer "+tokenFor(teacherId)))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn().getResponse().getContentAsByteArray();
        assertEquals("SUCCESS", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' ORDER BY id DESC LIMIT 1", String.class, teacherId));
        try(var workbook=WorkbookFactory.create(new java.io.ByteArrayInputStream(export))){
            var sheet=workbook.getSheetAt(0);assertEquals(25,sheet.getLastRowNum());
            assertEquals("stage4-export-0",sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals(org.apache.poi.ss.usermodel.CellType.STRING, sheet.getRow(1).getCell(1).getCellType());
            assertEquals(formulaLikeName, sheet.getRow(1).getCell(1).getStringCellValue());
            var exportedNumbers=new java.util.HashSet<String>();
            for(int row=1;row<=sheet.getLastRowNum();row++)exportedNumbers.add(sheet.getRow(row).getCell(0).getStringCellValue());
            assertTrue(exportedNumbers.contains("stage4-export-24"));
            assertFalse(exportedNumbers.contains("stage4-export-outside-class"));
            assertFalse(exportedNumbers.contains("stage4-export-outside-course"));
        }
        byte[] adminScopeExport = mvc.perform(get("/api/v1/grades/export").param("termId", Long.toString(termId))
                        .header("Authorization", "Bearer " + tokenFor(adminId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var workbook = WorkbookFactory.create(new java.io.ByteArrayInputStream(adminScopeExport))) {
            var sheet = workbook.getSheetAt(0);
            assertEquals(27, sheet.getLastRowNum());
            var exportedNumbers = new java.util.HashSet<String>();
            for (int row = 1; row <= sheet.getLastRowNum(); row++) exportedNumbers.add(sheet.getRow(row).getCell(0).getStringCellValue());
            assertTrue(exportedNumbers.contains("stage4-export-outside-class"));
            assertTrue(exportedNumbers.contains("stage4-export-outside-course"));
        }
        long inScopeStudentId = db.queryForObject("SELECT id FROM student_profile WHERE student_no='stage4-export-0'", Long.class);
        assertEquals(1, gradeExportDataRows(teacherId, "studentId", Long.toString(inScopeStudentId)));
        assertEquals(25, gradeExportDataRows(teacherId, "termId", Long.toString(termId)));
        assertEquals(25, gradeExportDataRows(teacherId, "classId", Long.toString(classId)));
        assertEquals(25, gradeExportDataRows(teacherId, "courseId", Long.toString(courseId)));
        assertEquals(15, gradeExportDataRows(teacherId, "scoreMin", "80"));
        assertEquals(6, gradeExportDataRows(teacherId, "scoreMax", "75"));
        assertEquals(1, gradeExportDataRows(teacherId, "keyword", "stage4-export-24"));
        assertEquals(25, gradeExportDataRows(teacherId, "scoreMin", "0", "scoreMax", "100"));
        assertEquals(0, gradeExportDataRows(teacherId, "classId", Long.toString(outsideClassId)));
        assertEquals(0, gradeExportDataRows(teacherId, "courseId", Long.toString(outsideCourseId)));
        byte[] fullyFilteredExport = mvc.perform(get("/api/v1/grades/export")
                        .param("studentId", Long.toString(inScopeStudentId)).param("termId", Long.toString(termId))
                        .param("classId", Long.toString(classId)).param("courseId", Long.toString(courseId))
                        .param("scoreMin", "70").param("scoreMax", "70").param("keyword", "stage4-export-0")
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var workbook = WorkbookFactory.create(new java.io.ByteArrayInputStream(fullyFilteredExport))) {
            assertEquals(1, workbook.getSheetAt(0).getLastRowNum());
            assertEquals("stage4-export-0", workbook.getSheetAt(0).getRow(1).getCell(0).getStringCellValue());
        }
        byte[] outOfScopeExport = mvc.perform(get("/api/v1/grades/export")
                        .param("studentId", Long.toString(outsideClassStudentId)).param("termId", Long.toString(termId))
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var workbook = WorkbookFactory.create(new java.io.ByteArrayInputStream(outOfScopeExport))) {
            assertEquals(0, workbook.getSheetAt(0).getLastRowNum());
        }
        mvc.perform(get("/api/v1/grades/export").param("scoreMin","101").header("Authorization","Bearer "+tokenFor(teacherId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_SCORE_RANGE"));
        assertEquals("FAILURE", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' ORDER BY id DESC LIMIT 1", String.class, teacherId));
        assertEquals("INVALID_SCORE_RANGE", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' ORDER BY id DESC LIMIT 1", String.class, teacherId));
        mvc.perform(get("/api/v1/grades/export").header("Authorization","Bearer "+tokenFor(studentAccountId)))
                .andExpect(status().isForbidden());

        int additionalAuthorizedRows = 9_975;
        var studentRows = new java.util.ArrayList<Object[]>(additionalAuthorizedRows);
        for (int index = 0; index < additionalAuthorizedRows; index++) {
            studentRows.add(new Object[]{"stage4-export-limit-" + index, "Export Limit Student " + index, departmentId, classId, "Testing"});
        }
        db.batchUpdate("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES(?,?,?,?,?)", studentRows);
        List<Long> additionalStudentIds = db.queryForList(
                "SELECT id FROM student_profile WHERE student_no LIKE 'stage4-export-limit-%' ORDER BY id", Long.class);
        assertEquals(additionalAuthorizedRows, additionalStudentIds.size());
        var gradeRowsOverLimit = additionalStudentIds.stream()
                .map(id -> new Object[]{id, courseId, termId, adminId})
                .toList();
        db.batchUpdate("INSERT INTO grade_record(student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) VALUES(?,?,?,3,'EXAM',80,3,?)",
                gradeRowsOverLimit);
        assertEquals(10_000, db.queryForObject(
                "SELECT COUNT(*) FROM grade_record g JOIN student_profile s ON s.id=g.student_id "
                        + "WHERE s.class_id=? AND g.course_id=? AND g.term_id=?", Integer.class, classId, courseId, termId));
        int successfulExportsBeforeLimit = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' AND outcome='SUCCESS'", Integer.class, teacherId);
        byte[] exportAtLimit = mvc.perform(get("/api/v1/grades/export").param("termId", Long.toString(termId))
                        .param("classId", Long.toString(classId)).param("courseId", Long.toString(courseId))
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn().getResponse().getContentAsByteArray();
        try (var workbook = WorkbookFactory.create(new java.io.ByteArrayInputStream(exportAtLimit))) {
            assertEquals(10_000, workbook.getSheetAt(0).getLastRowNum());
            assertEquals(org.apache.poi.ss.usermodel.CellType.STRING, workbook.getSheetAt(0).getRow(1).getCell(1).getCellType());
            assertEquals(formulaLikeName, workbook.getSheetAt(0).getRow(1).getCell(1).getStringCellValue());
        }
        assertEquals(successfulExportsBeforeLimit + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' AND outcome='SUCCESS'", Integer.class, teacherId));
        int adminSuccessfulExportsBeforeLimit = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' AND outcome='SUCCESS'", Integer.class, adminId);
        byte[] adminExportAtLimit = mvc.perform(get("/api/v1/grades/export").param("termId", Long.toString(termId))
                        .param("classId", Long.toString(classId)).param("courseId", Long.toString(courseId))
                        .header("Authorization", "Bearer " + tokenFor(adminId)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn().getResponse().getContentAsByteArray();
        try (var workbook = WorkbookFactory.create(new java.io.ByteArrayInputStream(adminExportAtLimit))) {
            assertEquals(10_000, workbook.getSheetAt(0).getLastRowNum());
            assertEquals(org.apache.poi.ss.usermodel.CellType.STRING, workbook.getSheetAt(0).getRow(1).getCell(1).getCellType());
            assertEquals(formulaLikeName, workbook.getSheetAt(0).getRow(1).getCell(1).getStringCellValue());
        }
        assertEquals(adminSuccessfulExportsBeforeLimit + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' AND outcome='SUCCESS'", Integer.class, adminId));

        db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) "
                        + "VALUES('stage4-export-over-limit','Export Over Limit Student',? ,?,'Testing')", departmentId, classId);
        long overLimitStudentId = db.queryForObject(
                "SELECT id FROM student_profile WHERE student_no='stage4-export-over-limit'", Long.class);
        db.update("INSERT INTO grade_record(student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) "
                        + "VALUES(?,?,?,3,'EXAM',80,3,?)", overLimitStudentId, courseId, termId, adminId);
        assertEquals(10_001, db.queryForObject(
                "SELECT COUNT(*) FROM grade_record g JOIN student_profile s ON s.id=g.student_id "
                        + "WHERE s.class_id=? AND g.course_id=? AND g.term_id=?", Integer.class, classId, courseId, termId));
        mvc.perform(get("/api/v1/grades/export").param("termId", Long.toString(termId))
                        .param("classId", Long.toString(classId)).param("courseId", Long.toString(courseId))
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EXPORT_TOO_MANY_ROWS"));
        assertEquals("FAILURE", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' ORDER BY id DESC LIMIT 1", String.class, teacherId));
        assertEquals("EXPORT_TOO_MANY_ROWS", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' ORDER BY id DESC LIMIT 1", String.class, teacherId));
        mvc.perform(get("/api/v1/grades/export").param("termId", Long.toString(termId))
                        .param("classId", Long.toString(classId)).param("courseId", Long.toString(courseId))
                        .header("Authorization", "Bearer " + tokenFor(adminId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EXPORT_TOO_MANY_ROWS"));
        assertEquals("EXPORT_TOO_MANY_ROWS", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' ORDER BY id DESC LIMIT 1", String.class, adminId));
    }

    @Test
    void gradeImportUsesTheTransactionalBatchPathAndRefreshesDerivedRows() throws Exception {
        var file=gradeWorkbook(List.of(List.of("stage4-student","Stage 4 Test Course","3","考试","stage4-2099-fall","95.5")));

        mvc.perform(multipart("/api/v1/grades/import").file(file).header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(1))
                .andExpect(jsonPath("$.data.rows").value(1))
                .andExpect(jsonPath("$.data.data.created").value(1));
        assertEquals("SUCCESS",db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' ORDER BY id DESC LIMIT 1",String.class,teacherId));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",Integer.class,studentId,courseId,termId));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=? AND term_id=?",Integer.class,studentId,termId));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE student_id=? AND term_id=?",Integer.class,studentId,termId));
    }

    @Test
    void gradeImportAllowsAdminAndWritesFactAndDerivedRows() throws Exception {
        var file = gradeWorkbook(List.of(List.of("stage4-student", "Stage 4 Test Course", "3", "考试", "stage4-2099-fall", "88.5")));

        mvc.perform(multipart("/api/v1/grades/import").file(file).header("Authorization", "Bearer " + tokenFor(adminId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(1))
                .andExpect(jsonPath("$.data.rows").value(1))
                .andExpect(jsonPath("$.data.data.created").value(1));

        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=? AND term_id=? AND score_value=88.5", Integer.class, studentId, courseId, termId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=? AND term_id=? AND record_count=1", Integer.class, studentId, termId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE student_id=? AND term_id=?", Integer.class, studentId, termId));
        assertEquals("SUCCESS", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' ORDER BY id DESC LIMIT 1", String.class, adminId));
    }

    @Test
    void gradeImportDerivedFailureRollsBackFactsAndRecordsFailureAudits() throws Exception {
        var file = gradeWorkbook(List.of(List.of("stage4-student", "Stage 4 Test Course", "3", "考试", "stage4-2099-fall", "88.5")));
        db.execute("CREATE TRIGGER stage4_fail_import_ranking BEFORE INSERT ON class_term_ranking FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected import ranking failure'");
        try {
            mvc.perform(multipart("/api/v1/grades/import").file(file).header("Authorization", "Bearer " + tokenFor(adminId)))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("DATA_UNAVAILABLE"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage4_fail_import_ranking");
        }

        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=?", Integer.class, studentId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=?", Integer.class, studentId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE student_id=?", Integer.class, studentId));
        assertEquals("FAILURE", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' ORDER BY id DESC LIMIT 1", String.class, adminId));
        assertEquals("DATA_UNAVAILABLE", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' ORDER BY id DESC LIMIT 1", String.class, adminId));
        assertEquals("FAILURE", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' ORDER BY id DESC LIMIT 1", String.class, adminId));
    }

    @Test
    void gradeImportScopeFailureRollsBackEveryRow() throws Exception {
        db.update("INSERT INTO course_catalog(name,default_credits,department_id) VALUES('Unauthorized Stage 4 Course',3,(SELECT id FROM academic_department WHERE name='Stage 4 Test Department'))");
        var file=gradeWorkbook(List.of(
                List.of("stage4-student","Stage 4 Test Course","3","考试","stage4-2099-fall","95"),
                List.of("stage4-student","Unauthorized Stage 4 Course","3","考试","stage4-2099-fall","80")
        ));

        mvc.perform(multipart("/api/v1/grades/import").file(file).header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GRADE_IMPORT_REJECTED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("第3行")));
        assertEquals("FAILURE",db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' ORDER BY id DESC LIMIT 1",String.class,teacherId));
        assertEquals("GRADE_IMPORT_REJECTED",db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' ORDER BY id DESC LIMIT 1",String.class,teacherId));
        assertEquals("FAILURE",db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' ORDER BY id DESC LIMIT 1",String.class,teacherId));
        assertEquals("GRADE_IMPORT_REJECTED",db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' ORDER BY id DESC LIMIT 1",String.class,teacherId));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=?",Integer.class,studentId));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=?",Integer.class,studentId));
    }

    @Test
    void profileReturnsNoCredentialFieldsAndContactUpdatesNormalizeAndClear() throws Exception {
        long counselorId = insertAccount("stage4-profile-counselor", "profile-counselor", "COUNSELOR", "ProfileCounselor!234");
        Map<Long, String> roleProfileIds = Map.of(
                adminId, "ADMIN", teacherId, "TEACHER", counselorId, "COUNSELOR", studentAccountId, "STUDENT");
        for (var roleProfile : roleProfileIds.entrySet()) {
            mvc.perform(get("/api/v1/me/profile").header("Authorization", "Bearer " + tokenFor(roleProfile.getKey())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.id").value(Long.toString(roleProfile.getKey())))
                    .andExpect(jsonPath("$.data.role").value(roleProfile.getValue()))
                    .andExpect(jsonPath("$.data.password_hash").doesNotExist())
                    .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                    .andExpect(jsonPath("$.data.password").doesNotExist())
                    .andExpect(jsonPath("$.data.token").doesNotExist())
                    .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                    .andExpect(jsonPath("$.data.auth_version").doesNotExist());
        }

        String token=tokenFor(teacherId);
        mvc.perform(get("/api/v1/me/profile").header("Authorization","Bearer "+token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value("teacher"));

        mvc.perform(patch("/api/v1/me/contact").header("Authorization","Bearer "+token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\" TEACHER@EXAMPLE.ORG \",\"phone\":\"13800138000\"}"))
                .andExpect(status().isOk());
        assertEquals("teacher@example.org",db.queryForObject("SELECT email FROM iam_account WHERE id=?",String.class,teacherId));
        mvc.perform(get("/api/v1/me/availability").param("field","email").param("value","teacher@example.org").header("Authorization","Bearer "+token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.available").value(true));

        mvc.perform(patch("/api/v1/me/contact").header("Authorization","Bearer "+token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":null,\"phone\":null}"))
                .andExpect(status().isOk());
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE id=? AND email IS NULL AND phone IS NULL",Integer.class,teacherId));
    }

    @Test
    void unboundStudentGetsEmptySelfGradePageAndStableMissingProfileSummaryError() throws Exception {
        long unboundStudentAccount = insertAccount("stage4-unbound-student", "unbound-student", "STUDENT", "UnboundStudent!234");
        String bearer = tokenFor(unboundStudentAccount);
        int gradesBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int auditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);

        mvc.perform(get("/api/v1/me/grades").header("Authorization", "Bearer " + bearer).param("termId", Long.toString(termId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
        mvc.perform(get("/api/v1/me/grade-summary").header("Authorization", "Bearer " + bearer).param("termId", Long.toString(termId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("STUDENT_REQUIRED"));

        assertEquals(gradesBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBefore, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBefore, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(auditsBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        assertEquals(null, db.queryForObject("SELECT student_id FROM iam_account WHERE id=?", Long.class, unboundStudentAccount));
    }

    @Test
    void usernameUpdateEnforcesThreeAndThirtyCharacterBounds() throws Exception {
        String token = tokenFor(teacherId);
        mvc.perform(patch("/api/v1/me/username").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"ab\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_USERNAME"));
        mvc.perform(patch("/api/v1/me/username").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"" + "x".repeat(31) + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_USERNAME"));

        mvc.perform(patch("/api/v1/me/username").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"abc\"}"))
                .andExpect(status().isOk());
        String refreshed = tokenFor(teacherId);
        mvc.perform(patch("/api/v1/me/username").header("Authorization", "Bearer " + refreshed)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"" + "m".repeat(30) + "\"}"))
                .andExpect(status().isOk());
        assertEquals("m".repeat(30), db.queryForObject("SELECT username FROM iam_account WHERE id=?", String.class, teacherId));
    }

    @Test
    void contactUpdateRejectsMalformedAndOtherAccountsValuesWithoutChangingProfile() throws Exception {
        db.update("UPDATE iam_account SET email='owner@example.org',phone='13900139000' WHERE id=?", adminId);
        String token = tokenFor(teacherId);
        mvc.perform(patch("/api/v1/me/contact").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_EMAIL"));
        mvc.perform(patch("/api/v1/me/contact").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"12345\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PHONE"));
        mvc.perform(patch("/api/v1/me/contact").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"OWNER@EXAMPLE.ORG\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
        mvc.perform(patch("/api/v1/me/contact").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"13900139000\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PHONE_TAKEN"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE id=? AND email IS NULL AND phone IS NULL", Integer.class, teacherId));
    }

    @Test
    void availabilityChecksUsernameEmailAndPhoneForSelfAndOtherAccounts() throws Exception {
        db.update("UPDATE iam_account SET email='owner@example.org',phone='13900139000' WHERE id=?", adminId);
        String token = tokenFor(teacherId);
        mvc.perform(get("/api/v1/me/availability").param("field", "username").param("value", "teacher")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.available").value(true));
        mvc.perform(get("/api/v1/me/availability").param("field", "username").param("value", "admin")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.available").value(false));
        mvc.perform(get("/api/v1/me/availability").param("field", "email").param("value", " OWNER@EXAMPLE.ORG ")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.available").value(false));
        mvc.perform(get("/api/v1/me/availability").param("field", "email").param("value", "teacher@example.org")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.available").value(true));
        mvc.perform(get("/api/v1/me/availability").param("field", "phone").param("value", "13900139000")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.available").value(false));
        mvc.perform(get("/api/v1/me/availability").param("field", "unknown").param("value", "x")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_FIELD"));
    }

    @Test
    void profileAuditCapturesOutcomesWithoutPasswordsOrBearerTokens() throws Exception {
        String token = tokenFor(teacherId);
        String rejectedPassword = "WrongPass!234";
        String proposedPassword = "Browser!Next123";
        String failureKey = "auth:sensitive:account:" + teacherId + ":failures";
        String lockKey = "auth:sensitive:account:" + teacherId + ":locked";
        try {
            mvc.perform(put("/api/v1/me/password").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"oldPassword\":\"" + rejectedPassword + "\",\"newPassword\":\"" + proposedPassword + "\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_INVALID"));

            Map<String, Object> failure = db.queryForMap(
                    "SELECT * FROM audit_event WHERE actor_id=? AND action='PROFILE_PASSWORD_CHANGE' ORDER BY id DESC LIMIT 1",
                    teacherId);
            assertEquals("FAILURE", failure.get("outcome"));
            assertEquals("CURRENT_PASSWORD_INVALID", failure.get("error_code"));
            assertFalse(failure.toString().contains(rejectedPassword));
            assertFalse(failure.toString().contains(proposedPassword));
            assertFalse(failure.toString().contains(token));

            mvc.perform(patch("/api/v1/me/contact").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"audit-success@example.org\",\"phone\":null}"))
                    .andExpect(status().isOk());
            Map<String, Object> success = db.queryForMap(
                    "SELECT outcome,error_code FROM audit_event WHERE actor_id=? AND action='PROFILE_CONTACT_CHANGE' ORDER BY id DESC LIMIT 1",
                    teacherId);
            assertEquals("SUCCESS", success.get("outcome"));
            assertEquals(null, success.get("error_code"));
        } finally {
            redis.delete(List.of(failureKey, lockKey));
        }
    }

    @Test
    void usernameAndPasswordChangesInvalidateOldBearerCredentials() throws Exception {
        String oldToken=tokenFor(teacherId);
        mvc.perform(patch("/api/v1/me/username").header("Authorization","Bearer "+oldToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\" Teacher-New \"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.requiresLogin").value(true));
        mvc.perform(get("/api/v1/me/profile").header("Authorization","Bearer "+oldToken)).andExpect(status().isUnauthorized());
        assertEquals("teacher-new",db.queryForObject("SELECT username FROM iam_account WHERE id=?",String.class,teacherId));

        String newToken=tokenFor(teacherId);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/me/password")
                        .header("Authorization","Bearer "+newToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"TeacherPass!234\",\"newPassword\":\"Replacement!345\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.requiresLogin").value(true));
        mvc.perform(get("/api/v1/me/profile").header("Authorization","Bearer "+newToken)).andExpect(status().isUnauthorized());
        assertEquals("TEACHER",identity.authenticate("teacher-new","Replacement!345").role());
    }

    @Test
    void passwordChangeRejectsPolicyInvalidNewPasswordWithoutChangingCredentialOrInvalidatingBearer() throws Exception {
        String bearer = tokenFor(teacherId);
        String invalidNewPassword = "weakpass";
        String passwordHashBefore = db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, teacherId);
        long authVersionBefore = db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, teacherId);
        String failureKey = "auth:sensitive:account:" + teacherId + ":failures";
        String lockKey = "auth:sensitive:account:" + teacherId + ":locked";
        redis.delete(List.of(failureKey, lockKey));
        int failureAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='PROFILE_PASSWORD_CHANGE' AND outcome='FAILURE'",
                Integer.class, teacherId);

        mvc.perform(put("/api/v1/me/password").header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"TeacherPass!234\",\"newPassword\":\"" + invalidNewPassword + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PASSWORD"));

        assertEquals(passwordHashBefore, db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, teacherId));
        assertEquals(authVersionBefore, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, teacherId));
        assertEquals(false, Boolean.TRUE.equals(redis.hasKey(failureKey)));
        assertEquals(false, Boolean.TRUE.equals(redis.hasKey(lockKey)));
        assertEquals(failureAuditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='PROFILE_PASSWORD_CHANGE' AND outcome='FAILURE' AND error_code='INVALID_PASSWORD'",
                Integer.class, teacherId));
        String auditMetadata = db.queryForObject(
                "SELECT CONCAT_WS('|',actor_name,role,action,target_type,COALESCE(target_id,''),outcome,COALESCE(error_code,''),trace_id) FROM audit_event WHERE actor_id=? AND action='PROFILE_PASSWORD_CHANGE' ORDER BY id DESC LIMIT 1",
                String.class, teacherId);
        assertFalse(auditMetadata.contains("TeacherPass!234"));
        assertFalse(auditMetadata.contains(invalidNewPassword));
        mvc.perform(get("/api/v1/me/profile").header("Authorization", "Bearer " + bearer)).andExpect(status().isOk());
    }

    @Test
    void passwordChangeRejectsReusingCurrentPasswordWithoutInvalidatingBearer() throws Exception {
        String bearer = tokenFor(teacherId);
        String currentPassword = "TeacherPass!234";
        String passwordHashBefore = db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, teacherId);
        long authVersionBefore = db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, teacherId);
        int failuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='PROFILE_PASSWORD_CHANGE' AND outcome='FAILURE'",
                Integer.class, teacherId);

        mvc.perform(put("/api/v1/me/password").header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"" + currentPassword + "\",\"newPassword\":\"" + currentPassword + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PASSWORD_REUSE"));

        assertEquals(passwordHashBefore, db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, teacherId));
        assertEquals(authVersionBefore, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, teacherId));
        assertEquals(failuresBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='PROFILE_PASSWORD_CHANGE' AND outcome='FAILURE' AND error_code='PASSWORD_REUSE'",
                Integer.class, teacherId));
        mvc.perform(get("/api/v1/me/profile").header("Authorization", "Bearer " + bearer)).andExpect(status().isOk());
        assertEquals("TEACHER", identity.authenticate("stage4-teacher", currentPassword).role());
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "AUTH_MYSQL_OUTAGE_ACCEPTANCE", matches = "true")
    void profileBearerFailsClosedWhenDedicatedMysqlStops() throws Exception {
        String bearer = tokenFor(teacherId);
        String mysqlUsername = System.getenv("MYSQL_TEST_USERNAME");
        String mysqlPassword = System.getenv("MYSQL_TEST_PASSWORD");
        try (var connection = java.sql.DriverManager.getConnection(URL, mysqlUsername, mysqlPassword);
                var statement = connection.createStatement()) {
            try {
                statement.execute("SHUTDOWN");
            } catch (java.sql.SQLException expectedDisconnectDuringShutdown) {
                // MySQL may close the issuing connection before the driver receives the final OK packet.
            }
        }

        boolean databaseStopped = false;
        for (int attempt = 0; attempt < 50; attempt++) {
            try (var ignored = java.sql.DriverManager.getConnection(URL, mysqlUsername, mysqlPassword)) {
                Thread.sleep(100);
            } catch (java.sql.SQLException unavailable) {
                databaseStopped = true;
                break;
            }
        }
        assertTrue(databaseStopped, "The explicitly configured disposable MySQL process must stop before HTTP verification");

        mvc.perform(get("/api/v1/me/profile").header("Authorization", "Bearer " + bearer))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AUTH_STATE_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value("认证状态暂不可用"));
    }

    @Test
    void sensitivePasswordFailuresLockAccountForFurtherAttempts() throws Exception {
        String token=tokenFor(teacherId);
        String failureKey="auth:sensitive:account:"+teacherId+":failures",lockKey="auth:sensitive:account:"+teacherId+":locked";
        redis.delete(List.of(failureKey, lockKey));
        String passwordHashBefore = db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, teacherId);
        try {
            for(int attempt=0;attempt<3;attempt++)mvc.perform(post("/api/v1/me/password-verifications")
                            .header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"password\":\"WrongPass!234\"}"))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_INVALID"));
            assertEquals("3", redis.opsForValue().get(failureKey));
            assertEquals(Boolean.TRUE, redis.hasKey(lockKey));
            long counterTtlBefore = redis.getExpire(failureKey, TimeUnit.SECONDS);
            long lockTtlBefore = redis.getExpire(lockKey, TimeUnit.SECONDS);
            assertTrue(counterTtlBefore >= 240 && counterTtlBefore <= 300);
            assertTrue(lockTtlBefore >= 240 && lockTtlBefore <= 300);
            mvc.perform(post("/api/v1/me/password-verifications").header("Authorization","Bearer "+token)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"TeacherPass!234\"}"))
                    .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("SENSITIVE_VERIFICATION_LOCKED"));
            assertEquals("3", redis.opsForValue().get(failureKey));
            assertTrue(redis.getExpire(failureKey, TimeUnit.SECONDS) <= counterTtlBefore);
            assertTrue(redis.getExpire(lockKey, TimeUnit.SECONDS) <= lockTtlBefore);
            assertEquals(passwordHashBefore, db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, teacherId));
        } finally { redis.delete(List.of(failureKey,lockKey)); }
    }

    @Test
    void concurrentSensitivePasswordFailuresStillFailClosedAfterLockThreshold() throws Exception {
        String token = tokenFor(teacherId);
        String failureKey = "auth:sensitive:account:" + teacherId + ":failures";
        String lockKey = "auth:sensitive:account:" + teacherId + ":locked";
        redis.delete(List.of(failureKey, lockKey));
        String passwordHashBefore = db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, teacherId);
        int requestCount = 8;
        CountDownLatch ready = new CountDownLatch(requestCount);
        CountDownLatch start = new CountDownLatch(1);
        try {
            try (var pool = Executors.newFixedThreadPool(requestCount)) {
                var futures = new java.util.ArrayList<java.util.concurrent.Future<org.springframework.test.web.servlet.MvcResult>>();
                for (int index = 0; index < requestCount; index++) {
                    futures.add(pool.submit(() -> {
                        ready.countDown();
                        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("password verification race did not start");
                        return mvc.perform(post("/api/v1/me/password-verifications")
                                        .header("Authorization", "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"password\":\"WrongPass!234\"}"))
                                .andReturn();
                    }));
                }
                assertTrue(ready.await(5, TimeUnit.SECONDS));
                start.countDown();
                for (var future : futures) {
                    var result = future.get(20, TimeUnit.SECONDS);
                    assertTrue(result.getResponse().getStatus() == 401 || result.getResponse().getStatus() == 429,
                            "unexpected concurrent verification status: " + result.getResponse().getStatus());
                }
            }
            assertTrue(Boolean.TRUE.equals(redis.hasKey(lockKey)) || Boolean.TRUE.equals(redis.hasKey(failureKey)),
                    "concurrent failures must leave account-scoped protection state");
            if (!Boolean.TRUE.equals(redis.hasKey(lockKey))) {
                rateLimits.recordFailure(failureKey, lockKey, 3, Duration.ofMinutes(5), Duration.ofMinutes(5));
            }
            mvc.perform(post("/api/v1/me/password-verifications")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"password\":\"TeacherPass!234\"}"))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.code").value("SENSITIVE_VERIFICATION_LOCKED"));
            assertEquals(passwordHashBefore, db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, teacherId));
        } finally {
            redis.delete(List.of(failureKey, lockKey));
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SENSITIVE_PASSWORD_LOCK_EXPIRY_ACCEPTANCE", matches = "true")
    void sensitivePasswordVerificationUnlocksAfterFiveMinutesOverHttp() throws Exception {
        String token = tokenFor(teacherId);
        String failureKey = "auth:sensitive:account:" + teacherId + ":failures";
        String lockKey = "auth:sensitive:account:" + teacherId + ":locked";
        redis.delete(List.of(failureKey, lockKey));
        long lockMillis = Duration.ofMinutes(5).toMillis();
        long waitLimitMillis = Duration.ofMinutes(5).plusSeconds(20).toMillis();
        try {
            for (int attempt = 0; attempt < 3; attempt++) {
                mvc.perform(post("/api/v1/me/password-verifications").header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"WrongPass!234\"}"))
                        .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_INVALID"));
            }
            assertEquals("3", redis.opsForValue().get(failureKey));
            assertEquals(Boolean.TRUE, redis.hasKey(lockKey));
            assertTrue(redis.getExpire(lockKey, TimeUnit.MILLISECONDS) >= lockMillis - 5_000);

            mvc.perform(post("/api/v1/me/password-verifications").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"TeacherPass!234\"}"))
                    .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("SENSITIVE_VERIFICATION_LOCKED"));
            assertEquals("3", redis.opsForValue().get(failureKey));

            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(waitLimitMillis);
            while (Boolean.TRUE.equals(redis.hasKey(lockKey)) && System.nanoTime() < deadline) {
                Thread.sleep(500);
            }
            assertEquals(Boolean.FALSE, redis.hasKey(lockKey), "the five-minute lock should expire without a request clearing it");

            mvc.perform(post("/api/v1/me/password-verifications").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"TeacherPass!234\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.verified").value(true));
            assertEquals(Boolean.FALSE, redis.hasKey(failureKey));
            assertEquals(Boolean.FALSE, redis.hasKey(lockKey));
        } finally {
            redis.delete(List.of(failureKey, lockKey));
        }
    }

    @Test
    void avatarUploadReadAndRemovalAreBoundToAuthenticatedOwner() throws Exception {
        byte[] png;
        try(var output=new ByteArrayOutputStream()){
            ImageIO.write(new BufferedImage(3,3,BufferedImage.TYPE_INT_ARGB),"png",output);png=output.toByteArray();
        }
        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file","face.bin","image/png",png))
                        .header("Authorization","Bearer "+tokenFor(teacherId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.avatarUrl").value("/api/v1/me/avatar"));
        assertEquals("SUCCESS",db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='AVATAR_REPLACE' ORDER BY id DESC LIMIT 1",String.class,teacherId));
        assertEquals(teacherId,db.queryForObject("SELECT owner_account_id FROM avatar_asset",Long.class));

        byte[] maximumBytePng = pngAtByteLimit(png, AvatarImageValidator.MAX_BYTES);
        assertEquals(AvatarImageValidator.MAX_BYTES, maximumBytePng.length);
        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file","byte-limit.png","image/png",maximumBytePng))
                        .header("Authorization","Bearer "+tokenFor(teacherId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.updated").value(true));
        assertEquals(AvatarImageValidator.MAX_BYTES, db.queryForObject(
                "SELECT size_bytes FROM avatar_asset WHERE owner_account_id=?", Integer.class, teacherId));

        byte[] maximumPixelPng = pngAtPixelLimit();
        assertTrue(maximumPixelPng.length < AvatarImageValidator.MAX_BYTES);
        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file","pixel-limit.png","image/png",maximumPixelPng))
                        .header("Authorization","Bearer "+tokenFor(teacherId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.updated").value(true));
        assertEquals("SUCCESS", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='AVATAR_REPLACE' ORDER BY id DESC LIMIT 1", String.class, teacherId));
        assertEquals(maximumPixelPng.length, db.queryForObject("SELECT size_bytes FROM avatar_asset WHERE owner_account_id=?", Integer.class, teacherId));

        byte[] jpeg;
        try (var output = new ByteArrayOutputStream()) {
            ImageIO.write(new BufferedImage(3, 3, BufferedImage.TYPE_INT_RGB), "jpeg", output);
            jpeg = output.toByteArray();
        }
        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file", "photo.dat", "image/jpeg", jpeg))
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isOk());
        assertEquals("image/jpeg", db.queryForObject("SELECT content_type FROM avatar_asset WHERE owner_account_id=?", String.class, teacherId));

        byte[] gif;
        try (var output = new ByteArrayOutputStream()) {
            ImageIO.write(new BufferedImage(3, 3, BufferedImage.TYPE_BYTE_INDEXED), "gif", output);
            gif = output.toByteArray();
        }
        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file", "photo.dat", "image/gif", gif))
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isOk());
        assertEquals("image/gif", db.queryForObject("SELECT content_type FROM avatar_asset WHERE owner_account_id=?", String.class, teacherId));

        byte[] webp = Base64.getDecoder().decode("UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA==");
        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file", "photo.dat", "image/webp", webp))
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isOk());
        assertEquals("image/webp", db.queryForObject("SELECT content_type FROM avatar_asset WHERE owner_account_id=?", String.class, teacherId));
        String originalObjectKey = db.queryForObject("SELECT object_key FROM avatar_asset WHERE owner_account_id=?", String.class, teacherId);

        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file", "empty.png", "image/png", new byte[0]))
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AVATAR_EMPTY"));
        assertEquals(originalObjectKey, db.queryForObject("SELECT object_key FROM avatar_asset WHERE owner_account_id=?", String.class, teacherId));
        assertEquals("AVATAR_EMPTY", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='AVATAR_REPLACE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, teacherId));

        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file", "vector.svg", "image/svg+xml", "<svg/>".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AVATAR_TYPE_INVALID"));
        assertEquals(originalObjectKey, db.queryForObject("SELECT object_key FROM avatar_asset WHERE owner_account_id=?", String.class, teacherId));
        assertEquals("AVATAR_TYPE_INVALID", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='AVATAR_REPLACE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, teacherId));

        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file", "spoofed.jpg", "image/jpeg", png))
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AVATAR_TYPE_INVALID"));
        assertEquals(originalObjectKey, db.queryForObject("SELECT object_key FROM avatar_asset WHERE owner_account_id=?", String.class, teacherId));
        assertEquals("AVATAR_TYPE_INVALID", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='AVATAR_REPLACE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, teacherId));

        byte[] undecodableWebp = {'R','I','F','F',0,0,0,0,'W','E','B','P','V','P','8',' '};
        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file", "fake.webp", "image/webp", undecodableWebp))
                        .header("Authorization", "Bearer " + tokenFor(teacherId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AVATAR_CONTENT_INVALID"));
        assertEquals(originalObjectKey, db.queryForObject("SELECT object_key FROM avatar_asset WHERE owner_account_id=?", String.class, teacherId));
        assertEquals("AVATAR_CONTENT_INVALID", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='AVATAR_REPLACE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, teacherId));

        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file","fake.png","image/png",new byte[]{1,2,3}))
                        .header("Authorization","Bearer "+tokenFor(teacherId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AVATAR_TYPE_INVALID"));
        assertEquals("AVATAR_TYPE_INVALID",db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='AVATAR_REPLACE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",String.class,teacherId));

        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file","oversized.png","image/png",
                                new byte[AvatarImageValidator.MAX_BYTES + 1]))
                        .header("Authorization","Bearer "+tokenFor(teacherId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AVATAR_TOO_LARGE"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM avatar_asset WHERE owner_account_id=?", Integer.class, teacherId));
        assertEquals(originalObjectKey, db.queryForObject("SELECT object_key FROM avatar_asset WHERE owner_account_id=?", String.class, teacherId));
        assertEquals("AVATAR_TOO_LARGE", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='AVATAR_REPLACE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1", String.class, teacherId));

        byte[] oversizedDimensions = pngWithDimensions(png, 5_000, 5_000);
        mvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file","oversized-dimensions.png","image/png",oversizedDimensions))
                        .header("Authorization","Bearer "+tokenFor(teacherId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AVATAR_DIMENSIONS_INVALID"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM avatar_asset WHERE owner_account_id=?", Integer.class, teacherId));
        assertEquals(originalObjectKey, db.queryForObject("SELECT object_key FROM avatar_asset WHERE owner_account_id=?", String.class, teacherId));
        assertEquals("AVATAR_DIMENSIONS_INVALID", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='AVATAR_REPLACE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1", String.class, teacherId));

        mvc.perform(get("/api/v1/me/avatar").header("Authorization","Bearer "+tokenFor(teacherId)))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentType("image/webp"));
        mvc.perform(get("/api/v1/me/avatar").header("Authorization","Bearer "+tokenFor(adminId))).andExpect(status().isNotFound());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/me/avatar")
                        .header("Authorization","Bearer "+tokenFor(teacherId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.avatarUrl").value(""));
        assertEquals("SUCCESS",db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='AVATAR_REMOVE' ORDER BY id DESC LIMIT 1",String.class,teacherId));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM avatar_asset WHERE owner_account_id=?",Integer.class,teacherId));
    }

    @Test
    void failedOldAvatarCleanupLeavesPersistentRetryJobAndKeepsReplacementActive() throws Exception {
        byte[] png;
        try(var output=new ByteArrayOutputStream()){
            ImageIO.write(new BufferedImage(3,3,BufferedImage.TYPE_INT_ARGB),"png",output);png=output.toByteArray();
        }
        var upload=new MockMultipartFile("file","face.png","image/png",png);
        Path root=Path.of(avatarProperties.getLocalRoot()).toAbsolutePath().normalize();
        AvatarMetadataService.AvatarAsset old=null;
        Path oldDirectory=null;
        try {
            avatars.replace(identity.currentUser(teacherId),upload);
            old=avatarMetadata.find(teacherId);
            assertTrue(old!=null);
            Path oldFile=root.resolve(old.objectKey());Files.delete(oldFile);
            oldDirectory=Files.createDirectory(oldFile);Files.writeString(oldDirectory.resolve("keep.txt"),"block cleanup");

            avatars.replace(identity.currentUser(teacherId),upload);

            var current=avatarMetadata.find(teacherId);
            assertTrue(current!=null&&!current.objectKey().equals(old.objectKey()));
            assertEquals(1,db.queryForObject("SELECT attempt_count FROM avatar_cleanup_job WHERE storage_provider=? AND object_key=?",Integer.class,old.provider(),old.objectKey()));
        } finally {
            avatars.remove(identity.currentUser(teacherId));
            if(oldDirectory!=null&&Files.exists(oldDirectory))try(var walk=Files.walk(oldDirectory)){walk.sorted(java.util.Comparator.reverseOrder()).forEach(path->{try{Files.deleteIfExists(path);}catch(java.io.IOException ignored){}});}
        }
    }

    @Test
    void statusAndPasswordChangesInvalidatePreviouslyIssuedTokens() throws Exception {
        String token = tokenFor(teacherId);

        identity.changeStatus(admin(), teacherId, "DISABLED");
        assertEquals("SUCCESS", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='ACCOUNT_STATUS_CHANGE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        identity.changeStatus(admin(), teacherId, "ACTIVE");
        assertEquals(2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_STATUS_CHANGE' AND outcome='SUCCESS' AND target_id=?",
                Integer.class, adminId, Long.toString(teacherId)));
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + tokenFor(teacherId))).andExpect(status().isOk());

        String beforeReset = tokenFor(teacherId);
        identity.resetPassword(admin(), teacherId, "ChangedPass!345");
        var resetAudit = db.queryForMap(
                "SELECT outcome,error_code,target_id FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PASSWORD_RESET' ORDER BY id DESC LIMIT 1",
                adminId);
        assertEquals("SUCCESS", resetAudit.get("outcome"));
        assertEquals(null, resetAudit.get("error_code"));
        assertEquals(Long.toString(teacherId), resetAudit.get("target_id").toString());
        assertFalse(resetAudit.toString().contains("ChangedPass!345"));
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + beforeReset)).andExpect(status().isUnauthorized());
        assertEquals("TEACHER", identity.authenticate("stage4-teacher", "ChangedPass!345").role());
    }

    @Test
    void fifthFailureAcrossUsernameAndBusinessNumberAliasesLocksAccount() {
        String failureKey = "auth:login:account:" + teacherId + ":failures";
        String lockKey = "auth:login:account:" + teacherId + ":locked";
        redis.delete(List.of(failureKey, lockKey));
        try {
            for (int i = 0; i < 4; i++) {
                assertThrows(ApiException.class, () -> identity.authenticate("teacher", "WrongPass!234"));
            }
            assertThrows(ApiException.class, () -> identity.authenticate("stage4-teacher", "WrongPass!234"));
            ApiException locked = assertThrows(ApiException.class,
                    () -> identity.authenticate("teacher", "TeacherPass!234"));

            assertEquals("INVALID_CREDENTIALS", locked.code());
            assertEquals(0, db.queryForObject("SELECT failed_login_count FROM iam_account WHERE id=?", Integer.class, teacherId));
            assertEquals("5", redis.opsForValue().get(failureKey), "username and business-number aliases share one counter");
            assertTrue(Boolean.TRUE.equals(redis.hasKey(lockKey)), "the fifth failure must create the account lock");
            long failureTtl = redis.getExpire(failureKey, TimeUnit.SECONDS);
            long lockTtl = redis.getExpire(lockKey, TimeUnit.SECONDS);
            assertTrue(failureTtl >= 840 && failureTtl <= 900,
                    "the first-failure counter window should retain about 15 minutes, remaining seconds=" + failureTtl);
            assertTrue(lockTtl >= 840 && lockTtl <= 900,
                    "the fifth failure should create a 15-minute lock, remaining seconds=" + lockTtl);
        } finally {
            redis.delete(List.of(failureKey, lockKey));
        }
    }

    @Test
    void boundStudentCannotChangeRoleUntilExplicitlyUnlinked() {
        ApiException error = assertThrows(ApiException.class,
                () -> identity.changeRole(admin(), studentAccountId, "TEACHER"));

        assertEquals("STUDENT_ACCOUNT_BOUND", error.code());
        assertEquals("STUDENT", db.queryForObject("SELECT role FROM iam_account WHERE id=?", String.class, studentAccountId));
        assertEquals(studentId, db.queryForObject("SELECT student_id FROM iam_account WHERE id=?", Long.class, studentAccountId));
    }

    @Test
    void tokenRoleMustMatchCurrentDatabaseRoleEvenWhenVersionMatches() throws Exception {
        CurrentUser teacher = identity.currentUser(teacherId);
        String mismatchedToken = jwt.issue(new CurrentUser(teacher.id(), teacher.username(), teacher.realName(),
                "COUNSELOR", teacher.authVersion(), teacher.studentId()));

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + mismatchedToken))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void lastActiveAdministratorCannotBeDisabledOrDemoted() {
        db.update("UPDATE iam_account SET status='DISABLED' WHERE username='admin-two'");

        ApiException statusError = assertThrows(ApiException.class,
                () -> identity.changeStatus(admin(), adminId, "DISABLED"));
        ApiException roleError = assertThrows(ApiException.class,
                () -> identity.changeRole(admin(), adminId, "TEACHER"));

        assertEquals("LAST_ACTIVE_ADMIN", statusError.code());
        assertEquals("LAST_ACTIVE_ADMIN", roleError.code());
        assertTrue("ACTIVE".equals(db.queryForObject("SELECT status FROM iam_account WHERE id=?", String.class, adminId)));
        assertEquals("ADMIN", db.queryForObject("SELECT role FROM iam_account WHERE id=?", String.class, adminId));
        assertEquals("LAST_ACTIVE_ADMIN", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='ACCOUNT_STATUS_CHANGE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
        assertEquals("LAST_ACTIVE_ADMIN", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='ACCOUNT_ROLE_CHANGE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void localAdminRecoveryEnforcesSingleActiveAdminAndInvalidatesOldCredentials() throws Exception {
        long secondAdminId = db.queryForObject("SELECT id FROM iam_account WHERE username='admin-two'", Long.class);
        int recoveryAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY'", Integer.class);
        assertThrows(IllegalStateException.class, identity::singleActiveAdministratorId);
        assertEquals(recoveryAuditsBefore,
                db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY'", Integer.class));

        db.update("UPDATE iam_account SET status='DISABLED' WHERE id=?", secondAdminId);
        assertEquals(adminId, identity.singleActiveAdministratorId());
        assertThrows(IllegalStateException.class, () -> identity.recoverAdminPassword(teacherId, "Recovery!Pass456"));

        String previousPassword = "Old!AccountPass789";
        db.update("UPDATE iam_account SET password_hash=? WHERE id=?", passwords.encode(previousPassword), adminId);
        long authVersionBefore = db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, adminId);
        String oldBearer = tokenFor(adminId);
        int recoveryFailuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE target_id=? AND action='ADMIN_PASSWORD_RECOVERY' AND outcome='FAILURE'",
                Integer.class, Long.toString(adminId));

        ApiException policyError = assertThrows(ApiException.class,
                () -> identity.recoverAdminPassword(adminId, "weak"));
        assertEquals("INVALID_PASSWORD", policyError.code());
        ApiException reuseError = assertThrows(ApiException.class,
                () -> identity.recoverAdminPassword(adminId, previousPassword));
        assertEquals("PASSWORD_REUSE", reuseError.code());
        assertEquals(authVersionBefore, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, adminId));
        assertTrue(passwords.matches(previousPassword,
                db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, adminId)));
        assertEquals(recoveryFailuresBefore + 2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE target_id=? AND action='ADMIN_PASSWORD_RECOVERY' AND outcome='FAILURE'",
                Integer.class, Long.toString(adminId)));

        String recoveryPassword = "Recovered!Pass456";
        String recoveredUsername = identity.recoverAdminPassword(adminId, recoveryPassword);
        assertEquals("admin", recoveredUsername);
        assertEquals(authVersionBefore + 1,
                db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, adminId));
        assertTrue(identity.mustChangePassword(adminId));
        String recoveredHash = db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, adminId);
        assertTrue(passwords.matches(recoveryPassword, recoveredHash));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY' AND target_id=? AND outcome='SUCCESS' AND error_code IS NULL",
                Integer.class, Long.toString(adminId)));
        var recoveryAudit = db.queryForMap(
                "SELECT action,outcome,error_code,target_type,target_id FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY' AND target_id=? ORDER BY id DESC LIMIT 1",
                Long.toString(adminId));
        assertFalse(recoveryAudit.toString().contains(recoveryPassword));
        mvc.perform(get("/api/v1/me/profile").header("Authorization", "Bearer " + oldBearer))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        db.update("UPDATE iam_account SET status='DISABLED' WHERE id=?", adminId);
        assertThrows(IllegalStateException.class, identity::singleActiveAdministratorId);
    }

    @Test
    void recoverAdminCommandRefusesNonLocalProfileWithoutChangingAccountOrAudit() {
        Map<String, Object> before = db.queryForMap(
                "SELECT username,role,status,auth_version,must_change_password FROM iam_account WHERE id=?", adminId);
        int recoveryAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY'", Integer.class);
        String[] arguments = {
                "recover-admin",
                "--spring.profiles.active=test",
                "--spring.datasource.url=" + URL,
                "--spring.datasource.username=" + System.getenv("MYSQL_TEST_USERNAME"),
                "--spring.datasource.password=" + System.getenv("MYSQL_TEST_PASSWORD"),
                "--spring.data.redis.host=127.0.0.1",
                "--spring.data.redis.port=" + REDIS_PORT,
                "--security.jwt.secret=stage-4-integration-secret-at-least-32-bytes"
        };

        IllegalStateException denied = assertThrows(IllegalStateException.class,
                () -> StudentSystemApplication.main(arguments));
        assertEquals("Administrator recovery is restricted to the local profile", denied.getMessage());
        assertEquals(before, db.queryForMap(
                "SELECT username,role,status,auth_version,must_change_password FROM iam_account WHERE id=?", adminId));
        assertTrue(passwords.matches("AdminPass!234",
                db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, adminId)));
        assertEquals(recoveryAuditsBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY'", Integer.class));
    }

    @Test
    void recoverAdminCommandResetsCredentialThroughLocalChildProcess() throws Exception {
        long secondAdminId = db.queryForObject("SELECT id FROM iam_account WHERE username='admin-two'", Long.class);
        db.update("UPDATE iam_account SET status='DISABLED' WHERE id=?", secondAdminId);
        String oldBearer = tokenFor(adminId);
        long authVersionBefore = db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, adminId);
        int recoveryAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY'", Integer.class);
        String recoveryPassword = "ChildRecovery!579";
        String javaExe = java.nio.file.Path.of(System.getProperty("java.home"), "bin", "java.exe").toString();
        ProcessBuilder builder = new ProcessBuilder(
                javaExe, "-cp", System.getProperty("java.class.path"), StudentSystemApplication.class.getName(),
                "recover-admin", "--spring.profiles.active=local",
                "--spring.datasource.url=" + URL,
                "--spring.datasource.username=" + System.getenv("MYSQL_TEST_USERNAME"),
                "--spring.datasource.password=" + System.getenv("MYSQL_TEST_PASSWORD"),
                "--spring.data.redis.host=" + REDIS_HOST,
                "--spring.data.redis.port=" + REDIS_PORT,
                "--security.jwt.secret=stage-4-integration-secret-at-least-32-bytes");
        builder.environment().put("ADMIN_RECOVERY_PASSWORD", recoveryPassword);
        builder.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        Process child = builder.start();
        assertTrue(child.waitFor(60, TimeUnit.SECONDS), "local recovery command did not exit");
        assertEquals(0, child.exitValue());

        assertEquals(authVersionBefore + 1,
                db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, adminId));
        assertTrue(identity.mustChangePassword(adminId));
        assertTrue(passwords.matches(recoveryPassword,
                db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, adminId)));
        assertEquals(recoveryAuditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY' AND outcome='SUCCESS' AND target_id=?",
                Integer.class, Long.toString(adminId)));
        Map<String, Object> recoveryAudit = db.queryForMap(
                "SELECT actor_id,action,outcome,error_code,target_type,target_id FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY' AND target_id=? ORDER BY id DESC LIMIT 1",
                Long.toString(adminId));
        assertEquals(null, recoveryAudit.get("actor_id"));
        assertFalse(recoveryAudit.toString().contains(recoveryPassword));
        mvc.perform(get("/api/v1/me/profile").header("Authorization", "Bearer " + oldBearer))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void recoverAdminCommandRejectsMissingAndInvalidEnvironmentPasswordWithoutCredentialMutation() throws Exception {
        long secondAdminId = db.queryForObject("SELECT id FROM iam_account WHERE username='admin-two'", Long.class);
        db.update("UPDATE iam_account SET status='DISABLED' WHERE id=?", secondAdminId);
        Map<String, Object> credentialBefore = db.queryForMap(
                "SELECT password_hash,auth_version,must_change_password FROM iam_account WHERE id=?", adminId);
        int recoveryAuditCountBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY'", Integer.class);

        Process missingPassword = startRecoveryCommandChild(null);
        assertTrue(missingPassword.waitFor(60, TimeUnit.SECONDS), "missing-password recovery command did not exit");
        assertTrue(missingPassword.exitValue() != 0);
        assertEquals(credentialBefore, db.queryForMap(
                "SELECT password_hash,auth_version,must_change_password FROM iam_account WHERE id=?", adminId));
        assertEquals(recoveryAuditCountBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY'", Integer.class));

        Process invalidPassword = startRecoveryCommandChild("weak");
        assertTrue(invalidPassword.waitFor(60, TimeUnit.SECONDS), "invalid-password recovery command did not exit");
        assertTrue(invalidPassword.exitValue() != 0);
        assertEquals(credentialBefore, db.queryForMap(
                "SELECT password_hash,auth_version,must_change_password FROM iam_account WHERE id=?", adminId));
        assertEquals(recoveryAuditCountBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY' AND outcome='FAILURE' AND error_code='INVALID_PASSWORD'",
                Integer.class));
        var failureAudit = db.queryForMap(
                "SELECT actor_id,action,outcome,error_code,target_type,target_id FROM audit_event WHERE action='ADMIN_PASSWORD_RECOVERY' ORDER BY id DESC LIMIT 1");
        assertEquals(null, failureAudit.get("actor_id"));
        assertFalse(failureAudit.toString().contains("weak"));
    }

    private Process startRecoveryCommandChild(String recoveryPassword) throws Exception {
        String javaExe = java.nio.file.Path.of(System.getProperty("java.home"), "bin", "java.exe").toString();
        ProcessBuilder builder = new ProcessBuilder(
                javaExe, "-cp", System.getProperty("java.class.path"), StudentSystemApplication.class.getName(),
                "recover-admin", "--spring.profiles.active=local",
                "--spring.datasource.url=" + URL,
                "--spring.datasource.username=" + System.getenv("MYSQL_TEST_USERNAME"),
                "--spring.datasource.password=" + System.getenv("MYSQL_TEST_PASSWORD"),
                "--spring.data.redis.host=" + REDIS_HOST,
                "--spring.data.redis.port=" + REDIS_PORT,
                "--security.jwt.secret=stage-4-integration-secret-at-least-32-bytes");
        builder.environment().remove("ADMIN_RECOVERY_PASSWORD");
        if (recoveryPassword != null) builder.environment().put("ADMIN_RECOVERY_PASSWORD", recoveryPassword);
        builder.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        return builder.start();
    }

    @Test
    void concurrentAdministratorDemotionsLeaveOneActiveAdministrator() throws Exception {
        long secondAdminId = db.queryForObject("SELECT id FROM iam_account WHERE username='admin-two'", Long.class);
        CurrentUser firstActor = identity.currentUser(adminId);
        CurrentUser secondActor = identity.currentUser(secondAdminId);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> demoteAfter(start, firstActor, adminId));
            var second = pool.submit(() -> demoteAfter(start, secondActor, secondAdminId));
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        }

        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE role='ADMIN' AND status='ACTIVE'", Integer.class));
    }

    @Test
    void rateLimitLockSurvivesApplicationContextRestart() {
        String suffix = UUID.randomUUID().toString();
        String failureKey = "stage4:test:restart:" + suffix + ":failures";
        String lockKey = "stage4:test:restart:" + suffix + ":locked";
        rateLimits.recordFailure(failureKey, lockKey, 1, Duration.ofMinutes(5), Duration.ofMinutes(5));
        ConfigurableApplicationContext restarted = null;
        try {
            Map<String,Object> properties = Map.of(
                    "spring.datasource.url", URL,
                    "spring.datasource.username", System.getenv("MYSQL_TEST_USERNAME"),
                    "spring.datasource.password", System.getenv("MYSQL_TEST_PASSWORD"),
                    "spring.data.redis.host", REDIS_HOST,
                    "spring.data.redis.port", REDIS_PORT,
                    "spring.flyway.enabled", "false",
                    "server.port", "0",
                    "security.jwt.secret", "stage-4-restart-test-secret-at-least-32-bytes",
                    "spring.main.banner-mode", "off");
            SpringApplication application = new SpringApplication(edu.stusystem.StudentSystemApplication.class);
            application.setWebApplicationType(WebApplicationType.SERVLET);
            application.setAdditionalProfiles("test");
            application.setDefaultProperties(properties);
            restarted = application.run("--server.port=0");
            assertTrue(restarted.getBean(AtomicRateLimitService.class).isLimited(lockKey));
        } finally {
            if (restarted != null) restarted.close();
            redis.delete(List.of(failureKey, lockKey));
        }
    }

    @Test
    void revokedBearerCredentialStaysRejectedAfterApplicationProcessRestart() throws Exception {
        String token = tokenFor(adminId);
        int port;
        try (var socket = new java.net.ServerSocket(0)) {
            port = socket.getLocalPort();
        }

        Process first = startApplicationProcess(port);
        try {
            assertEquals(200, processRequest(port, "/api/v1/me", token));
        } finally {
            first.destroyForcibly();
            assertTrue(first.waitFor(10, TimeUnit.SECONDS));
        }

        mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AUTH_LOGOUT' AND outcome='SUCCESS'",Integer.class,adminId));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AUTH_LOGOUT' AND target_id=?",Integer.class,adminId,Long.toString(adminId)));

        int restartedPort;
        try (var socket = new java.net.ServerSocket(0)) {
            restartedPort = socket.getLocalPort();
        }
        Process restarted = startApplicationProcess(restartedPort);
        try {
            assertEquals(401, processRequest(restartedPort, "/api/v1/me", token));
        } finally {
            restarted.destroyForcibly();
            assertTrue(restarted.waitFor(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void rateLimitLockIsVisibleToASeparateJvmProcess() throws Exception {
        String suffix=UUID.randomUUID().toString();String failures="stage4:test:process:"+suffix+":failures";String lock="stage4:test:process:"+suffix+":locked";
        rateLimits.recordFailure(failures,lock,1,Duration.ofMinutes(5),Duration.ofMinutes(5));
        var javaExe=java.nio.file.Path.of(System.getProperty("java.home"),"bin","java.exe").toString();
        Process child=new ProcessBuilder(javaExe,"-cp",System.getProperty("java.class.path"),RedisLockProbe.class.getName(),lock).redirectErrorStream(true).start();
        try {
            assertTrue(child.waitFor(15,TimeUnit.SECONDS));
            assertEquals(0,child.exitValue());
        } finally {
            if(child.isAlive())child.destroyForcibly();
            redis.delete(List.of(failures,lock));
        }
    }

    private boolean demoteAfter(CountDownLatch start, CurrentUser actor, long targetId) {
        try {
            if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("concurrent test did not start");
            identity.changeRole(actor, targetId, "TEACHER");
            return true;
        } catch (RuntimeException failure) {
            return false;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    private Process startApplicationProcess(int port) throws Exception {
        String javaExe = java.nio.file.Path.of(System.getProperty("java.home"), "bin", "java.exe").toString();
        ProcessBuilder builder = new ProcessBuilder(
                javaExe, "-cp", System.getProperty("java.class.path"),
                edu.stusystem.StudentSystemApplication.class.getName(),
                "--spring.profiles.active=test", "--spring.flyway.enabled=false",
                "--server.address=127.0.0.1", "--server.port=" + port);
        builder.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        Map<String, String> environment = builder.environment();
        environment.put("SPRING_DATASOURCE_URL", URL);
        environment.put("SPRING_DATASOURCE_USERNAME", System.getenv("MYSQL_TEST_USERNAME"));
        environment.put("SPRING_DATASOURCE_PASSWORD", System.getenv("MYSQL_TEST_PASSWORD"));
        environment.put("SPRING_DATA_REDIS_HOST", REDIS_HOST);
        environment.put("SPRING_DATA_REDIS_PORT", REDIS_PORT);
        environment.put("SECURITY_JWT_SECRET", "stage-4-integration-secret-at-least-32-bytes");
        Process process = builder.start();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            while (System.nanoTime() < deadline) {
                if (!process.isAlive()) throw new IllegalStateException("Application process exited during startup");
                try {
                    if (processRequest(port, "/actuator/health", null) == 200) return process;
                } catch (java.io.IOException ignored) {
                    Thread.sleep(200);
                }
            }
            throw new IllegalStateException("Application process did not become healthy");
        } catch (Exception failure) {
            process.destroyForcibly();
            process.waitFor(10, TimeUnit.SECONDS);
            throw failure;
        }
    }

    private int processRequest(int port, String path, String token) throws java.io.IOException {
        var connection = (java.net.HttpURLConnection) new java.net.URL("http://127.0.0.1:" + port + path).openConnection();
        connection.setConnectTimeout(1000);
        connection.setReadTimeout(2000);
        if (token != null) connection.setRequestProperty("Authorization", "Bearer " + token);
        try {
            return connection.getResponseCode();
        } finally {
            connection.disconnect();
        }
    }

    private long insertAccount(String businessNo, String username, String role, String password) {
        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES(?,?,?,?,?)",
                businessNo, username, passwords.encode(password), username, role);
        return db.queryForObject("SELECT id FROM iam_account WHERE business_no=?", Long.class, businessNo);
    }

    private MockMultipartFile accountWorkbook(List<List<String>> data) throws Exception {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("accounts");
            var headers = List.of("学号/工号", "用户名", "姓名", "邮箱", "手机号", "角色", "状态");
            var header = sheet.createRow(0);
            for (int column = 0; column < headers.size(); column++) header.createCell(column).setCellValue(headers.get(column));
            for (int row = 0; row < data.size(); row++) {
                var target = sheet.createRow(row + 1);
                for (int column = 0; column < headers.size(); column++) target.createCell(column).setCellValue(data.get(row).get(column));
            }
            workbook.write(output);
            return new MockMultipartFile("file", "accounts.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray());
        }
    }

    private MockMultipartFile gradeWorkbook(List<List<String>> data) throws Exception {
        try(var workbook=new XSSFWorkbook();var output=new ByteArrayOutputStream()){
            var sheet=workbook.createSheet("grades");var headers=List.of("学号","课程名称","学分","考核性质","学期编码","成绩");var header=sheet.createRow(0);
            for(int i=0;i<headers.size();i++)header.createCell(i).setCellValue(headers.get(i));
            for(int row=0;row<data.size();row++){var target=sheet.createRow(row+1);for(int column=0;column<headers.size();column++)target.createCell(column).setCellValue(data.get(row).get(column));}
            workbook.write(output);return new MockMultipartFile("file","grades.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",output.toByteArray());
        }
    }

    private static byte[] pngWithDimensions(byte[] source, int width, int height) {
        byte[] png = source.clone();
        ByteBuffer.wrap(png, 16, Integer.BYTES).putInt(width);
        ByteBuffer.wrap(png, 20, Integer.BYTES).putInt(height);
        CRC32 crc = new CRC32();
        crc.update(png, 12, 17);
        ByteBuffer.wrap(png, 29, Integer.BYTES).putInt((int) crc.getValue());
        return png;
    }

    private static byte[] pngAtPixelLimit() throws Exception {
        try (var output = new ByteArrayOutputStream()) {
            ImageIO.write(new BufferedImage(5_000, 4_000, BufferedImage.TYPE_BYTE_BINARY), "png", output);
            return output.toByteArray();
        }
    }

    private static byte[] pngAtByteLimit(byte[] source, int targetBytes) {
        int iendOffset = -1;
        for (int offset = 8; offset + 12 <= source.length; ) {
            int chunkLength = ByteBuffer.wrap(source, offset, Integer.BYTES).getInt();
            if (chunkLength < 0 || offset + 12L + chunkLength > source.length) throw new IllegalArgumentException("invalid PNG fixture");
            if (source[offset + 4] == 'I' && source[offset + 5] == 'E' && source[offset + 6] == 'N' && source[offset + 7] == 'D') {
                iendOffset = offset;
                break;
            }
            offset += 12 + chunkLength;
        }
        if (iendOffset < 0) throw new IllegalArgumentException("PNG IEND chunk missing");
        int ancillaryPayloadLength = targetBytes - source.length - 12;
        if (ancillaryPayloadLength < 0) throw new IllegalArgumentException("PNG fixture already exceeds target size");
        byte[] result = new byte[targetBytes];
        System.arraycopy(source, 0, result, 0, iendOffset);
        ByteBuffer.wrap(result, iendOffset, Integer.BYTES).putInt(ancillaryPayloadLength);
        result[iendOffset + 4] = 'r'; result[iendOffset + 5] = 'a'; result[iendOffset + 6] = 'N'; result[iendOffset + 7] = 'd';
        java.util.Arrays.fill(result, iendOffset + 8, iendOffset + 8 + ancillaryPayloadLength, (byte) 'x');
        CRC32 crc = new CRC32();
        crc.update(result, iendOffset + 4, 4 + ancillaryPayloadLength);
        ByteBuffer.wrap(result, iendOffset + 8 + ancillaryPayloadLength, Integer.BYTES).putInt((int) crc.getValue());
        System.arraycopy(source, iendOffset, result, iendOffset + 12 + ancillaryPayloadLength, source.length - iendOffset);
        return result;
    }

    private int gradeExportDataRows(long accountId, String... filters) throws Exception {
        var request = get("/api/v1/grades/export").header("Authorization", "Bearer " + tokenFor(accountId));
        for (int index = 0; index < filters.length; index += 2) {
            request.param(filters[index], filters[index + 1]);
        }
        byte[] workbookBytes = mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn().getResponse().getContentAsByteArray();
        try (var workbook = WorkbookFactory.create(new java.io.ByteArrayInputStream(workbookBytes))) {
            return workbook.getSheetAt(0).getLastRowNum();
        }
    }

    private long insertLinkedStudentAccount(long profileId) {
        long accountId = insertAccount("stage4-student", "student", "STUDENT", "StudentPass!234");
        db.update("UPDATE iam_account SET student_id=? WHERE id=?", profileId, accountId);
        db.update("UPDATE student_profile SET account_id=? WHERE id=?", accountId, profileId);
        return accountId;
    }

    private CurrentUser admin() { return identity.currentUser(adminId); }
    private String tokenFor(long accountId) { return jwt.issue(identity.currentUser(accountId)); }
}
