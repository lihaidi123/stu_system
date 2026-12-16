package edu.stusystem.service;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration contract for the documented administrator account lifecycle routes.
 *
 * Run only against an empty disposable schema whose name starts with stu_stage4_test.
 * This class intentionally does not reuse the existing account-security fixture.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".*stu_stage4_test.*")
class Stage4AccountLifecycleMySqlTest {
    private static final String URL = System.getenv("MYSQL_TEST_URL");
    private static final String REDIS_HOST = System.getenv().getOrDefault("REDIS_TEST_HOST", "127.0.0.1");
    private static final String REDIS_PORT = System.getenv().getOrDefault("REDIS_TEST_PORT", "6379");

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        if (URL == null || !URL.matches("jdbc:mysql://[^/]+/stu_stage4_test(?:_[A-Za-z0-9]+)*(?:\\?.*)?")) {
            throw new IllegalStateException("MYSQL_TEST_URL must target a dedicated stu_stage4_test database");
        }
        if (REDIS_PORT.equals("6379")) {
            throw new IllegalStateException("REDIS_TEST_PORT must target disposable Redis, never shared port 6379");
        }
        registry.add("spring.datasource.url", () -> URL);
        registry.add("spring.datasource.username", () -> System.getenv("MYSQL_TEST_USERNAME"));
        registry.add("spring.datasource.password", () -> System.getenv("MYSQL_TEST_PASSWORD"));
        registry.add("security.jwt.secret", () -> "stage-4-account-lifecycle-test-secret-32-bytes");
        registry.add("spring.data.redis.host", () -> REDIS_HOST);
        registry.add("spring.data.redis.port", () -> REDIS_PORT);
    }

    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired PasswordEncoder passwords;

    private long adminId;
    private long secondAdminId;
    private long teacherId;
    private long studentProfileId;
    private long studentAccountId;
    private long departmentId;
    private long classId;

    @BeforeEach
    void seedDisposableSchema() {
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

        adminId = insertAccount("lifecycle-admin", "lifecycle-admin", "ADMIN", "AdminPass!234", null);
        secondAdminId = insertAccount("lifecycle-admin-2", "lifecycle-admin-2", "ADMIN", "AdminTwo!234", null);
        teacherId = insertAccount("lifecycle-teacher", "lifecycle-teacher", "TEACHER", "TeacherPass!234", null);

        db.update("INSERT INTO academic_department(name) VALUES('Lifecycle Department')");
        departmentId = db.queryForObject("SELECT id FROM academic_department WHERE name='Lifecycle Department'", Long.class);
        db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES('Lifecycle Class',2099,?)", departmentId);
        classId = db.queryForObject("SELECT id FROM academic_class WHERE name='Lifecycle Class'", Long.class);
        db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES('lifecycle-student','Lifecycle Student',?,?,'Testing')",
                departmentId, classId);
        studentProfileId = db.queryForObject("SELECT id FROM student_profile WHERE student_no='lifecycle-student'", Long.class);
        studentAccountId = insertAccount("lifecycle-student", "lifecycle-student", "STUDENT", "StudentPass!234", studentProfileId);
        db.update("UPDATE student_profile SET account_id=? WHERE id=?", studentAccountId, studentProfileId);
    }

    @Test
    void getAccountDetailReturnsEditableProfileButNeverCredentials() throws Exception {
        mvc.perform(get("/api/v1/admin/accounts/{id}", teacherId)
                        .header("Authorization", bearer(adminId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(Long.toString(teacherId)))
                .andExpect(jsonPath("$.data.username").value("lifecycle-teacher"))
                .andExpect(jsonPath("$.data.realName").value("lifecycle-teacher"))
                .andExpect(jsonPath("$.data.role").value("TEACHER"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.password_hash").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.token").doesNotExist());
    }

    @Test
    void adminAccountCreationRejectsUnknownRoleWithoutCreatingIdentity() throws Exception {
        String body = "{\"businessNo\":\"invalid-role-account\",\"username\":\"invalid-role-user\","
                + "\"password\":\"InvalidRole!234\",\"realName\":\"Invalid Role\",\"role\":\"OBSERVER\"}";
        int accountsBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int identifiersBefore = db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier", Integer.class);
        int auditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId);

        mvc.perform(post("/api/v1/admin/accounts").header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ROLE"));

        assertEquals(accountsBefore, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(identifiersBefore, db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no='invalid-role-account' OR username='invalid-role-user'", Integer.class));
        assertEquals(auditsBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId));
        assertEquals("FAILURE", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' ORDER BY id DESC LIMIT 1", String.class, adminId));
        assertEquals("INVALID_ROLE", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' ORDER BY id DESC LIMIT 1", String.class, adminId));
    }

    @Test
    void adminAccountCreationRejectsWeakPasswordWithoutCreatingIdentity() throws Exception {
        String body = "{\"businessNo\":\"weak-password-account\",\"username\":\"weak-password-user\","
                + "\"password\":\"weakpass\",\"realName\":\"Weak Password\",\"role\":\"TEACHER\"}";
        int accountsBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int identifiersBefore = db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier", Integer.class);
        int auditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId);

        mvc.perform(post("/api/v1/admin/accounts").header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PASSWORD"));

        assertEquals(accountsBefore, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(identifiersBefore, db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no='weak-password-account' OR username='weak-password-user'", Integer.class));
        assertEquals(auditsBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId));
        assertEquals("FAILURE", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' ORDER BY id DESC LIMIT 1", String.class, adminId));
        assertEquals("INVALID_PASSWORD", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' ORDER BY id DESC LIMIT 1", String.class, adminId));
    }

    @Test
    void adminAccountCreationRejectsMalformedEmailAndPhoneWithoutMutation() throws Exception {
        int accountsBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int identifiersBefore = db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier", Integer.class);
        int auditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId);

        String invalidEmail = "{\"businessNo\":\"invalid-email-account\",\"username\":\"invalid-email-user\","
                + "\"password\":\"ValidCreate!234\",\"realName\":\"Invalid Email\",\"role\":\"TEACHER\",\"email\":\"bad-email\"}";
        mvc.perform(post("/api/v1/admin/accounts").header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(invalidEmail))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_EMAIL"));

        String invalidPhone = "{\"businessNo\":\"invalid-phone-account\",\"username\":\"invalid-phone-user\","
                + "\"password\":\"ValidCreate!234\",\"realName\":\"Invalid Phone\",\"role\":\"TEACHER\",\"phone\":\"12345\"}";
        mvc.perform(post("/api/v1/admin/accounts").header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(invalidPhone))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PHONE"));

        assertEquals(accountsBefore, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(identifiersBefore, db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no IN ('invalid-email-account','invalid-phone-account') OR username IN ('invalid-email-user','invalid-phone-user')", Integer.class));
        assertEquals(auditsBefore + 2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='INVALID_EMAIL'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='INVALID_PHONE'", Integer.class, adminId));
    }

    @Test
    void adminStatusChangeRejectsUnknownStatusWithoutMutation() throws Exception {
        Map<String, Object> accountBefore = db.queryForMap(
                "SELECT role,status,auth_version,deleted_at,must_change_password FROM iam_account WHERE id=?", teacherId);
        int classGrantsBefore = db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId);
        int courseGrantsBefore = db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId);
        int statusAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_STATUS_CHANGE'", Integer.class, adminId);

        mvc.perform(put("/api/v1/admin/accounts/{id}/status", teacherId).header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"status\":\"PAUSED\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_STATUS"));

        assertEquals(accountBefore, db.queryForMap(
                "SELECT role,status,auth_version,deleted_at,must_change_password FROM iam_account WHERE id=?", teacherId));
        assertEquals(classGrantsBefore, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId));
        assertEquals(courseGrantsBefore, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(statusAuditsBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_STATUS_CHANGE'", Integer.class, adminId));
        assertEquals("FAILURE", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='ACCOUNT_STATUS_CHANGE' ORDER BY id DESC LIMIT 1", String.class, adminId));
        assertEquals("INVALID_STATUS", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='ACCOUNT_STATUS_CHANGE' ORDER BY id DESC LIMIT 1", String.class, adminId));
    }

    @Test
    void adminRoleChangeRejectsUnknownRoleWithoutMutation() throws Exception {
        Map<String, Object> accountBefore = db.queryForMap(
                "SELECT role,status,auth_version,deleted_at,must_change_password FROM iam_account WHERE id=?", teacherId);
        int classGrantsBefore = db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId);
        int courseGrantsBefore = db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId);
        int roleAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_ROLE_CHANGE'", Integer.class, adminId);

        mvc.perform(put("/api/v1/admin/accounts/{id}/role", teacherId).header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"role\":\"OBSERVER\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ROLE"));

        assertEquals(accountBefore, db.queryForMap(
                "SELECT role,status,auth_version,deleted_at,must_change_password FROM iam_account WHERE id=?", teacherId));
        assertEquals(classGrantsBefore, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId));
        assertEquals(courseGrantsBefore, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(roleAuditsBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_ROLE_CHANGE'", Integer.class, adminId));
        assertEquals("FAILURE", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='ACCOUNT_ROLE_CHANGE' ORDER BY id DESC LIMIT 1", String.class, adminId));
        assertEquals("INVALID_ROLE", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='ACCOUNT_ROLE_CHANGE' ORDER BY id DESC LIMIT 1", String.class, adminId));
    }

    @Test
    void nonAdministratorsCannotReadPatchOrDeleteAccountDetails() throws Exception {
        long counselorId = insertAccount("lifecycle-scope-counselor", "lifecycle-scope-counselor", "COUNSELOR", "CounselorScope!234", null);
        List<Long> nonAdminIds = List.of(teacherId, counselorId, studentAccountId);
        Map<String, Object> before = db.queryForMap(
                "SELECT real_name,email,phone,role,status,auth_version,deleted_at FROM iam_account WHERE id=?", teacherId);
        int classGrantsBefore = db.queryForObject("SELECT COUNT(*) FROM staff_class_scope", Integer.class);
        int courseGrantsBefore = db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope", Integer.class);
        int profileUpdateAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_PROFILE_UPDATE' AND outcome='SUCCESS'", Integer.class);
        int deleteAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_DELETE' AND outcome='SUCCESS'", Integer.class);

        for (long actorId : nonAdminIds) {
            String authorization = bearer(actorId);
            mvc.perform(get("/api/v1/admin/accounts").header("Authorization", authorization))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(get("/api/v1/admin/accounts/{id}", teacherId).header("Authorization", authorization))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(patch("/api/v1/admin/accounts/{id}", teacherId).header("Authorization", authorization)
                            .contentType("application/json").content("{\"realName\":\"Unauthorized Change\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(delete("/api/v1/admin/accounts/{id}", teacherId).header("Authorization", authorization))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        assertEquals(before, db.queryForMap(
                "SELECT real_name,email,phone,role,status,auth_version,deleted_at FROM iam_account WHERE id=?", teacherId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE id=? AND deleted_at IS NULL", Integer.class, teacherId));
        assertEquals(classGrantsBefore, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope", Integer.class));
        assertEquals(courseGrantsBefore, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope", Integer.class));
        assertEquals(profileUpdateAuditsBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_PROFILE_UPDATE' AND outcome='SUCCESS'", Integer.class));
        assertEquals(deleteAuditsBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_DELETE' AND outcome='SUCCESS'", Integer.class));
    }

    @Test
    void accountDirectoryAppliesServerSideFiltersAndPagination() throws Exception {
        insertAccount("lifecycle-teacher-2", "lifecycle-teacher-2", "TEACHER", "TeacherTwo!234", null);
        insertAccount("lifecycle-counselor", "lifecycle-counselor", "COUNSELOR", "CounselorPass!234", null);
        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role,status) "
                        + "VALUES('lifecycle-disabled','lifecycle-disabled','not-used','Disabled Fixture','TEACHER','DISABLED')");
        String adminBearer = bearer(adminId);
        int accountRowsBeforeReads = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int auditRowsBeforeReads = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);

        mvc.perform(get("/api/v1/admin/accounts").param("page", "1").param("pageSize", "2")
                        .header("Authorization", adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(7))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2));
        mvc.perform(get("/api/v1/admin/accounts").param("page", "2").param("pageSize", "2")
                        .header("Authorization", adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2));
        mvc.perform(get("/api/v1/admin/accounts").param("role", "STUDENT")
                        .param("keyword", "lifecycle-student").param("page", "1").param("pageSize", "20")
                        .header("Authorization", adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].student_id").value(Long.toString(studentProfileId)));
        Map<String, Integer> expectedRoleCounts = Map.of(
                "ADMIN", 2, "TEACHER", 3, "COUNSELOR", 1, "STUDENT", 1);
        for (var roleCount : expectedRoleCounts.entrySet()) {
            mvc.perform(get("/api/v1/admin/accounts").param("role", roleCount.getKey())
                            .header("Authorization", adminBearer))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(roleCount.getValue()));
        }
        mvc.perform(get("/api/v1/admin/accounts").param("status", "ACTIVE")
                        .header("Authorization", adminBearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(6));
        mvc.perform(get("/api/v1/admin/accounts").param("status", "DISABLED")
                        .header("Authorization", adminBearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].username").value("lifecycle-disabled"));
        mvc.perform(get("/api/v1/admin/accounts").param("role", "TEACHER").param("status", "DISABLED")
                        .param("keyword", "lifecycle-disabled").header("Authorization", adminBearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].role").value("TEACHER"))
                .andExpect(jsonPath("$.data.items[0].status").value("DISABLED"));
        mvc.perform(get("/api/v1/admin/accounts").param("role", "UNKNOWN")
                        .header("Authorization", adminBearer))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ROLE"));
        mvc.perform(get("/api/v1/admin/accounts").param("status", "PAUSED")
                        .header("Authorization", adminBearer))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_STATUS"));
        mvc.perform(get("/api/v1/admin/accounts").param("pageSize", "101")
                        .header("Authorization", adminBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/v1/admin/accounts").param("page", "not-a-number")
                        .header("Authorization", adminBearer))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        assertEquals(accountRowsBeforeReads, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(auditRowsBeforeReads, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
    }

    @Test
    void studentAccountBatchCreatesForcedChangeAccountsAndRetrySkipsWithoutReplacingPassword() throws Exception {
        long firstProfile = insertUnboundStudent("batch-student-01", "Batch Student One");
        long secondProfile = insertUnboundStudent("batch-student-02", "Batch Student Two");
        String adminBearer = bearer(adminId);
        String request = "{\"studentIds\":[\"" + firstProfile + "\",\"" + firstProfile + "\",\"" + secondProfile
                + "\"],\"temporaryPassword\":\"BatchTemp!234\"}";

        mvc.perform(post("/api/v1/admin/student-accounts").header("Authorization", adminBearer)
                        .contentType("application/json").content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.created").value(2))
                .andExpect(jsonPath("$.data.skipped").value(0))
                .andExpect(jsonPath("$.data.failed").value(0));

        Long firstAccount = db.queryForObject("SELECT account_id FROM student_profile WHERE id=?", Long.class, firstProfile);
        String firstHash = db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, firstAccount);
        assertEquals("STUDENT", db.queryForObject("SELECT role FROM iam_account WHERE id=?", String.class, firstAccount));
        assertEquals(firstProfile, db.queryForObject("SELECT student_id FROM iam_account WHERE id=?", Long.class, firstAccount));
        assertEquals(true, db.queryForObject("SELECT must_change_password FROM iam_account WHERE id=?", Boolean.class, firstAccount));
        assertTrue(passwords.matches("BatchTemp!234", firstHash));

        mvc.perform(post("/api/v1/admin/student-accounts").header("Authorization", adminBearer)
                        .contentType("application/json").content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.created").value(0))
                .andExpect(jsonPath("$.data.skipped").value(2))
                .andExpect(jsonPath("$.data.failed").value(0));
        assertEquals(firstHash, db.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, firstAccount));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE student_id IN (?,?) AND must_change_password=1", Integer.class, firstProfile, secondProfile));
        assertEquals("SUCCESS", db.queryForObject("SELECT outcome FROM audit_event WHERE action='STUDENT_ACCOUNT_GENERATE' AND actor_id=? ORDER BY id DESC LIMIT 1", String.class, adminId));

        String forcedBearer = bearer(firstAccount);
        mvc.perform(get("/api/v1/me/profile").header("Authorization", forcedBearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.mustChangePassword").value(true));
        mvc.perform(get("/api/v1/me").header("Authorization", forcedBearer)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/grades").header("Authorization", forcedBearer))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        mvc.perform(patch("/api/v1/me/contact").header("Authorization", forcedBearer)
                        .contentType("application/json").content("{\"phone\":\"13800000055\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        mvc.perform(put("/api/v1/me/password").header("Authorization", forcedBearer)
                        .contentType("application/json").content("{\"oldPassword\":\"BatchTemp!234\",\"newPassword\":\"BatchChanged!567\"}"))
                .andExpect(status().isOk());
        assertEquals(false, db.queryForObject("SELECT must_change_password FROM iam_account WHERE id=?", Boolean.class, firstAccount));
        mvc.perform(get("/api/v1/me/profile").header("Authorization", forcedBearer)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/grades").header("Authorization", bearer(firstAccount))).andExpect(status().isOk());

        mvc.perform(post("/api/v1/admin/student-accounts").header("Authorization", bearer(teacherId))
                        .contentType("application/json").content(request))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousAndNonAdministratorsCannotGenerateStudentAccounts() throws Exception {
        long counselorId = insertAccount("lifecycle-denied-counselor", "lifecycle-denied-counselor", "COUNSELOR", "CounselorPass!234", null);
        long unboundOne = insertUnboundStudent("denied-generate-01", "Denied Generate One");
        long unboundTwo = insertUnboundStudent("denied-generate-02", "Denied Generate Two");
        String body = "{\"studentIds\":[\"" + unboundOne + "\",\"" + unboundTwo
                + "\"],\"temporaryPassword\":\"GenerateTemp!234\"}";
        int accountsBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int auditBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        int boundProfilesBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE account_id IS NOT NULL", Integer.class);

        mvc.perform(post("/api/v1/admin/student-accounts").contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        for (long accountId : List.of(teacherId, counselorId, studentAccountId)) {
            mvc.perform(post("/api/v1/admin/student-accounts").header("Authorization", bearer(accountId))
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        assertEquals(accountsBefore, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(auditBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        assertEquals(boundProfilesBefore, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE account_id IS NOT NULL", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE student_id IN (?,?)", Integer.class, unboundOne, unboundTwo));
        assertEquals(null, db.queryForObject("SELECT account_id FROM student_profile WHERE id=?", Long.class, unboundOne));
        assertEquals(null, db.queryForObject("SELECT account_id FROM student_profile WHERE id=?", Long.class, unboundTwo));
    }

    @Test
    void concurrentAdministratorsGenerateTheSameStudentAccountsExactlyOnce() throws Exception {
        long firstProfile = insertUnboundStudent("batch-race-01", "Batch Race One");
        long secondProfile = insertUnboundStudent("batch-race-02", "Batch Race Two");
        String body = "{\"studentIds\":[\"" + firstProfile + "\",\"" + secondProfile
                + "\"],\"temporaryPassword\":\"GenerateRace!234\"}";
        int accountRowsBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int auditRowsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_GENERATE'", Integer.class);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> generateStudentAccountsAfterBarrier(adminId, body, ready, start));
            var second = pool.submit(() -> generateStudentAccountsAfterBarrier(secondAdminId, body, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var firstResponse = first.get(20, TimeUnit.SECONDS).getResponse();
            var secondResponse = second.get(20, TimeUnit.SECONDS).getResponse();
            assertEquals(200, firstResponse.getStatus(), firstResponse.getContentAsString());
            assertEquals(200, secondResponse.getStatus(), secondResponse.getContentAsString());
            int totalCreated = com.jayway.jsonpath.JsonPath.parse(firstResponse.getContentAsString()).read("$.data.created", Integer.class)
                    + com.jayway.jsonpath.JsonPath.parse(secondResponse.getContentAsString()).read("$.data.created", Integer.class);
            int totalSkipped = com.jayway.jsonpath.JsonPath.parse(firstResponse.getContentAsString()).read("$.data.skipped", Integer.class)
                    + com.jayway.jsonpath.JsonPath.parse(secondResponse.getContentAsString()).read("$.data.skipped", Integer.class);
            assertEquals(2, totalCreated, firstResponse.getContentAsString() + secondResponse.getContentAsString());
            assertEquals(2, totalSkipped, firstResponse.getContentAsString() + secondResponse.getContentAsString());
        }

        assertEquals(accountRowsBefore + 2, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE student_id IN (?,?) AND role='STUDENT' AND must_change_password=1", Integer.class, firstProfile, secondProfile));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id IN (?,?) AND account_id IS NOT NULL", Integer.class, firstProfile, secondProfile));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no IN ('batch-race-01','batch-race-02')", Integer.class));
        assertEquals(auditRowsBefore + 2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_GENERATE'", Integer.class));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_GENERATE' AND outcome='SUCCESS'", Integer.class));
    }

    @Test
    void concurrentAdministratorsGeneratePartiallyOverlappingStudentSetsExactlyOnce() throws Exception {
        long firstProfile = insertUnboundStudent("batch-overlap-01", "Batch Overlap One");
        long sharedProfile = insertUnboundStudent("batch-overlap-02", "Batch Overlap Shared");
        long thirdProfile = insertUnboundStudent("batch-overlap-03", "Batch Overlap Three");
        String firstBody = "{\"studentIds\":[\"" + firstProfile + "\",\"" + sharedProfile
                + "\"],\"temporaryPassword\":\"OverlapRace!234\"}";
        String secondBody = "{\"studentIds\":[\"" + sharedProfile + "\",\"" + thirdProfile
                + "\"],\"temporaryPassword\":\"OverlapRace!234\"}";
        int accountRowsBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int auditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_GENERATE'", Integer.class);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> generateStudentAccountsAfterBarrier(adminId, firstBody, ready, start));
            var second = pool.submit(() -> generateStudentAccountsAfterBarrier(secondAdminId, secondBody, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var firstResponse = first.get(20, TimeUnit.SECONDS).getResponse();
            var secondResponse = second.get(20, TimeUnit.SECONDS).getResponse();
            assertEquals(200, firstResponse.getStatus(), firstResponse.getContentAsString());
            assertEquals(200, secondResponse.getStatus(), secondResponse.getContentAsString());
            int totalCreated = com.jayway.jsonpath.JsonPath.parse(firstResponse.getContentAsString()).read("$.data.created", Integer.class)
                    + com.jayway.jsonpath.JsonPath.parse(secondResponse.getContentAsString()).read("$.data.created", Integer.class);
            int totalSkipped = com.jayway.jsonpath.JsonPath.parse(firstResponse.getContentAsString()).read("$.data.skipped", Integer.class)
                    + com.jayway.jsonpath.JsonPath.parse(secondResponse.getContentAsString()).read("$.data.skipped", Integer.class);
            assertEquals(3, totalCreated, firstResponse.getContentAsString() + secondResponse.getContentAsString());
            assertEquals(1, totalSkipped, firstResponse.getContentAsString() + secondResponse.getContentAsString());
        }

        assertEquals(accountRowsBefore + 3, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(3, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE student_id IN (?,?,?) AND role='STUDENT' AND must_change_password=1",
                Integer.class, firstProfile, sharedProfile, thirdProfile));
        assertEquals(3, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id IN (?,?,?) AND account_id IS NOT NULL",
                Integer.class, firstProfile, sharedProfile, thirdProfile));
        assertEquals(3, db.queryForObject("SELECT COUNT(*) FROM student_profile p JOIN iam_account a ON a.id=p.account_id AND a.student_id=p.id WHERE p.id IN (?,?,?)",
                Integer.class, firstProfile, sharedProfile, thirdProfile));
        assertEquals(auditsBefore + 2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_GENERATE'", Integer.class));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_GENERATE' AND outcome='SUCCESS'", Integer.class));
    }

    @Test
    void concurrentAllUnboundAndExplicitStudentAccountGenerationKeepsOneBindingPerProfile() throws Exception {
        long firstProfile = insertUnboundStudent("batch-mode-race-01", "Batch Mode Race One");
        long secondProfile = insertUnboundStudent("batch-mode-race-02", "Batch Mode Race Two");
        String allUnboundBody = "{\"allUnbound\":true,\"temporaryPassword\":\"ModeRace!234\"}";
        String explicitBody = "{\"studentIds\":[\"" + firstProfile + "\"],\"temporaryPassword\":\"ModeRace!234\"}";
        int accountRowsBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int auditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_GENERATE'", Integer.class);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var pool = Executors.newFixedThreadPool(2)) {
            var allUnbound = pool.submit(() -> generateStudentAccountsAfterBarrier(adminId, allUnboundBody, ready, start));
            var explicit = pool.submit(() -> generateStudentAccountsAfterBarrier(secondAdminId, explicitBody, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var allResponse = allUnbound.get(20, TimeUnit.SECONDS).getResponse();
            var explicitResponse = explicit.get(20, TimeUnit.SECONDS).getResponse();
            assertEquals(200, allResponse.getStatus(), allResponse.getContentAsString());
            assertEquals(200, explicitResponse.getStatus(), explicitResponse.getContentAsString());
            int totalCreated = com.jayway.jsonpath.JsonPath.parse(allResponse.getContentAsString()).read("$.data.created", Integer.class)
                    + com.jayway.jsonpath.JsonPath.parse(explicitResponse.getContentAsString()).read("$.data.created", Integer.class);
            int totalSkipped = com.jayway.jsonpath.JsonPath.parse(allResponse.getContentAsString()).read("$.data.skipped", Integer.class)
                    + com.jayway.jsonpath.JsonPath.parse(explicitResponse.getContentAsString()).read("$.data.skipped", Integer.class);
            assertEquals(2, totalCreated, allResponse.getContentAsString() + explicitResponse.getContentAsString());
            assertTrue(totalSkipped == 0 || totalSkipped == 1, allResponse.getContentAsString() + explicitResponse.getContentAsString());
        }

        assertEquals(accountRowsBefore + 2, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE student_id IN (?,?) AND role='STUDENT' AND must_change_password=1",
                Integer.class, firstProfile, secondProfile));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id IN (?,?) AND account_id IS NOT NULL",
                Integer.class, firstProfile, secondProfile));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM student_profile p JOIN iam_account a ON a.id=p.account_id AND a.student_id=p.id WHERE p.id IN (?,?)",
                Integer.class, firstProfile, secondProfile));
        assertEquals(auditsBefore + 2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_GENERATE'", Integer.class));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_GENERATE' AND outcome='SUCCESS'", Integer.class));
    }

    private org.springframework.test.web.servlet.MvcResult generateStudentAccountsAfterBarrier(
            long actorId, String body, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("student-account generation race did not start");
        return mvc.perform(post("/api/v1/admin/student-accounts").header("Authorization", bearer(actorId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body))
                .andReturn();
    }

    @Test
    void studentAccountBatchPreflightFailureCreatesNoAccounts() throws Exception {
        long validProfile = insertUnboundStudent("batch-valid", "Batch Valid");
        long invalidProfile = insertUnboundStudent("1234567890123456789012345678901", "Batch Invalid");
        long missingProfile = invalidProfile + 1000000;
        String request = "{\"studentIds\":[\"" + validProfile + "\",\"" + invalidProfile
                + "\",\"" + missingProfile + "\"],\"temporaryPassword\":\"BatchTemp!234\"}";
        mvc.perform(post("/api/v1/admin/student-accounts").header("Authorization", bearer(adminId))
                        .contentType("application/json").content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.created").value(0))
                .andExpect(jsonPath("$.data.failed").value(3))
                .andExpect(jsonPath("$.data.rows[?(@.code=='STUDENT_IDENTITY_INVALID')]" ).exists())
                .andExpect(jsonPath("$.data.rows[?(@.code=='STUDENT_PROFILE_NOT_FOUND')]" ).exists())
                .andExpect(jsonPath("$.data.rows[?(@.code=='BATCH_ABORTED')]" ).exists());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE student_id IN (?,?)", Integer.class, validProfile, invalidProfile));
        assertEquals(null, db.queryForObject("SELECT account_id FROM student_profile WHERE id=?", Long.class, validProfile));
    }

    @Test
    void studentAccountBatchRejectsInvalidSelectionShapesWithoutMutation() throws Exception {
        int accountsBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int profileBindingsBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE account_id IS NOT NULL", Integer.class);
        int accountBindingsBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE student_id IS NOT NULL", Integer.class);
        int auditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_GENERATE'", Integer.class, adminId);
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder[] requests = {
                post("/api/v1/admin/student-accounts").contentType("application/json")
                        .content("{\"studentIds\":[],\"temporaryPassword\":\"BatchTemp!234\"}"),
                post("/api/v1/admin/student-accounts").contentType("application/json")
                        .content("{\"studentIds\":[\"" + studentProfileId + "\"],\"allUnbound\":true,\"temporaryPassword\":\"BatchTemp!234\"}"),
                post("/api/v1/admin/student-accounts").contentType("application/json")
                        .content("{\"studentIds\":[\"not-an-id\"],\"temporaryPassword\":\"BatchTemp!234\"}"),
                post("/api/v1/admin/student-accounts").contentType("application/json")
                        .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(Map.of(
                                "studentIds", java.util.stream.LongStream.rangeClosed(1, 1001).mapToObj(Long::toString).toList(),
                                "temporaryPassword", "BatchTemp!234")))
        };
        List<String> expectedCodes = List.of("EMPTY_BATCH", "INVALID_SELECTION", "INVALID_STUDENT_ID", "BATCH_TOO_LARGE");
        for (int i = 0; i < requests.length; i++) {
            mvc.perform(requests[i].header("Authorization", bearer(adminId)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(expectedCodes.get(i)));
        }

        assertEquals(accountsBefore, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(profileBindingsBefore, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE account_id IS NOT NULL", Integer.class));
        assertEquals(accountBindingsBefore, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE student_id IS NOT NULL", Integer.class));
        assertEquals(auditsBefore + expectedCodes.size(), db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_GENERATE'", Integer.class, adminId));
        for (String code : expectedCodes) {
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_GENERATE' AND outcome='FAILURE' AND error_code=?",
                    Integer.class, adminId, code));
        }
    }

    @Test
    void studentAccountBatchCanGenerateAllCurrentlyUnboundProfiles() throws Exception {
        long profileId = insertUnboundStudent("batch-all-student", "Batch All Student");
        mvc.perform(post("/api/v1/admin/student-accounts").header("Authorization", bearer(adminId))
                        .contentType("application/json").content("{\"allUnbound\":true,\"temporaryPassword\":\"BatchTemp!234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.created").value(1))
                .andExpect(jsonPath("$.data.skipped").value(0))
                .andExpect(jsonPath("$.data.failed").value(0));
        assertEquals(profileId, db.queryForObject("SELECT student_id FROM iam_account WHERE business_no='batch-all-student'", Long.class));
        assertEquals(true, db.queryForObject("SELECT must_change_password FROM iam_account WHERE business_no='batch-all-student'", Boolean.class));
    }

    @Test
    void studentAccountBatchUnexpectedInsertFailureRollsBackEveryAccountAndBinding() throws Exception {
        long firstProfile = insertUnboundStudent("batch-rollback-01", "Batch Rollback One");
        long secondProfile = insertUnboundStudent("batch-rollback-02", "Batch Rollback Two");
        db.execute("CREATE TRIGGER trg_test_student_batch_failure BEFORE INSERT ON iam_account FOR EACH ROW "
                + "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='isolated batch rollback fixture'");
        try {
            String request = "{\"studentIds\":[\"" + firstProfile + "\",\"" + secondProfile
                    + "\"],\"temporaryPassword\":\"BatchTemp!234\"}";
            mvc.perform(post("/api/v1/admin/student-accounts").header("Authorization", bearer(adminId))
                            .contentType("application/json").content(request))
                    .andExpect(status().is5xxServerError());
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE business_no LIKE 'batch-rollback-%'", Integer.class));
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id IN (?,?) AND account_id IS NOT NULL", Integer.class, firstProfile, secondProfile));
            assertEquals("FAILURE", db.queryForObject("SELECT outcome FROM audit_event WHERE action='STUDENT_ACCOUNT_GENERATE' AND actor_id=? ORDER BY id DESC LIMIT 1", String.class, adminId));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS trg_test_student_batch_failure");
        }
    }

    @Test
    void administratorPasswordResetRequiresNewPasswordBeforeOrdinaryRoutes() throws Exception {
        mvc.perform(put("/api/v1/admin/accounts/{id}/password", teacherId)
                        .header("Authorization", bearer(adminId)).contentType("application/json")
                        .content("{\"newPassword\":\"ResetTemp!234\"}"))
                .andExpect(status().isOk());
        assertEquals(true, db.queryForObject("SELECT must_change_password FROM iam_account WHERE id=?", Boolean.class, teacherId));
        String oldVersionToken = bearer(teacherId);
        mvc.perform(get("/api/v1/grades").header("Authorization", oldVersionToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        mvc.perform(put("/api/v1/me/password").header("Authorization", oldVersionToken)
                        .contentType("application/json").content("{\"oldPassword\":\"ResetTemp!234\",\"newPassword\":\"TeacherNext!567\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/grades").header("Authorization", bearer(teacherId))).andExpect(status().isOk());
    }

    @Test
    void patchAccountUpdatesOnlyProfileAndContactFields() throws Exception {
        mvc.perform(patch("/api/v1/admin/accounts/{id}", teacherId)
                        .header("Authorization", bearer(adminId))
                        .contentType("application/json")
                        .content("""
                                {"realName":"Updated Teacher","email":"Teacher@Example.Test","phone":"13800000011"}
                                """))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/admin/accounts/{id}", teacherId)
                        .header("Authorization", bearer(adminId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.realName").value("Updated Teacher"))
                .andExpect(jsonPath("$.data.email").value("teacher@example.test"))
                .andExpect(jsonPath("$.data.phone").value("13800000011"));

        Map<String, Object> profileBeforeForbiddenPatches = db.queryForMap(
                "SELECT real_name,email,phone,role,password_hash,auth_version,status,must_change_password FROM iam_account WHERE id=?", teacherId);
        int identifiersBeforeForbiddenPatches = db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier WHERE account_id=?", Integer.class, teacherId);
        int profileAuditsBeforeForbiddenPatches = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE'", Integer.class, adminId);
        List<String> forbiddenFields = List.of(
                "{\"role\":\"ADMIN\"}",
                "{\"password\":\"Replacement!234\"}",
                "{\"authVersion\":99}");
        for (String forbiddenField : forbiddenFields) {
            mvc.perform(patch("/api/v1/admin/accounts/{id}", teacherId)
                            .header("Authorization", bearer(adminId))
                            .contentType("application/json")
                            .content(forbiddenField))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ACCOUNT_FIELD"));
        }
        assertEquals(profileBeforeForbiddenPatches, db.queryForMap(
                "SELECT real_name,email,phone,role,password_hash,auth_version,status,must_change_password FROM iam_account WHERE id=?", teacherId));
        assertEquals(identifiersBeforeForbiddenPatches,
                db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier WHERE account_id=?", Integer.class, teacherId));
        assertEquals(profileAuditsBeforeForbiddenPatches + forbiddenFields.size(), db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE'", Integer.class, adminId));
        assertEquals(forbiddenFields.size(), db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE' AND outcome='FAILURE' AND error_code='INVALID_ACCOUNT_FIELD'",
                Integer.class, adminId));
    }

    @Test
    void adminAccountProfilePatchRejectsMalformedEmailAndPhoneWithoutMutation() throws Exception {
        Map<String, Object> accountBefore = db.queryForMap(
                "SELECT real_name,email,phone,role,password_hash,auth_version,status,must_change_password FROM iam_account WHERE id=?", teacherId);
        int identifiersBefore = db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier WHERE account_id=?", Integer.class, teacherId);
        int profileAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE'", Integer.class, adminId);

        mvc.perform(patch("/api/v1/admin/accounts/{id}", teacherId).header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_EMAIL"));
        mvc.perform(patch("/api/v1/admin/accounts/{id}", teacherId).header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"phone\":\"12345\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PHONE"));

        assertEquals(accountBefore, db.queryForMap(
                "SELECT real_name,email,phone,role,password_hash,auth_version,status,must_change_password FROM iam_account WHERE id=?", teacherId));
        assertEquals(identifiersBefore, db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier WHERE account_id=?", Integer.class, teacherId));
        assertEquals(profileAuditsBefore + 2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE' AND outcome='FAILURE' AND error_code='INVALID_EMAIL'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE' AND outcome='FAILURE' AND error_code='INVALID_PHONE'", Integer.class, adminId));
    }

    @Test
    void adminAccountProfilePatchRejectsEmptyBodyAndBlankNameWithoutMutation() throws Exception {
        Map<String, Object> accountBefore = db.queryForMap(
                "SELECT real_name,email,phone,role,password_hash,auth_version,status,must_change_password FROM iam_account WHERE id=?", teacherId);
        int identifiersBefore = db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier WHERE account_id=?", Integer.class, teacherId);
        int auditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE'", Integer.class, adminId);

        mvc.perform(patch("/api/v1/admin/accounts/{id}", teacherId).header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(patch("/api/v1/admin/accounts/{id}", teacherId).header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"realName\":\"   \"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REAL_NAME"));

        assertEquals(accountBefore, db.queryForMap(
                "SELECT real_name,email,phone,role,password_hash,auth_version,status,must_change_password FROM iam_account WHERE id=?", teacherId));
        assertEquals(identifiersBefore, db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier WHERE account_id=?", Integer.class, teacherId));
        assertEquals(auditsBefore + 2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE' AND outcome='FAILURE' AND error_code='VALIDATION_ERROR'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE' AND outcome='FAILURE' AND error_code='INVALID_REAL_NAME'", Integer.class, adminId));
    }

    @Test
    void adminAccountProfilePatchClearsExplicitNullContactsAndPreservesOmittedFields() throws Exception {
        db.update("UPDATE iam_account SET email='lifecycle.teacher@example.test', phone='13800000123' WHERE id=?", teacherId);
        Map<String, Object> before = db.queryForMap(
                "SELECT real_name,email,phone,role,password_hash,auth_version,status,must_change_password FROM iam_account WHERE id=?", teacherId);
        List<Map<String, Object>> identifiersBefore = db.queryForList(
                "SELECT identifier,account_id FROM iam_login_identifier WHERE account_id=? ORDER BY identifier", teacherId);
        int auditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE'", Integer.class, adminId);

        mvc.perform(patch("/api/v1/admin/accounts/{id}", teacherId).header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"email\":null,\"phone\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.updated").value(true));

        Map<String, Object> after = db.queryForMap(
                "SELECT real_name,email,phone,role,password_hash,auth_version,status,must_change_password FROM iam_account WHERE id=?", teacherId);
        assertEquals(before.get("real_name"), after.get("real_name"));
        assertNull(after.get("email"));
        assertNull(after.get("phone"));
        for (String immutableField : List.of("role", "password_hash", "auth_version", "status", "must_change_password")) {
            assertEquals(before.get(immutableField), after.get(immutableField), immutableField);
        }
        assertEquals(identifiersBefore, db.queryForList(
                "SELECT identifier,account_id FROM iam_login_identifier WHERE account_id=? ORDER BY identifier", teacherId));
        assertEquals(auditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE'", Integer.class, adminId));
        assertEquals("SUCCESS", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE' AND target_id=? ORDER BY id DESC LIMIT 1",
                String.class, adminId, Long.toString(teacherId)));
    }

    @Test
    void adminAccountProfilePatchEnforcesRealNameLengthBoundary() throws Exception {
        int auditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE'", Integer.class, adminId);
        String maxLengthName = "N".repeat(80);

        mvc.perform(patch("/api/v1/admin/accounts/{id}", teacherId).header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"realName\":\"" + maxLengthName + "\"}"))
                .andExpect(status().isOk());
        assertEquals(maxLengthName, db.queryForObject("SELECT real_name FROM iam_account WHERE id=?", String.class, teacherId));
        assertEquals("SUCCESS", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE' AND target_id=? ORDER BY id DESC LIMIT 1",
                String.class, adminId, Long.toString(teacherId)));

        mvc.perform(patch("/api/v1/admin/accounts/{id}", teacherId).header("Authorization", bearer(adminId))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"realName\":\"" + "X".repeat(81) + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REAL_NAME"));
        assertEquals(maxLengthName, db.queryForObject("SELECT real_name FROM iam_account WHERE id=?", String.class, teacherId));
        assertEquals(auditsBefore + 2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE' AND outcome='SUCCESS'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_PROFILE_UPDATE' AND outcome='FAILURE' AND error_code='INVALID_REAL_NAME'", Integer.class, adminId));
    }

    @Test
    void deleteAccountSoftDeletesDisablesAndInvalidatesWhileRetainingIdentifiers() throws Exception {
        String oldBearer = bearer(teacherId);
        Long oldVersion = db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, teacherId);
        Integer identifierCount = db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier WHERE account_id=?", Integer.class, teacherId);

        mvc.perform(delete("/api/v1/admin/accounts/{id}", teacherId)
                        .header("Authorization", bearer(adminId)))
                .andExpect(status().isOk());

        Map<String, Object> deleted = db.queryForMap(
                "SELECT deleted_at,status,auth_version FROM iam_account WHERE id=?", teacherId);
        assertNotNull(deleted.get("deleted_at"));
        assertEquals("DISABLED", deleted.get("status"));
        assertEquals(oldVersion + 1, ((Number) deleted.get("auth_version")).longValue());
        assertEquals(identifierCount,
                db.queryForObject("SELECT COUNT(*) FROM iam_login_identifier WHERE account_id=?", Integer.class, teacherId));

        mvc.perform(get("/api/v1/me").header("Authorization", oldBearer))
                .andExpect(status().isUnauthorized());
        String accounts = mvc.perform(get("/api/v1/admin/accounts").header("Authorization", bearer(adminId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(accounts.contains("lifecycle-teacher"));

        byte[] export = mvc.perform(get("/api/v1/admin/accounts/export")
                        .header("Authorization", bearer(adminId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(export))) {
            var sheet = workbook.getSheetAt(0);
            for (int row = 1; row <= sheet.getLastRowNum(); row++) {
                assertFalse("lifecycle-teacher".equals(sheet.getRow(row).getCell(0).getStringCellValue()));
            }
        }
        assertEquals("SUCCESS", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='ACCOUNT_DELETE' AND target_id=? ORDER BY id DESC LIMIT 1",
                String.class, adminId, Long.toString(teacherId)));
    }

    @Test
    void deletingLastActiveAdministratorIsRejected() throws Exception {
        db.update("UPDATE iam_account SET status='DISABLED' WHERE id=?", secondAdminId);
        int successfulDeletesBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_DELETE' AND outcome='SUCCESS'", Integer.class, adminId);

        mvc.perform(delete("/api/v1/admin/accounts/{id}", adminId)
                        .header("Authorization", bearer(adminId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ACTIVE_ADMIN"));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM iam_account WHERE id=? AND status='ACTIVE' AND deleted_at IS NULL",
                Integer.class, adminId));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_DELETE' AND target_id=? AND outcome='FAILURE' AND error_code='LAST_ACTIVE_ADMIN'",
                Integer.class, adminId, Long.toString(adminId)));
        assertEquals(successfulDeletesBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_DELETE' AND outcome='SUCCESS'", Integer.class, adminId));
    }

    @Test
    void concurrentDeletionOfTheLastTwoActiveAdministratorsKeepsOneActive() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> deleteAccountAfterBarrier(adminId, ready, start));
            var second = pool.submit(() -> deleteAccountAfterBarrier(secondAdminId, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var firstResponse = first.get(20, TimeUnit.SECONDS).getResponse();
            var secondResponse = second.get(20, TimeUnit.SECONDS).getResponse();
            List<Integer> statuses = List.of(firstResponse.getStatus(), secondResponse.getStatus());
            String bodies = firstResponse.getContentAsString() + secondResponse.getContentAsString();
            assertEquals(1, statuses.stream().filter(status -> status == 200).count(), "unexpected responses: " + statuses + " " + bodies);
            assertEquals(1, statuses.stream().filter(status -> status == 409).count(), "unexpected responses: " + statuses + " " + bodies);
            assertTrue(bodies.contains("LAST_ACTIVE_ADMIN"));
        }

        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM iam_account WHERE role='ADMIN' AND status='ACTIVE' AND deleted_at IS NULL", Integer.class));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM iam_account WHERE id IN (?,?) AND deleted_at IS NOT NULL", Integer.class, adminId, secondAdminId));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_DELETE' AND outcome='SUCCESS'", Integer.class));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_DELETE' AND outcome='FAILURE' AND error_code='LAST_ACTIVE_ADMIN'", Integer.class));
    }

    @Test
    void concurrentAdministratorDisableHttpRoutesKeepOneActiveAdministrator() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> disableAccountAfterBarrier(adminId, ready, start));
            var second = pool.submit(() -> disableAccountAfterBarrier(secondAdminId, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var firstResponse = first.get(20, TimeUnit.SECONDS).getResponse();
            var secondResponse = second.get(20, TimeUnit.SECONDS).getResponse();
            List<Integer> statuses = List.of(firstResponse.getStatus(), secondResponse.getStatus());
            String bodies = firstResponse.getContentAsString() + secondResponse.getContentAsString();
            assertEquals(1, statuses.stream().filter(status -> status == 200).count(), "unexpected responses: " + statuses + " " + bodies);
            assertEquals(1, statuses.stream().filter(status -> status == 409).count(), "unexpected responses: " + statuses + " " + bodies);
            assertTrue(bodies.contains("LAST_ACTIVE_ADMIN"));
        }

        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM iam_account WHERE role='ADMIN' AND status='ACTIVE' AND deleted_at IS NULL", Integer.class));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM iam_account WHERE id IN (?,?) AND status='DISABLED'", Integer.class, adminId, secondAdminId));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_STATUS_CHANGE' AND outcome='SUCCESS'", Integer.class));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_STATUS_CHANGE' AND outcome='FAILURE' AND error_code='LAST_ACTIVE_ADMIN'", Integer.class));
    }

    @Test
    void concurrentDeleteAndDisableAcrossAdministratorsKeepsOneActive() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var deleteSecond = pool.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("cross-operation start barrier timed out");
                return mvc.perform(delete("/api/v1/admin/accounts/{id}", secondAdminId)
                                .header("Authorization", bearer(adminId)))
                        .andReturn();
            });
            var disableFirst = pool.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("cross-operation start barrier timed out");
                return mvc.perform(put("/api/v1/admin/accounts/{id}/status", adminId)
                                .header("Authorization", bearer(secondAdminId)).contentType("application/json")
                                .content("{\"status\":\"DISABLED\"}"))
                        .andReturn();
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var deleteResponse = deleteSecond.get(20, TimeUnit.SECONDS).getResponse();
            var disableResponse = disableFirst.get(20, TimeUnit.SECONDS).getResponse();
            List<Integer> statuses = List.of(deleteResponse.getStatus(), disableResponse.getStatus());
            String bodies = deleteResponse.getContentAsString() + disableResponse.getContentAsString();
            assertEquals(1, statuses.stream().filter(status -> status == 200).count(), "unexpected responses: " + statuses + " " + bodies);
            assertEquals(1, statuses.stream().filter(status -> status == 409).count(), "unexpected responses: " + statuses + " " + bodies);
            assertTrue(bodies.contains("LAST_ACTIVE_ADMIN"));
        }
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM iam_account WHERE role='ADMIN' AND status='ACTIVE' AND deleted_at IS NULL", Integer.class));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM iam_account WHERE id IN (?,?) AND (status='DISABLED' OR deleted_at IS NOT NULL)",
                Integer.class, adminId, secondAdminId));
        assertEquals(1, db.queryForObject(
                "SELECT (SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_DELETE' AND outcome='SUCCESS') + "
                        + "(SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_STATUS_CHANGE' AND outcome='SUCCESS')",
                Integer.class));
        assertEquals(1, db.queryForObject(
                "SELECT (SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_DELETE' AND outcome='FAILURE' AND error_code='LAST_ACTIVE_ADMIN') + "
                        + "(SELECT COUNT(*) FROM audit_event WHERE action='ACCOUNT_STATUS_CHANGE' AND outcome='FAILURE' AND error_code='LAST_ACTIVE_ADMIN')",
                Integer.class));
    }

    private org.springframework.test.web.servlet.MvcResult deleteAccountAfterBarrier(long targetId,
            CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("concurrent delete start barrier timed out");
        return mvc.perform(delete("/api/v1/admin/accounts/{id}", targetId)
                        .header("Authorization", bearer(targetId)))
                .andReturn();
    }

    private org.springframework.test.web.servlet.MvcResult disableAccountAfterBarrier(long targetId,
            CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("concurrent status start barrier timed out");
        return mvc.perform(put("/api/v1/admin/accounts/{id}/status", targetId)
                        .header("Authorization", bearer(adminId)).contentType("application/json")
                        .content("{\"status\":\"DISABLED\"}"))
                .andReturn();
    }

    @Test
    void deletingAccountBoundToStudentProfileRequiresExplicitUnbind() throws Exception {
        int successfulDeletesBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_DELETE' AND outcome='SUCCESS'", Integer.class, adminId);
        String boundBearer = bearer(studentAccountId);
        long versionBeforeUnbind = db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, studentAccountId);
        mvc.perform(delete("/api/v1/admin/accounts/{id}", studentAccountId)
                        .header("Authorization", bearer(adminId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDENT_ACCOUNT_BOUND"));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM iam_account WHERE id=? AND deleted_at IS NULL",
                Integer.class, studentAccountId));
        assertEquals(studentAccountId, db.queryForObject(
                "SELECT account_id FROM student_profile WHERE id=?", Long.class, studentProfileId));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_DELETE' AND target_id=? AND outcome='FAILURE' AND error_code='STUDENT_ACCOUNT_BOUND'",
                Integer.class, adminId, Long.toString(studentAccountId)));
        assertEquals(successfulDeletesBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_DELETE' AND outcome='SUCCESS'", Integer.class, adminId));

        mvc.perform(put("/api/v1/admin/students/{id}/account", studentProfileId)
                        .header("Authorization", bearer(adminId)).contentType("application/json")
                        .content("{\"accountId\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.changed").value(true));
        assertNull(db.queryForObject("SELECT account_id FROM student_profile WHERE id=?", Long.class, studentProfileId));
        assertNull(db.queryForObject("SELECT student_id FROM iam_account WHERE id=?", Long.class, studentAccountId));
        assertEquals(versionBeforeUnbind + 1,
                db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, studentAccountId));
        mvc.perform(get("/api/v1/me/profile").header("Authorization", boundBearer))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mvc.perform(delete("/api/v1/admin/accounts/{id}", studentAccountId)
                        .header("Authorization", bearer(adminId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.deleted").value(true));
        Map<String, Object> deleted = db.queryForMap("SELECT deleted_at,status,auth_version FROM iam_account WHERE id=?", studentAccountId);
        assertNotNull(deleted.get("deleted_at"));
        assertEquals("DISABLED", deleted.get("status"));
        assertEquals(versionBeforeUnbind + 2, ((Number) deleted.get("auth_version")).longValue());
        assertEquals(successfulDeletesBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='ACCOUNT_DELETE' AND outcome='SUCCESS'", Integer.class, adminId));
    }

    private long insertAccount(String businessNo, String username, String role, String rawPassword, Long studentId) {
        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role,student_id) VALUES(?,?,?,?,?,?)",
                businessNo, username, passwords.encode(rawPassword), username, role, studentId);
        long id = db.queryForObject("SELECT id FROM iam_account WHERE business_no=?", Long.class, businessNo);
        return id;
    }

    private long insertUnboundStudent(String studentNo, String fullName) {
        db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES(?,?,?,?,?)",
                studentNo, fullName, departmentId, classId, "Batch Testing");
        return db.queryForObject("SELECT id FROM student_profile WHERE student_no=?", Long.class, studentNo);
    }

    private String bearer(long accountId) {
        Map<String, Object> account = db.queryForMap(
                "SELECT username,real_name,role,auth_version,student_id FROM iam_account WHERE id=?", accountId);
        Number studentId = (Number) account.get("student_id");
        return "Bearer " + jwt.issue(new CurrentUser(accountId, (String) account.get("username"),
                (String) account.get("real_name"), (String) account.get("role"),
                ((Number) account.get("auth_version")).longValue(), studentId == null ? null : studentId.longValue()));
    }
}
