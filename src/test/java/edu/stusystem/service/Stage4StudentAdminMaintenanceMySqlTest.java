package edu.stusystem.service;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
import edu.stusystem.service.teacher.GradeService;
import org.junit.jupiter.api.BeforeEach;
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

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Isolated Stage 4 HTTP contract for the ADMIN student-profile maintenance UI routes.
 * Run only against a disposable stu_stage4_test schema and a dedicated Redis port.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".*stu_stage4_test.*")
class Stage4StudentAdminMaintenanceMySqlTest {
    private static final String URL = System.getenv("MYSQL_TEST_URL");
    private static final String REDIS_HOST = System.getenv().getOrDefault("REDIS_TEST_HOST", "127.0.0.1");
    private static final String REDIS_PORT = System.getenv("REDIS_TEST_PORT");

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        if (URL == null || !URL.matches("jdbc:mysql://[^/]+/stu_stage4_test(?:_[A-Za-z0-9]+)*(?:\\?.*)?")) {
            throw new IllegalStateException("MYSQL_TEST_URL must target a dedicated stu_stage4_test database");
        }
        if (REDIS_PORT == null || !REDIS_PORT.matches("[0-9]{1,5}") || Integer.parseInt(REDIS_PORT) == 6379) {
            throw new IllegalStateException("REDIS_TEST_PORT must target disposable Redis, never shared port 6379");
        }
        registry.add("spring.datasource.url", () -> URL);
        registry.add("spring.datasource.username", () -> System.getenv("MYSQL_TEST_USERNAME"));
        registry.add("spring.datasource.password", () -> System.getenv("MYSQL_TEST_PASSWORD"));
        registry.add("security.jwt.secret", () -> "stage-4-student-maintenance-test-secret-32-bytes");
        registry.add("spring.data.redis.host", () -> REDIS_HOST);
        registry.add("spring.data.redis.port", () -> REDIS_PORT);
    }

    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired GradeService grades;

    private long adminId;
    private long teacherId;
    private long counselorId;
    private long studentActorId;
    private long departmentId;
    private long classAId;
    private long classBId;
    private long transferStudentId;
    private long transferAccountId;
    private long peerStudentId;
    private long bindingStudentId;
    private long boundStudentId;
    private long freeStudentId;
    private long gradeStudentId;
    private long boundAccountId;
    private long firstBindableAccountId;
    private long secondBindableAccountId;
    private long courseId;
    private long termId;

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

        adminId = insertAccount("maint-admin", "ADMIN", null);
        teacherId = insertAccount("maint-teacher", "TEACHER", null);
        counselorId = insertAccount("maint-counselor", "COUNSELOR", null);
        studentActorId = insertAccount("maint-student-actor", "STUDENT", null);

        db.update("INSERT INTO academic_department(name) VALUES('Maintenance Department')");
        departmentId = db.queryForObject("SELECT id FROM academic_department WHERE name='Maintenance Department'", Long.class);
        db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES('Maintenance Class A',2099,?),('Maintenance Class B',2099,?)",
                departmentId, departmentId);
        classAId = db.queryForObject("SELECT id FROM academic_class WHERE name='Maintenance Class A'", Long.class);
        classBId = db.queryForObject("SELECT id FROM academic_class WHERE name='Maintenance Class B'", Long.class);

        transferStudentId = insertStudent("maint-transfer", "Transfer Student", classAId);
        peerStudentId = insertStudent("maint-peer", "Class A Peer", classAId);
        bindingStudentId = insertStudent("maint-binding", "Binding Student", classAId);
        boundStudentId = insertStudent("maint-bound", "Bound Student", classBId);
        freeStudentId = insertStudent("maint-free", "Free Student", classBId);
        gradeStudentId = insertStudent("maint-grade-ref", "Student With Grade", classBId);
        long studentActorProfile = insertStudent("maint-student-actor-profile", "Actor Student", classBId);

        transferAccountId = insertAccount("maint-transfer-account", "STUDENT", transferStudentId);
        link(transferAccountId, transferStudentId);
        boundAccountId = insertAccount("maint-bound-account", "STUDENT", boundStudentId);
        link(boundAccountId, boundStudentId);
        db.update("UPDATE iam_account SET student_id=? WHERE id=?", studentActorProfile, studentActorId);
        link(studentActorId, studentActorProfile);
        firstBindableAccountId = insertAccount("maint-bind-target-1", "STUDENT", null);
        secondBindableAccountId = insertAccount("maint-bind-target-2", "STUDENT", null);

        db.update("INSERT INTO course_catalog(name,default_credits,department_id) VALUES('Maintenance Course',3,?)", departmentId);
        courseId = db.queryForObject("SELECT id FROM course_catalog WHERE name='Maintenance Course'", Long.class);
        db.update("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES('MAINT-TERM','Maintenance Term','2099-2100',1)");
        termId = db.queryForObject("SELECT id FROM academic_term WHERE code='MAINT-TERM'", Long.class);
        db.update("UPDATE academic_class SET student_count=(SELECT COUNT(*) FROM student_profile WHERE class_id=?) WHERE id=?", classAId, classAId);
        db.update("UPDATE academic_class SET student_count=(SELECT COUNT(*) FROM student_profile WHERE class_id=?) WHERE id=?", classBId, classBId);
    }

    @Test
    void patchProfileTransfersClassAndMovesRankingWhileUpdatingBoundAccountIdentity() throws Exception {
        grades.addGrade(admin(), grade(transferStudentId, "85"));
        grades.addGrade(admin(), grade(peerStudentId, "80"));
        String oldBearer = bearer(transferAccountId);

        mvc.perform(patch("/api/v1/admin/students/{id}", transferStudentId)
                        .header("Authorization", bearer(adminId))
                        .contentType("application/json")
                        .content("{\"studentNo\":\"maint-transfer-new\",\"fullName\":\"Transfer Updated\","
                                + "\"gender\":\"OTHER\",\"major\":\"Updated Major\",\"departmentId\":\"" + departmentId
                                + "\",\"classId\":\"" + classBId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.classChanged").value(true));

        Map<String, Object> profile = db.queryForMap("SELECT student_no,full_name,gender,major,class_id,account_id FROM student_profile WHERE id=?", transferStudentId);
        assertEquals("maint-transfer-new", profile.get("student_no"));
        assertEquals("Transfer Updated", profile.get("full_name"));
        assertEquals("OTHER", profile.get("gender"));
        assertEquals("Updated Major", profile.get("major"));
        assertEquals(classBId, ((Number) profile.get("class_id")).longValue());
        assertEquals(2, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classAId));
        assertEquals(5, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classBId));
        assertEquals("maint-transfer-new", db.queryForObject("SELECT business_no FROM iam_account WHERE id=?", String.class, transferAccountId));
        assertEquals("Transfer Updated", db.queryForObject("SELECT real_name FROM iam_account WHERE id=?", String.class, transferAccountId));
        assertEquals(1L, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, transferAccountId));
        assertEquals(classBId, db.queryForObject("SELECT class_id FROM class_term_ranking WHERE student_id=? AND term_id=?", Long.class, transferStudentId, termId));
        assertEquals(classAId, db.queryForObject("SELECT class_id FROM class_term_ranking WHERE student_id=? AND term_id=?", Long.class, peerStudentId, termId));
        assertEquals(1, db.queryForObject("SELECT record_count FROM student_term_summary WHERE student_id=? AND term_id=?", Integer.class, transferStudentId, termId));
        assertEquals("SUCCESS", db.queryForObject("SELECT outcome FROM audit_event WHERE action='STUDENT_UPDATE' AND actor_id=? AND target_id=? ORDER BY id DESC LIMIT 1", String.class, adminId, Long.toString(transferStudentId)));
        mvc.perform(get("/api/v1/me/profile").header("Authorization", oldBearer)).andExpect(status().isUnauthorized());
    }

    @Test
    void censusFailureRollsBackAdminStudentTransferOverHttp() throws Exception {
        Map<String, Object> profileBefore = db.queryForMap(
                "SELECT student_no,full_name,department_id,class_id,major,account_id FROM student_profile WHERE id=?", freeStudentId);
        int classACountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classAId);
        int classBCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classBId);
        int successBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_UPDATE' AND outcome='SUCCESS'", Integer.class, adminId);
        int failureBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_UPDATE' AND outcome='FAILURE'", Integer.class, adminId);
        db.execute("CREATE TRIGGER stage4_fail_student_transfer_census BEFORE UPDATE ON academic_class FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected transfer census failure'");
        try {
            mvc.perform(patch("/api/v1/admin/students/{id}", freeStudentId)
                            .header("Authorization", bearer(adminId)).contentType("application/json")
                            .content("{\"classId\":\"" + classAId + "\"}"))
                    .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage4_fail_student_transfer_census");
        }
        assertEquals(profileBefore, db.queryForMap(
                "SELECT student_no,full_name,department_id,class_id,major,account_id FROM student_profile WHERE id=?", freeStudentId));
        assertEquals(classACountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classAId));
        assertEquals(classBCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classBId));
        assertEquals(successBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_UPDATE' AND outcome='SUCCESS'", Integer.class, adminId));
        assertEquals(failureBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_UPDATE' AND outcome='FAILURE'", Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='STUDENT_UPDATE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));

        Map<String, Object> deleteProfileBefore = db.queryForMap(
                "SELECT student_no,full_name,department_id,class_id,major,account_id FROM student_profile WHERE id=?", freeStudentId);
        int deleteClassBCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classBId);
        int studentDeleteSuccessBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_DELETE' AND outcome='SUCCESS'",
                Integer.class, adminId);
        int studentDeleteFailureBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_DELETE' AND outcome='FAILURE'",
                Integer.class, adminId);
        db.execute("CREATE TRIGGER stage4_fail_student_delete_census BEFORE UPDATE ON academic_class FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected delete census failure'");
        try {
            mvc.perform(delete("/api/v1/admin/students/{id}", freeStudentId)
                            .header("Authorization", bearer(adminId)))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage4_fail_student_delete_census");
        }
        assertEquals(deleteProfileBefore, db.queryForMap(
                "SELECT student_no,full_name,department_id,class_id,major,account_id FROM student_profile WHERE id=?", freeStudentId));
        assertEquals(deleteClassBCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classBId));
        assertEquals(studentDeleteSuccessBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_DELETE' AND outcome='SUCCESS'",
                Integer.class, adminId));
        assertEquals(studentDeleteFailureBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_DELETE' AND outcome='FAILURE'",
                Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='STUDENT_DELETE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void accountBindingReplacementAndUnlinkUpdateBothSidesAndInvalidateEachOldToken() throws Exception {
        String firstOldToken = bearer(firstBindableAccountId);
        String secondOldToken = bearer(secondBindableAccountId);
        mvc.perform(put("/api/v1/admin/students/{id}/account", bindingStudentId)
                        .header("Authorization", bearer(adminId)).contentType("application/json")
                        .content("{\"accountId\":\"" + firstBindableAccountId + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.changed").value(true));
        assertEquals(firstBindableAccountId, db.queryForObject("SELECT account_id FROM student_profile WHERE id=?", Long.class, bindingStudentId));
        assertEquals(bindingStudentId, db.queryForObject("SELECT student_id FROM iam_account WHERE id=?", Long.class, firstBindableAccountId));
        assertEquals(1L, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, firstBindableAccountId));
        mvc.perform(get("/api/v1/me/profile").header("Authorization", firstOldToken)).andExpect(status().isUnauthorized());

        mvc.perform(put("/api/v1/admin/students/{id}/account", bindingStudentId)
                        .header("Authorization", bearer(adminId)).contentType("application/json")
                        .content("{\"accountId\":\"" + secondBindableAccountId + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.changed").value(true));
        assertNull(db.queryForObject("SELECT student_id FROM iam_account WHERE id=?", Long.class, firstBindableAccountId));
        assertEquals(bindingStudentId, db.queryForObject("SELECT student_id FROM iam_account WHERE id=?", Long.class, secondBindableAccountId));
        assertEquals(2L, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, firstBindableAccountId));
        assertEquals(1L, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, secondBindableAccountId));
        mvc.perform(get("/api/v1/me/profile").header("Authorization", secondOldToken)).andExpect(status().isUnauthorized());

        mvc.perform(put("/api/v1/admin/students/{id}/account", bindingStudentId)
                        .header("Authorization", bearer(adminId)).contentType("application/json")
                        .content("{\"accountId\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.changed").value(true));
        assertNull(db.queryForObject("SELECT account_id FROM student_profile WHERE id=?", Long.class, bindingStudentId));
        assertNull(db.queryForObject("SELECT student_id FROM iam_account WHERE id=?", Long.class, secondBindableAccountId));
        assertEquals(2L, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, secondBindableAccountId));
        assertEquals(3, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_BINDING' AND actor_id=? AND outcome='SUCCESS'", Integer.class, adminId));
    }

    @Test
    void bindingMissingAccountReturnsStableNotFoundWithoutChangingEitherSide() throws Exception {
        Map<String, Object> profileBefore = db.queryForMap(
                "SELECT student_no,full_name,department_id,class_id,account_id FROM student_profile WHERE id=?", bindingStudentId);
        int accountRowsBefore = db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class);
        int bindingAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_BINDING'", Integer.class);

        mvc.perform(put("/api/v1/admin/students/{id}/account", bindingStudentId)
                        .header("Authorization", bearer(adminId)).contentType("application/json")
                        .content("{\"accountId\":\"9223372036854775807\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        assertEquals(profileBefore, db.queryForMap(
                "SELECT student_no,full_name,department_id,class_id,account_id FROM student_profile WHERE id=?", bindingStudentId));
        assertEquals(accountRowsBefore, db.queryForObject("SELECT COUNT(*) FROM iam_account", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM iam_account WHERE id=9223372036854775807 OR student_id=?", Integer.class, bindingStudentId));
        assertEquals(bindingAuditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_ACCOUNT_BINDING'", Integer.class));
        assertEquals("FAILURE", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_BINDING' AND target_id=? ORDER BY id DESC LIMIT 1",
                String.class, adminId, Long.toString(bindingStudentId)));
        assertEquals("ACCOUNT_NOT_FOUND", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_BINDING' AND target_id=? ORDER BY id DESC LIMIT 1",
                String.class, adminId, Long.toString(bindingStudentId)));
    }

    @Test
    void bindingRejectsNonStudentAndAlreadyBoundAccountsWithoutChangingEitherSide() throws Exception {
        Map<String, Object> profileBefore = db.queryForMap(
                "SELECT student_no,full_name,department_id,class_id,account_id FROM student_profile WHERE id=?", bindingStudentId);
        Map<Long, Map<String, Object>> accountsBefore = new java.util.LinkedHashMap<>();
        for (long accountId : new long[]{teacherId, boundAccountId}) {
            accountsBefore.put(accountId, db.queryForMap(
                    "SELECT role,student_id,auth_version,status FROM iam_account WHERE id=?", accountId));
        }
        int auditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_BINDING'", Integer.class, adminId);

        mvc.perform(put("/api/v1/admin/students/{id}/account", bindingStudentId)
                        .header("Authorization", bearer(adminId)).contentType("application/json")
                        .content("{\"accountId\":\"" + teacherId + "\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_ROLE_MISMATCH"));
        mvc.perform(put("/api/v1/admin/students/{id}/account", bindingStudentId)
                        .header("Authorization", bearer(adminId)).contentType("application/json")
                        .content("{\"accountId\":\"" + boundAccountId + "\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_ALREADY_BOUND"));

        assertEquals(profileBefore, db.queryForMap(
                "SELECT student_no,full_name,department_id,class_id,account_id FROM student_profile WHERE id=?", bindingStudentId));
        for (Map.Entry<Long, Map<String, Object>> account : accountsBefore.entrySet()) {
            assertEquals(account.getValue(), db.queryForMap(
                    "SELECT role,student_id,auth_version,status FROM iam_account WHERE id=?", account.getKey()));
        }
        assertEquals(auditsBefore + 2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_BINDING'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_BINDING' AND outcome='FAILURE' AND error_code='ACCOUNT_ROLE_MISMATCH'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_BINDING' AND outcome='FAILURE' AND error_code='ACCOUNT_ALREADY_BOUND'", Integer.class, adminId));
    }

    @Test
    void concurrentBindingOfOneStudentAccountToTwoProfilesHasOneWinner() throws Exception {
        long accountVersionBefore = db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, firstBindableAccountId);
        int bindingAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_BINDING'", Integer.class, adminId);
        var ready = new java.util.concurrent.CountDownLatch(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        org.springframework.test.web.servlet.MvcResult firstResult;
        org.springframework.test.web.servlet.MvcResult secondResult;
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> {
                ready.countDown();
                if (!start.await(5, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("first binding did not start");
                return mvc.perform(put("/api/v1/admin/students/{id}/account", bindingStudentId)
                                .header("Authorization", bearer(adminId)).contentType("application/json")
                                .content("{\"accountId\":\"" + firstBindableAccountId + "\"}"))
                        .andReturn();
            });
            var second = pool.submit(() -> {
                ready.countDown();
                if (!start.await(5, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("second binding did not start");
                return mvc.perform(put("/api/v1/admin/students/{id}/account", freeStudentId)
                                .header("Authorization", bearer(adminId)).contentType("application/json")
                                .content("{\"accountId\":\"" + firstBindableAccountId + "\"}"))
                        .andReturn();
            });
            assertEquals(true, ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            firstResult = first.get(12, java.util.concurrent.TimeUnit.SECONDS);
            secondResult = second.get(12, java.util.concurrent.TimeUnit.SECONDS);
        }

        java.util.List<Integer> statuses = java.util.List.of(firstResult.getResponse().getStatus(), secondResult.getResponse().getStatus()).stream().sorted().toList();
        assertEquals(java.util.List.of(200, 409), statuses);
        org.springframework.test.web.servlet.MvcResult loser = firstResult.getResponse().getStatus() == 409 ? firstResult : secondResult;
        assertEquals("ACCOUNT_ALREADY_BOUND",
                com.jayway.jsonpath.JsonPath.parse(loser.getResponse().getContentAsString()).read("$.code", String.class));
        Long linkedProfile = db.queryForObject("SELECT student_id FROM iam_account WHERE id=?", Long.class, firstBindableAccountId);
        assertEquals(firstBindableAccountId, db.queryForObject("SELECT account_id FROM student_profile WHERE id=?", Long.class, linkedProfile));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE account_id=?", Integer.class, firstBindableAccountId));
        assertEquals(accountVersionBefore + 1, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, firstBindableAccountId));
        assertEquals(bindingAuditsBefore + 2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_BINDING'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_BINDING' AND outcome='SUCCESS'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_BINDING' AND outcome='FAILURE' AND error_code='ACCOUNT_ALREADY_BOUND'", Integer.class, adminId));
    }

    @Test
    void nonAdminsCannotUseAnyProfileMaintenanceRouteAndDeletesKeepReferenceGuards() throws Exception {
        String adminToken = bearer(adminId);
        for (String token : new String[]{bearer(teacherId), bearer(counselorId), bearer(studentActorId)}) {
            mvc.perform(patch("/api/v1/admin/students/{id}", freeStudentId).header("Authorization", token)
                            .contentType("application/json").content("{\"major\":\"No Access\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/v1/admin/students/{id}/account", bindingStudentId).header("Authorization", token)
                            .contentType("application/json").content("{\"accountId\":\"" + firstBindableAccountId + "\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(delete("/api/v1/admin/students/{id}", freeStudentId).header("Authorization", token))
                    .andExpect(status().isForbidden());
        }
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=?", Integer.class, freeStudentId));
        assertNull(db.queryForObject("SELECT account_id FROM student_profile WHERE id=?", Long.class, bindingStudentId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id<>? AND action IN ('STUDENT_UPDATE','STUDENT_ACCOUNT_BINDING','STUDENT_DELETE')", Integer.class, adminId));

        mvc.perform(delete("/api/v1/admin/students/{id}", boundStudentId).header("Authorization", adminToken))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STUDENT_ACCOUNT_BOUND"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=?", Integer.class, boundStudentId));

        grades.addGrade(admin(), grade(gradeStudentId, "91"));
        mvc.perform(delete("/api/v1/admin/students/{id}", gradeStudentId).header("Authorization", adminToken))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STUDENT_HAS_GRADES"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=?", Integer.class, gradeStudentId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=?", Integer.class, gradeStudentId));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=?", Integer.class, gradeStudentId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", Integer.class, gradeStudentId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE student_id=?", Integer.class, gradeStudentId));

        mvc.perform(delete("/api/v1/admin/students/{id}", freeStudentId).header("Authorization", adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.deleted").value(true));
        assertEquals(3, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classBId));
    }

    @Test
    void nonAdminsCannotCreateStudentProfilesInBatch() throws Exception {
        String payload = "[{\"studentNo\":\"maint-denied-batch\",\"fullName\":\"Denied Batch Student\","
                + "\"major\":\"Maintenance Major\",\"departmentId\":\"" + departmentId
                + "\",\"classId\":\"" + classAId + "\"}]";
        for (String bearer : new String[]{bearer(teacherId), bearer(counselorId), bearer(studentActorId)}) {
            mvc.perform(post("/api/v1/admin/students/batch").header("Authorization", bearer)
                            .contentType("application/json").content(payload))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no='maint-denied-batch'", Integer.class));
        assertEquals(3, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE class_id=?", Integer.class, classAId));
    }

    @Test
    void nonAdminsCannotCreateStudentProfilesThroughSingleCreateRoute() throws Exception {
        String payload = "{\"studentNo\":\"maint-denied-single\",\"fullName\":\"Denied Single Student\","
                + "\"major\":\"Maintenance Major\",\"departmentId\":\"" + departmentId
                + "\",\"classId\":\"" + classAId + "\"}";
        int profilesBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int classACountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classAId);
        int classBCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classBId);
        int auditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);

        mvc.perform(post("/api/v1/admin/students").contentType("application/json").content(payload))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        for (String token : new String[]{bearer(teacherId), bearer(counselorId), bearer(studentActorId)}) {
            mvc.perform(post("/api/v1/admin/students").header("Authorization", token)
                            .contentType("application/json").content(payload))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        assertEquals(profilesBefore, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no='maint-denied-single'", Integer.class));
        assertEquals(classACountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classAId));
        assertEquals(classBCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classBId));
        assertEquals(auditsBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
    }

    @Test
    void adminProfileUpdateRejectsDepartmentClassMismatchWithoutMutation() throws Exception {
        String adminToken = bearer(adminId);
        Map<String, Object> profileBefore = db.queryForMap(
                "SELECT student_no,full_name,department_id,class_id,major FROM student_profile WHERE id=?", freeStudentId);
        int classACountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classAId);
        int classBCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classBId);
        int updateAuditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_UPDATE'", Integer.class, adminId);

        mvc.perform(patch("/api/v1/admin/students/{id}", freeStudentId)
                        .header("Authorization", adminToken).contentType("application/json")
                        .content("{\"departmentId\":\"" + (departmentId + 99_999) + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CLASS_DEPARTMENT_MISMATCH"));

        assertEquals(profileBefore, db.queryForMap(
                "SELECT student_no,full_name,department_id,class_id,major FROM student_profile WHERE id=?", freeStudentId));
        assertEquals(classACountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classAId));
        assertEquals(classBCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classBId));
        assertEquals(updateAuditsBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_UPDATE'", Integer.class, adminId));
        assertEquals("FAILURE", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='STUDENT_UPDATE' ORDER BY id DESC LIMIT 1", String.class, adminId));
        assertEquals("CLASS_DEPARTMENT_MISMATCH", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='STUDENT_UPDATE' ORDER BY id DESC LIMIT 1", String.class, adminId));
    }

    private long insertAccount(String username, String role, Long studentId) {
        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role,student_id) VALUES(?,?,?,?,?,?)",
                username, username, "unused-test-hash", username, role, studentId);
        return db.queryForObject("SELECT id FROM iam_account WHERE username=?", Long.class, username);
    }

    private long insertStudent(String studentNo, String fullName, long classId) {
        db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES(?,?,?,?,?)",
                studentNo, fullName, departmentId, classId, "Maintenance Major");
        return db.queryForObject("SELECT id FROM student_profile WHERE student_no=?", Long.class, studentNo);
    }

    private void link(long accountId, long studentId) {
        db.update("UPDATE student_profile SET account_id=? WHERE id=?", accountId, studentId);
    }

    private CurrentUser admin() {
        return currentUser(adminId);
    }

    private CurrentUser currentUser(long accountId) {
        Map<String, Object> row = db.queryForMap("SELECT username,real_name,role,auth_version,student_id FROM iam_account WHERE id=?", accountId);
        return new CurrentUser(accountId, (String) row.get("username"), (String) row.get("real_name"),
                (String) row.get("role"), ((Number) row.get("auth_version")).longValue(), (Long) row.get("student_id"));
    }

    private String bearer(long accountId) { return "Bearer " + jwt.issue(currentUser(accountId)); }

    private Map<String, Object> grade(long studentId, String score) {
        return Map.of("studentId", Long.toString(studentId), "courseId", Long.toString(courseId),
                "termId", Long.toString(termId), "credits", "3", "assessmentType", "EXAM", "score", score);
    }
}
