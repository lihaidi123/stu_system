package edu.stusystem.service;

import edu.stusystem.service.common.DomainService;
import edu.stusystem.service.common.grade.GradeGpaCalculator;
import edu.stusystem.service.teacher.GradeService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
import edu.stusystem.service.common.identity.IdentityService;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".*stu_stage3_test.*")
class GradeConsistencyMySqlTest {
    private static final String URL = System.getenv("MYSQL_TEST_URL");
    private static final String REDIS_HOST = System.getenv().getOrDefault("REDIS_TEST_HOST", "127.0.0.1");
    private static final String REDIS_PORT = System.getenv("REDIS_TEST_PORT");

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        if(URL==null||!URL.matches("jdbc:mysql://[^/]+/stu_stage3_test(?:_[A-Za-z0-9]+)?(?:\\?.*)?"))
            throw new IllegalStateException("MYSQL_TEST_URL must target a dedicated stu_stage3_test database");
        if (REDIS_PORT == null || !REDIS_PORT.matches("[0-9]{1,5}")
                || Integer.parseInt(REDIS_PORT) < 1 || Integer.parseInt(REDIS_PORT) > 65535
                || Integer.parseInt(REDIS_PORT) == 6379) {
            throw new IllegalStateException("REDIS_TEST_PORT must target a disposable Redis instance and must not be 6379");
        }
        registry.add("spring.datasource.url",()->URL);
        registry.add("spring.datasource.username",()->System.getenv("MYSQL_TEST_USERNAME"));
        registry.add("spring.datasource.password",()->System.getenv("MYSQL_TEST_PASSWORD"));
        registry.add("security.jwt.secret",()->"stage-3-integration-secret-at-least-32-bytes");
        registry.add("spring.data.redis.host", () -> REDIS_HOST);
        registry.add("spring.data.redis.port", () -> REDIS_PORT);
    }

    @Autowired JdbcTemplate db;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired DomainService domain;
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired IdentityService identity;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired GradeService gradeWrites;

    private long adminId;
    private long departmentId;
    private long classOneId;
    private long classTwoId;
    private long studentOneId;
    private long studentTwoId;
    private long courseOneId;
    private long courseTwoId;
    private long termId;
    private long teacherId;
    private long counselorId;
    private long studentAccountId;

    @BeforeEach
    void seedIsolatedSchema() {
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

        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES('test-admin','test-admin','not-used','Test Admin','ADMIN')");
        adminId=db.queryForObject("SELECT id FROM iam_account WHERE business_no='test-admin'",Long.class);
        teacherId=insertAccount("test-teacher","TEACHER",null);
        counselorId=insertAccount("test-counselor","COUNSELOR",null);
        db.update("INSERT INTO academic_department(name) VALUES('Stage 3 Test Department')");
        departmentId=db.queryForObject("SELECT id FROM academic_department WHERE name='Stage 3 Test Department'",Long.class);
        db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES('Stage 3 Test Class A',2099,?)",departmentId);
        db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES('Stage 3 Test Class B',2099,?)",departmentId);
        classOneId=db.queryForObject("SELECT id FROM academic_class WHERE name='Stage 3 Test Class A'",Long.class);
        classTwoId=db.queryForObject("SELECT id FROM academic_class WHERE name='Stage 3 Test Class B'",Long.class);
        insertStudent("TEST-STUDENT-1","Test Student One",classOneId);
        insertStudent("TEST-STUDENT-2","Test Student Two",classOneId);
        studentOneId=db.queryForObject("SELECT id FROM student_profile WHERE student_no='TEST-STUDENT-1'",Long.class);
        studentTwoId=db.queryForObject("SELECT id FROM student_profile WHERE student_no='TEST-STUDENT-2'",Long.class);
        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role,student_id) VALUES('TEST-STUDENT-1','test-student',?,'Test Student One','STUDENT',?)",passwordEncoder.encode("Stage3Pass!234"),studentOneId);
        studentAccountId=db.queryForObject("SELECT id FROM iam_account WHERE username='test-student'",Long.class);
        db.update("UPDATE student_profile SET account_id=? WHERE id=?",studentAccountId,studentOneId);
        db.update("UPDATE academic_class SET student_count=2 WHERE id=?",classOneId);
        db.update("INSERT INTO course_catalog(name,default_credits,department_id) VALUES('Stage 3 Test Course A',3,?)",departmentId);
        db.update("INSERT INTO course_catalog(name,default_credits,department_id) VALUES('Stage 3 Test Course B',2,?)",departmentId);
        courseOneId=db.queryForObject("SELECT id FROM course_catalog WHERE name='Stage 3 Test Course A'",Long.class);
        courseTwoId=db.queryForObject("SELECT id FROM course_catalog WHERE name='Stage 3 Test Course B'",Long.class);
        db.update("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES('STAGE3-TEST','Stage 3 Test Term','2099-2100',1)");
        termId=db.queryForObject("SELECT id FROM academic_term WHERE code='STAGE3-TEST'",Long.class);
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(?,?),(?,?),(?,?)",teacherId,classOneId,counselorId,classOneId,counselorId,classTwoId);
        db.update("INSERT INTO teacher_course_scope(teacher_account_id,course_id) VALUES(?,?)",teacherId,courseOneId);
    }

    @Test
    void transferMovesHeadcountAndTermRankingAtomically() {
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"90"));

        domain.updateStudent(admin(),studentOneId,Map.of("classId",classTwoId));

        assertEquals(1,db.queryForObject("SELECT student_count FROM academic_class WHERE id=?",Integer.class,classOneId));
        assertEquals(1,db.queryForObject("SELECT student_count FROM academic_class WHERE id=?",Integer.class,classTwoId));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE class_id=? AND term_id=?",Integer.class,classOneId,termId));
        assertEquals(1,db.queryForObject("SELECT competition_rank FROM class_term_ranking WHERE class_id=? AND term_id=? AND student_id=?",Integer.class,classTwoId,termId,studentOneId));
    }

    @Test
    void classStatisticsRejectsMalformedFiltersWithoutMutation() throws Exception {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "90"));
        String adminToken = jwt.issue(admin());
        int gradesBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int censusBefore = db.queryForObject("SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class);
        int auditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);

        mvc.perform(get("/api/v1/admin/classes/statistics").param("departmentId", "not-a-long")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/v1/admin/classes/statistics").param("entryYear", "twenty-ninety-nine")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        assertEquals(gradesBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBefore, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBefore, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(censusBefore, db.queryForObject("SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class));
        assertEquals(auditsBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
    }

    @Test
    void teacherGradeDraftPreviewUsesClassCourseIntersectionAndDoesNotWrite() {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "90"));
        long gradeId = db.queryForObject("SELECT id FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",
                Long.class, studentOneId, courseOneId, termId);
        CurrentUser teacher = new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null);

        var createPreview = gradeWrites.previewAddGrade(teacher, grade(studentTwoId, courseOneId, "80"));
        assertEquals("GRADE_CREATE", createPreview.operation());
        assertEquals("80", createPreview.after().get("score").toString());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",
                Integer.class, studentTwoId, courseOneId, termId));

        var preview = gradeWrites.previewUpdateGrade(teacher, gradeId,
                Map.of("version", "0", "score", "95"));

        assertEquals("90.00", preview.before().get("score").toString());
        assertEquals("95", preview.after().get("score").toString());
        assertEquals(0L, db.queryForObject("SELECT version FROM grade_record WHERE id=?", Long.class, gradeId));
        assertEquals(new java.math.BigDecimal("90.00"), db.queryForObject("SELECT score_value FROM grade_record WHERE id=?", java.math.BigDecimal.class, gradeId));

        ApiException denied = assertThrows(ApiException.class, () -> gradeWrites.previewUpdateGrade(teacher, gradeId,
                Map.of("version", "0", "courseId", Long.toString(courseTwoId))));
        assertEquals("SCOPE_DENIED", denied.code());

        domain.addGrade(admin(), grade(studentOneId, courseTwoId, "77"));
        ApiException duplicate = assertThrows(ApiException.class, () -> gradeWrites.previewUpdateGrade(admin(), gradeId,
                Map.of("version", "0", "courseId", Long.toString(courseTwoId))));
        assertEquals("DUPLICATE_GRADE", duplicate.code());

        var deletePreview = gradeWrites.previewDeleteGrade(teacher, gradeId, 0);
        assertEquals("GRADE_DELETE", deletePreview.operation());
        assertEquals("90.00", deletePreview.before().get("score").toString());
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE id=?", Integer.class, gradeId));
    }

    @Test
    void gradeReferenceAndAccountBindingProtectStudentDeletion() {
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"90"));
        assertThrows(ApiException.class,()->domain.deleteStudent(admin(),studentOneId));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=?",Integer.class,studentOneId));

        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES('test-student-2','test-student-2','not-used','Test Student Two','STUDENT')");
        long boundAccount=db.queryForObject("SELECT id FROM iam_account WHERE username='test-student-2'",Long.class);
        domain.bindStudentAccount(admin(),studentTwoId,Map.of("accountId",Long.toString(boundAccount)));
        assertEquals(studentTwoId,db.queryForObject("SELECT student_id FROM iam_account WHERE id=?",Long.class,boundAccount));
        assertThrows(ApiException.class,()->domain.deleteStudent(admin(),studentTwoId));
        var unlink=new java.util.HashMap<String,Object>();unlink.put("accountId",null);
        domain.bindStudentAccount(admin(),studentTwoId,unlink);
        assertEquals(2L,db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?",Long.class,boundAccount));
        domain.deleteStudent(admin(),studentTwoId);
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=?",Integer.class,studentTwoId));
        assertEquals(1,db.queryForObject("SELECT student_count FROM academic_class WHERE id=?",Integer.class,classOneId));
    }

    @Test
    void invalidBatchLeavesNoFactsOrDerivedRows() {
        var first=grade(studentOneId,courseOneId,"88");
        var invalid=grade(studentTwoId,courseTwoId,"101");
        ApiException error=assertThrows(ApiException.class,()->domain.addGradesBatch(admin(),List.of(first,invalid)));

        assertTrue(error.getMessage().contains("第2条"));
        assertEquals("FAILURE", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals("INVALID_SCORE", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM grade_record",Integer.class));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM student_term_summary",Integer.class));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM class_term_ranking",Integer.class));
    }

    @Test
    void validGradeBatchRecordsSuccessAudit() {
        domain.addGradesBatch(admin(),List.of(grade(studentOneId,courseOneId,"88"),grade(studentTwoId,courseTwoId,"91")));
        assertEquals("SUCCESS",db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM grade_record",Integer.class));
    }

    @Test
    void sameClassConcurrentWritesLeaveProjectionConsistent() throws Exception {
        var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)){
            var first=pool.submit(()->{await(start);domain.addGrade(admin(),grade(studentOneId,courseOneId,"92"));});
            var second=pool.submit(()->{await(start);domain.addGrade(admin(),grade(studentTwoId,courseTwoId,"86"));});
            start.countDown();
            first.get(20,TimeUnit.SECONDS);
            second.get(20,TimeUnit.SECONDS);
        }

        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE class_id=? AND term_id=?",Integer.class,classOneId,termId));
        assertEquals(1,db.queryForObject("SELECT record_count FROM student_term_summary WHERE student_id=? AND term_id=?",Integer.class,studentOneId,termId));
        assertEquals(1,db.queryForObject("SELECT record_count FROM student_term_summary WHERE student_id=? AND term_id=?",Integer.class,studentTwoId,termId));
    }

    @Test
    void concurrentDuplicateGradeCreatesProduceOneCommittedFact() throws Exception {
        var start=new CountDownLatch(1);var outcomes=new java.util.concurrent.atomic.AtomicInteger();
        try(var pool=Executors.newFixedThreadPool(2)){
            var first=pool.submit(()->{await(start);try{domain.addGrade(admin(),grade(studentOneId,courseOneId,"91"));outcomes.incrementAndGet();}catch(ApiException ignored){}});
            var second=pool.submit(()->{await(start);try{domain.addGrade(admin(),grade(studentOneId,courseOneId,"92"));outcomes.incrementAndGet();}catch(ApiException ignored){}});
            start.countDown();first.get(20,TimeUnit.SECONDS);second.get(20,TimeUnit.SECONDS);
        }
        assertEquals(1,outcomes.get());
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",Integer.class,studentOneId,courseOneId,termId));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE student_id=? AND term_id=?",Integer.class,studentOneId,termId));
    }

    @Test
    void gradeScopeAndPaginationAreEnforcedBeforePaging() {
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"90"));
        domain.addGrade(admin(),grade(studentTwoId,courseTwoId,"80"));
        CurrentUser teacher=new CurrentUser(teacherId,"test-teacher","Teacher","TEACHER",0,null);
        CurrentUser counselor=new CurrentUser(counselorId,"test-counselor","Counselor","COUNSELOR",0,null);
        CurrentUser student=new CurrentUser(studentAccountId,"test-student","Student","STUDENT",0,studentOneId);

        assertEquals(1L,domain.gradePage(teacher,null,termId,classOneId,null,null,null,null,1,1).get("total"));
        assertEquals(0,domain.grades(teacher,null,termId,classOneId,courseTwoId,null,null,null).size());
        assertEquals(2L,domain.gradePage(counselor,null,termId,classOneId,null,null,null,null,1,1).get("total"));
        assertEquals(1L,domain.gradePage(student,studentTwoId,termId,null,null,null,null,null,1,10).get("total"));
    }

    @Test
    void analyticsOverviewReturnsOrderedTermMetricsOverHttp() throws Exception {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "59"));
        db.update("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES('STAGE3-TREND-2','Stage 3 Trend Term 2','2099-2100',2)");
        long secondTermId = db.queryForObject("SELECT id FROM academic_term WHERE code='STAGE3-TREND-2'", Long.class);
        var secondTermGrade = new java.util.HashMap<>(grade(studentOneId, courseOneId, "90"));
        secondTermGrade.put("termId", Long.toString(secondTermId));
        domain.addGrade(admin(), secondTermGrade);

        mvc.perform(get("/api/v1/analytics/overview").header("Authorization", "Bearer " + jwt.issue(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recordCount").value(2))
                .andExpect(jsonPath("$.data.studentCount").value(1))
                .andExpect(jsonPath("$.data.terms.length()").value(2))
                .andExpect(jsonPath("$.data.terms[0].termId").value(Long.toString(termId)))
                .andExpect(jsonPath("$.data.terms[0].termName").value("Stage 3 Test Term"))
                .andExpect(jsonPath("$.data.terms[0].averageScore").value(59.0))
                .andExpect(jsonPath("$.data.terms[0].gpa").value(0.0))
                .andExpect(jsonPath("$.data.terms[0].passRate").value(0.0))
                .andExpect(jsonPath("$.data.terms[0].recordCount").value(1))
                .andExpect(jsonPath("$.data.terms[0].studentCount").value(1))
                .andExpect(jsonPath("$.data.terms[1].termId").value(Long.toString(secondTermId)))
                .andExpect(jsonPath("$.data.terms[1].termName").value("Stage 3 Trend Term 2"))
                .andExpect(jsonPath("$.data.terms[1].averageScore").value(90.0))
                .andExpect(jsonPath("$.data.terms[1].gpa").value(4.0))
                .andExpect(jsonPath("$.data.terms[1].passRate").value(100.0))
                .andExpect(jsonPath("$.data.terms[1].recordCount").value(1))
                .andExpect(jsonPath("$.data.terms[1].studentCount").value(1));
    }

    @Test
    void auditEventsClampLimitsAndReturnOnlyRedactedMetadataNewestFirst() throws Exception {
        List<Object[]> syntheticEvents = new java.util.ArrayList<>();
        for (int index = 0; index < 505; index++) {
            syntheticEvents.add(new Object[]{adminId, "Synthetic Admin", "ADMIN", "MATRIX_TEST",
                    "fixture", "matrix-audit-%04d".formatted(index), "SUCCESS", null,
                    "matrix-trace-%04d".formatted(index)});
        }
        db.batchUpdate("INSERT INTO audit_event(actor_id,actor_name,role,action,target_type,target_id,outcome,error_code,trace_id) "
                        + "VALUES(?,?,?,?,?,?,?,?,?)", syntheticEvents);
        int auditRowsBeforeReads = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        String adminToken = jwt.issue(admin());

        mvc.perform(get("/api/v1/admin/audit-events").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(100))
                .andExpect(jsonPath("$.data[0].target_id").value("matrix-audit-0504"))
                .andExpect(jsonPath("$.data[99].target_id").value("matrix-audit-0405"));
        mvc.perform(get("/api/v1/admin/audit-events").param("limit", "0")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].target_id").value("matrix-audit-0504"));
        mvc.perform(get("/api/v1/admin/audit-events").param("limit", "1")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get("/api/v1/admin/audit-events").param("limit", "500")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(500))
                .andExpect(jsonPath("$.data[0].target_id").value("matrix-audit-0504"))
                .andExpect(jsonPath("$.data[499].target_id").value("matrix-audit-0005"))
                .andExpect(jsonPath("$.data[0].password").doesNotExist())
                .andExpect(jsonPath("$.data[0].password_hash").doesNotExist())
                .andExpect(jsonPath("$.data[0].token").doesNotExist())
                .andExpect(jsonPath("$.data[0].request_body").doesNotExist())
                .andExpect(jsonPath("$.data[0].secret").doesNotExist());
        mvc.perform(get("/api/v1/admin/audit-events").param("limit", "501")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(500))
                .andExpect(jsonPath("$.data[499].target_id").value("matrix-audit-0005"));
        mvc.perform(get("/api/v1/admin/audit-events").param("limit", "invalid")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        assertEquals(auditRowsBeforeReads, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
    }

    @Test
    void authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging() throws Exception {
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"90"));
        domain.addGrade(admin(),grade(studentOneId,courseTwoId,"70"));
        domain.addGrade(admin(),grade(studentTwoId,courseOneId,"80"));
        insertStudent("TEST-STUDENT-CLASS2","Test Student Class Two",classTwoId);
        long classTwoStudentId=db.queryForObject("SELECT id FROM student_profile WHERE student_no='TEST-STUDENT-CLASS2'",Long.class);
        domain.addGrade(admin(),grade(classTwoStudentId,courseOneId,"75"));
        var adminToken=jwt.issue(admin());
        var teacherToken=jwt.issue(new CurrentUser(teacherId,"test-teacher","Teacher","TEACHER",0,null));
        var counselorToken=jwt.issue(new CurrentUser(counselorId,"test-counselor","Counselor","COUNSELOR",0,null));
        var studentToken=jwt.issue(new CurrentUser(studentAccountId,"test-student","Student","STUDENT",0,studentOneId));
        long protectedGradeId = db.queryForObject(
                "SELECT id FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",
                Long.class, studentOneId, courseTwoId, termId);
        List<Map<String, Object>> gradesBeforeCounselorStudentMutations = db.queryForList(
                "SELECT * FROM grade_record ORDER BY id");
        List<Map<String, Object>> summariesBeforeCounselorStudentMutations = db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        List<Map<String, Object>> rankingsBeforeCounselorStudentMutations = db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        for (var actor : List.of(Map.entry(counselorToken, counselorId), Map.entry(studentToken, studentAccountId))) {
            int updateDenialsBefore = db.queryForObject(
                    "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                    Integer.class, actor.getValue());
            int deleteDenialsBefore = db.queryForObject(
                    "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                    Integer.class, actor.getValue());
            mvc.perform(patch("/api/v1/grades/" + protectedGradeId).header("Authorization", "Bearer " + actor.getKey())
                            .contentType("application/json").content("{\"version\":0,\"score\":\"91\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
            mvc.perform(delete("/api/v1/grades/" + protectedGradeId).param("version", "0")
                            .header("Authorization", "Bearer " + actor.getKey()))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
            assertEquals(updateDenialsBefore + 1, db.queryForObject(
                    "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                    Integer.class, actor.getValue()));
            assertEquals(deleteDenialsBefore + 1, db.queryForObject(
                    "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                    Integer.class, actor.getValue()));
        }
        assertEquals(gradesBeforeCounselorStudentMutations, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBeforeCounselorStudentMutations, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBeforeCounselorStudentMutations, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        int gradesBeforeInvalidReadFilters = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBeforeInvalidReadFilters = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBeforeInvalidReadFilters = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int auditEventsBeforeInvalidReadFilters = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        List<String> anonymousReadRoutes = List.of("/api/v1/grades", "/api/v1/students", "/api/v1/scope/options",
                "/api/v1/analytics/overview", "/api/v1/classes/" + classOneId + "/rankings?termId=" + termId,
                "/api/v1/admin/classes/statistics", "/api/v1/admin/audit-events");
        for (String route : anonymousReadRoutes) {
            mvc.perform(get(route)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
        for (String bearer : List.of("Bearer " + adminToken, "Bearer " + teacherToken,
                "Bearer " + counselorToken, "Bearer " + studentToken)) {
            mvc.perform(get("/api/v1/students").header("Authorization", bearer).param("pageSize", "101"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PAGE"));
            mvc.perform(get("/api/v1/grades").header("Authorization", bearer).param("pageSize", "101"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PAGE"));
            mvc.perform(get("/api/v1/grades").header("Authorization", bearer)
                            .param("scoreMin", "90").param("scoreMax", "10"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_SCORE_RANGE"));
            mvc.perform(get("/api/v1/grades").header("Authorization", bearer)
                            .param("termId", "not-a-long"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        assertEquals(gradesBeforeInvalidReadFilters,
                db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBeforeInvalidReadFilters,
                db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBeforeInvalidReadFilters,
                db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(auditEventsBeforeInvalidReadFilters,
                db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));

        mvc.perform(get("/api/v1/no-such-route").header("Authorization","Bearer "+adminToken))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(get("/api/v1/analytics/overview"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(post("/api/v1/me/password-verifications").contentType("application/json")
                        .content("{\"password\":\"Guess!234\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(post("/api/v1/auth/captcha").header("Authorization","Bearer "+adminToken))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mvc.perform(get("/api/v1/me/grades").header("Authorization","Bearer "+studentToken).param("pageSize","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2)).andExpect(jsonPath("$.data.items.length()").value(1));
        int studentSelfGradesBeforeTermFilters = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int studentSelfAuditBeforeTermFilters = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        mvc.perform(get("/api/v1/me/grades").header("Authorization", "Bearer " + studentToken)
                        .param("termId", Long.toString(termId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].student_id").value(Long.toString(studentOneId)))
                .andExpect(jsonPath("$.data.items[1].student_id").value(Long.toString(studentOneId)));
        mvc.perform(get("/api/v1/me/grades").header("Authorization", "Bearer " + studentToken)
                        .param("termId", Long.toString(termId + 99_999)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
        assertEquals(studentSelfGradesBeforeTermFilters, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(studentSelfAuditBeforeTermFilters, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        mvc.perform(get("/api/v1/me/grades").header("Authorization","Bearer "+studentToken)
                        .param("studentId",Long.toString(studentTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].student_id").value(Long.toString(studentOneId)))
                .andExpect(jsonPath("$.data.items[1].student_id").value(Long.toString(studentOneId)));
        mvc.perform(get("/api/v1/me/grades").header("Authorization","Bearer "+studentToken).param("pageSize","101"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/grades").header("Authorization","Bearer "+studentToken)
                        .param("studentId",Long.toString(studentTwoId))
                        .param("classId",Long.toString(classTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].student_id").value(Long.toString(studentOneId)))
                .andExpect(jsonPath("$.data.items[1].student_id").value(Long.toString(studentOneId)));
        mvc.perform(get("/api/v1/students/"+studentOneId+"/grade-summary").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()").value(2));
        int counselorDetailGradesBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int counselorDetailSummariesBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int counselorDetailRankingsBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int counselorDetailAuditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        mvc.perform(get("/api/v1/students/" + studentOneId + "/grade-summary")
                        .header("Authorization", "Bearer " + counselorToken)
                        .param("termId", Long.toString(termId)).param("courseId", Long.toString(courseTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].course_id").value(Long.toString(courseTwoId)))
                .andExpect(jsonPath("$.data.records[0].score_value").value(70.0))
                .andExpect(jsonPath("$.data.summaries.length()").value(1))
                .andExpect(jsonPath("$.data.summaries[0].recordCount").value(1))
                .andExpect(jsonPath("$.data.summaries[0].arithmeticAverage").value(70.0));
        assertEquals(counselorDetailGradesBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(counselorDetailSummariesBefore, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(counselorDetailRankingsBefore, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(counselorDetailAuditsBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        mvc.perform(get("/api/v1/students/"+studentOneId+"/grade-summary").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].student_id").value(Long.toString(studentOneId)))
                .andExpect(jsonPath("$.data.records[0].course_id").value(Long.toString(courseOneId)))
                .andExpect(jsonPath("$.data.summaries.length()").value(1))
                .andExpect(jsonPath("$.data.summaries[0].recordCount").value(1));
        int teacherFilteredDetailAuditBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        mvc.perform(get("/api/v1/students/" + studentOneId + "/grade-summary")
                        .header("Authorization", "Bearer " + teacherToken)
                        .param("termId", Long.toString(termId)).param("courseId", Long.toString(courseOneId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].term_id").value(Long.toString(termId)))
                .andExpect(jsonPath("$.data.records[0].course_id").value(Long.toString(courseOneId)))
                .andExpect(jsonPath("$.data.records[0].score_value").value(90.0))
                .andExpect(jsonPath("$.data.summaries.length()").value(1))
                .andExpect(jsonPath("$.data.summaries[0].recordCount").value(1))
                .andExpect(jsonPath("$.data.summaries[0].arithmeticAverage").value(90.0));
        assertEquals(gradesBeforeInvalidReadFilters, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBeforeInvalidReadFilters, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBeforeInvalidReadFilters, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(teacherFilteredDetailAuditBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        mvc.perform(get("/api/v1/students/"+studentOneId+"/grade-summary").header("Authorization","Bearer "+teacherToken)
                        .param("courseId", Long.toString(courseTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()").value(0))
                .andExpect(jsonPath("$.data.summaries.length()").value(0));
        mvc.perform(get("/api/v1/students/"+classTwoStudentId+"/grade-summary").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(get("/api/v1/students/"+studentOneId+"/grade-summary").header("Authorization","Bearer "+adminToken)
                        .param("termId",Long.toString(termId)).param("courseId",Long.toString(courseOneId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].student_id").value(Long.toString(studentOneId)))
                .andExpect(jsonPath("$.data.records[0].course_id").value(Long.toString(courseOneId)))
                .andExpect(jsonPath("$.data.summaries.length()").value(1))
                .andExpect(jsonPath("$.data.summaries[0].recordCount").value(1));
        mvc.perform(get("/api/v1/students/"+studentOneId+"/grade-summary").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()").value(2));
        mvc.perform(get("/api/v1/me/grade-summary").header("Authorization","Bearer "+studentToken)
                        .param("studentId",Long.toString(studentTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()").value(2))
                .andExpect(jsonPath("$.data.records[0].student_id").value(Long.toString(studentOneId)))
                .andExpect(jsonPath("$.data.records[1].student_id").value(Long.toString(studentOneId)));
        for (String nonStudentToken : List.of(adminToken, teacherToken, counselorToken)) {
            mvc.perform(get("/api/v1/me/grade-summary").header("Authorization", "Bearer " + nonStudentToken))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ROLE_REQUIRED"));
        }
        mvc.perform(get("/api/v1/students/"+studentTwoId+"/grade-summary").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()").value(2)).andExpect(jsonPath("$.data.records[0].student_id").value(Long.toString(studentOneId)));
        mvc.perform(get("/api/v1/students").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1)).andExpect(jsonPath("$.data.items[0].id").value(Long.toString(studentOneId)));
        mvc.perform(get("/api/v1/analytics/overview").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.recordCount").value(2));
        mvc.perform(get("/api/v1/analytics/overview").header("Authorization","Bearer "+studentToken)
                        .param("termId",Long.toString(termId))
                        .param("classId",Long.toString(classTwoId))
                        .param("courseId",Long.toString(courseTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.recordCount").value(1))
                .andExpect(jsonPath("$.data.studentCount").value(1))
                .andExpect(jsonPath("$.data.totalScore").value(70))
                .andExpect(jsonPath("$.data.terms.length()").value(1))
                .andExpect(jsonPath("$.data.terms[0].termId").value(Long.toString(termId)))
                .andExpect(jsonPath("$.data.terms[0].recordCount").value(1))
                .andExpect(jsonPath("$.data.terms[0].studentCount").value(1))
                .andExpect(jsonPath("$.data.terms[0].averageScore").value(70.0));
        int studentOptionsAuditCountBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        mvc.perform(get("/api/v1/scope/options").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.classes.length()").value(0))
                .andExpect(jsonPath("$.data.courses.length()").value(0))
                .andExpect(jsonPath("$.data.terms.length()").value(1))
                .andExpect(jsonPath("$.data.departments").doesNotExist());
        assertEquals(studentOptionsAuditCountBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        mvc.perform(get("/api/v1/scope/options").header("Authorization","Bearer "+adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.classes.length()").value(2))
                .andExpect(jsonPath("$.data.courses.length()").value(2)).andExpect(jsonPath("$.data.terms.length()").value(1));
        mvc.perform(get("/api/v1/grades").header("Authorization","Bearer "+teacherToken).param("pageSize","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2)).andExpect(jsonPath("$.data.items.length()").value(1));
        mvc.perform(get("/api/v1/grades").header("Authorization","Bearer "+counselorToken).param("pageSize","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(4));
        int counselorFilteredGradeCountBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int counselorFilteredAuditCountBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        mvc.perform(get("/api/v1/grades").header("Authorization", "Bearer " + counselorToken)
                        .param("classId", Long.toString(classOneId)).param("courseId", Long.toString(courseTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].student_id").value(Long.toString(studentOneId)))
                .andExpect(jsonPath("$.data.items[0].course_id").value(Long.toString(courseTwoId)))
                .andExpect(jsonPath("$.data.items[0].score_value").value(70.0));
        assertEquals(counselorFilteredGradeCountBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(counselorFilteredAuditCountBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        int counselorCombinedFilterAuditBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        mvc.perform(get("/api/v1/grades").header("Authorization", "Bearer " + counselorToken)
                        .param("classId", Long.toString(classOneId)).param("courseId", Long.toString(courseOneId))
                        .param("scoreMin", "85").param("keyword", "Test Student One"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].student_id").value(Long.toString(studentOneId)))
                .andExpect(jsonPath("$.data.items[0].course_id").value(Long.toString(courseOneId)))
                .andExpect(jsonPath("$.data.items[0].score_value").value(90.0));
        assertEquals(counselorCombinedFilterAuditBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        mvc.perform(get("/api/v1/students").header("Authorization","Bearer "+counselorToken).param("classId",Long.toString(classOneId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2));
        mvc.perform(get("/api/v1/students").header("Authorization","Bearer "+counselorToken).param("classId",Long.toString(classTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        mvc.perform(get("/api/v1/analytics/overview").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.recordCount").value(4))
                .andExpect(jsonPath("$.data.terms.length()").value(1))
                .andExpect(jsonPath("$.data.terms[0].recordCount").value(4))
                .andExpect(jsonPath("$.data.terms[0].studentCount").value(3))
                .andExpect(jsonPath("$.data.terms[0].averageScore").value(78.8));
        mvc.perform(get("/api/v1/scope/options").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.classes.length()").value(2)).andExpect(jsonPath("$.data.courses.length()").value(0))
                .andExpect(jsonPath("$.data.classes[0].id").value(Long.toString(classOneId)))
                .andExpect(jsonPath("$.data.classes[1].id").value(Long.toString(classTwoId)));
        mvc.perform(get("/api/v1/grades/export").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ROLE_REQUIRED"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' AND outcome='FAILURE' AND error_code='ROLE_REQUIRED'",
                Integer.class, counselorId));
        mvc.perform(get("/api/v1/analytics/overview").header("Authorization","Bearer "+teacherToken).param("classId",Long.toString(classOneId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.recordCount").value(2))
                .andExpect(jsonPath("$.data.terms.length()").value(1))
                .andExpect(jsonPath("$.data.terms[0].recordCount").value(2))
                .andExpect(jsonPath("$.data.terms[0].studentCount").value(2))
                .andExpect(jsonPath("$.data.terms[0].averageScore").value(85.0));
        mvc.perform(get("/api/v1/analytics/overview").header("Authorization","Bearer "+teacherToken)
                        .param("classId",Long.toString(classOneId))
                        .param("courseId",Long.toString(courseTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.recordCount").value(0))
                .andExpect(jsonPath("$.data.studentCount").value(0));
        mvc.perform(get("/api/v1/analytics/overview").header("Authorization","Bearer "+teacherToken)
                        .param("classId",Long.toString(classTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.recordCount").value(0))
                .andExpect(jsonPath("$.data.studentCount").value(0));
        mvc.perform(get("/api/v1/analytics/overview").header("Authorization","Bearer "+counselorToken)
                        .param("classId",Long.toString(classTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.recordCount").value(1))
                .andExpect(jsonPath("$.data.studentCount").value(1))
                .andExpect(jsonPath("$.data.terms.length()").value(1))
                .andExpect(jsonPath("$.data.terms[0].recordCount").value(1))
                .andExpect(jsonPath("$.data.terms[0].studentCount").value(1))
                .andExpect(jsonPath("$.data.terms[0].averageScore").value(75.0));
        mvc.perform(get("/api/v1/grades").header("Authorization","Bearer "+teacherToken)
                        .param("classId",Long.toString(classOneId))
                        .param("courseId",Long.toString(courseTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
        mvc.perform(get("/api/v1/scope/options").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.classes.length()").value(1)).andExpect(jsonPath("$.data.courses.length()").value(1))
                .andExpect(jsonPath("$.data.classes[0].id").value(Long.toString(classOneId)))
                .andExpect(jsonPath("$.data.courses[0].id").value(Long.toString(courseOneId)));
        mvc.perform(get("/api/v1/classes/"+classOneId+"/rankings").header("Authorization","Bearer "+teacherToken)
                        .param("termId",Long.toString(termId)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ROLE_REQUIRED"));
        mvc.perform(get("/api/v1/classes/"+classOneId+"/rankings/all-terms").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ROLE_REQUIRED"));
        mvc.perform(get("/api/v1/grades/import-template").header("Authorization","Bearer "+adminToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/grades/import-template").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/grades/export").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' AND outcome='SUCCESS'",
                Integer.class, teacherId));
        mvc.perform(get("/api/v1/grades/export").header("Authorization","Bearer "+adminToken))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' AND outcome='SUCCESS'",
                Integer.class, adminId));
        mvc.perform(get("/api/v1/classes/"+classOneId+"/rankings").header("Authorization","Bearer "+counselorToken).param("termId",Long.toString(termId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2));
        mvc.perform(get("/api/v1/classes/"+classOneId+"/rankings/all-terms").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/classes/"+classTwoId+"/rankings/all-terms").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/classes/"+classTwoId+"/rankings/all-terms").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(get("/api/v1/classes/"+classOneId+"/rankings").header("Authorization","Bearer "+studentToken).param("termId",Long.toString(termId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].student_id").value(Long.toString(studentOneId)));
        mvc.perform(get("/api/v1/classes/"+classOneId+"/rankings/all-terms").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].student_id").value(Long.toString(studentOneId)));
        mvc.perform(get("/api/v1/classes/"+classTwoId+"/rankings").header("Authorization","Bearer "+studentToken)
                        .param("termId",Long.toString(termId)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(get("/api/v1/classes/"+classTwoId+"/rankings/all-terms").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(get("/api/v1/classes/" + (classOneId + 99_999) + "/rankings")
                        .param("termId", Long.toString(termId)).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(get("/api/v1/classes/" + (classOneId + 99_999) + "/rankings/all-terms")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        int missingRankingTargetAuditCount = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        long missingRankingClassId = classOneId + 99_999;
        for (String token : List.of("Bearer " + teacherToken, "Bearer " + counselorToken, "Bearer " + studentToken)) {
            String expectedCode = token.equals("Bearer " + teacherToken) ? "ROLE_REQUIRED" : "SCOPE_DENIED";
            mvc.perform(get("/api/v1/classes/" + missingRankingClassId + "/rankings")
                            .param("termId", Long.toString(termId)).header("Authorization", token))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(expectedCode));
            mvc.perform(get("/api/v1/classes/" + missingRankingClassId + "/rankings/all-terms")
                            .header("Authorization", token))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(expectedCode));
        }
        assertEquals(missingRankingTargetAuditCount, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        mvc.perform(get("/api/v1/classes/" + classOneId + "/rankings")
                        .param("termId", Long.toString(termId + 99_999)).header("Authorization", "Bearer " + counselorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(get("/api/v1/classes/" + classOneId + "/rankings")
                        .param("termId", Long.toString(termId + 99_999)).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(get("/api/v1/classes/" + classOneId + "/rankings")
                        .param("termId", Long.toString(termId + 99_999)).header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        for (String token : List.of("Bearer " + adminToken, "Bearer " + teacherToken,
                "Bearer " + counselorToken, "Bearer " + studentToken)) {
            mvc.perform(get("/api/v1/classes/" + classOneId + "/rankings").header("Authorization", token))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        mvc.perform(get("/api/v1/classes/not-a-long/rankings").param("termId", Long.toString(termId))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        int adminMalformedRankingAuditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        mvc.perform(get("/api/v1/classes/" + classOneId + "/rankings").param("termId", "not-a-long")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        assertEquals(gradesBeforeInvalidReadFilters, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBeforeInvalidReadFilters, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBeforeInvalidReadFilters, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(adminMalformedRankingAuditsBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        mvc.perform(get("/api/v1/classes/" + classOneId + "/rankings").param("termId", "not-a-long")
                        .header("Authorization", "Bearer " + counselorToken))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        db.update("DELETE FROM staff_class_scope WHERE staff_account_id=? AND class_id=?",counselorId,classTwoId);
        mvc.perform(get("/api/v1/classes/"+classTwoId+"/rankings").header("Authorization","Bearer "+counselorToken).param("termId",Long.toString(termId)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(get("/api/v1/classes/"+classTwoId+"/rankings/all-terms").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(get("/api/v1/students/"+classTwoStudentId+"/grade-summary").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(get("/api/v1/students").header("Authorization","Bearer "+counselorToken)
                        .param("classId",Long.toString(classTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
        mvc.perform(get("/api/v1/grades").header("Authorization","Bearer "+counselorToken)
                        .param("classId",Long.toString(classTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
        mvc.perform(get("/api/v1/scope/options").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.classes.length()").value(1))
                .andExpect(jsonPath("$.data.classes[0].id").value(Long.toString(classOneId)));
        mvc.perform(get("/api/v1/analytics/overview").header("Authorization","Bearer "+counselorToken)
                        .param("classId",Long.toString(classTwoId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentCount").value(0))
                .andExpect(jsonPath("$.data.recordCount").value(0));
        mvc.perform(get("/api/v1/students/"+studentOneId+"/grade-summary").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()").value(1));
        mvc.perform(post("/api/v1/grades").header("Authorization","Bearer "+teacherToken).contentType("application/json").content("{\"studentId\":\""+studentOneId+"\",\"courseId\":\""+courseTwoId+"\",\"termId\":\""+termId+"\",\"score\":\"88\",\"assessmentType\":\"EXAM\"}"))
                .andExpect(status().isForbidden());
        long allowedGradeId=db.queryForObject("SELECT id FROM grade_record WHERE student_id=? AND course_id=?",Long.class,studentOneId,courseOneId);
        mvc.perform(patch("/api/v1/grades/"+allowedGradeId).header("Authorization","Bearer "+teacherToken).contentType("application/json")
                        .content("{\"version\":0,\"score\":\"91\"}"))
                .andExpect(status().isOk());
        db.update("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES('STAGE3-TEACHER-MOVE','Teacher Move Term','2099-2100',2)");
        long teacherMoveTermId = db.queryForObject("SELECT id FROM academic_term WHERE code='STAGE3-TEACHER-MOVE'", Long.class);
        long classOneCountBeforeTeacherOwnedMove = db.queryForObject(
                "SELECT student_count FROM academic_class WHERE id=?", Long.class, classOneId);
        int teacherMoveSuccessBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='SUCCESS'",
                Integer.class, teacherId);
        mvc.perform(patch("/api/v1/grades/" + allowedGradeId).header("Authorization", "Bearer " + teacherToken)
                        .contentType("application/json")
                        .content("{\"version\":1,\"studentId\":\"" + studentTwoId + "\",\"termId\":\""
                                + teacherMoveTermId + "\",\"score\":\"86\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(2));
        assertEquals(studentTwoId, db.queryForObject("SELECT student_id FROM grade_record WHERE id=?", Long.class, allowedGradeId));
        assertEquals(teacherMoveTermId, db.queryForObject("SELECT term_id FROM grade_record WHERE id=?", Long.class, allowedGradeId));
        assertEquals(86, db.queryForObject("SELECT score_value FROM grade_record WHERE id=?", java.math.BigDecimal.class, allowedGradeId).intValue());
        assertEquals(1, db.queryForObject("SELECT record_count FROM student_term_summary WHERE student_id=? AND term_id=?",
                Integer.class, studentOneId, termId));
        assertEquals(1, db.queryForObject("SELECT record_count FROM student_term_summary WHERE student_id=? AND term_id=?",
                Integer.class, studentTwoId, teacherMoveTermId));
        assertEquals(1, db.queryForObject("SELECT record_count FROM student_term_summary WHERE student_id=? AND scope_key='ALL'",
                Integer.class, studentOneId));
        assertEquals(2, db.queryForObject("SELECT record_count FROM student_term_summary WHERE student_id=? AND scope_key='ALL'",
                Integer.class, studentTwoId));
        assertEquals(1, db.queryForObject("SELECT competition_rank FROM class_term_ranking WHERE student_id=? AND class_id=? AND term_id=?",
                Integer.class, studentTwoId, classOneId, termId));
        assertEquals(1, db.queryForObject("SELECT competition_rank FROM class_term_ranking WHERE student_id=? AND class_id=? AND term_id=?",
                Integer.class, studentTwoId, classOneId, teacherMoveTermId));
        assertEquals(classOneCountBeforeTeacherOwnedMove, db.queryForObject(
                "SELECT student_count FROM academic_class WHERE id=?", Long.class, classOneId));
        assertEquals(teacherMoveSuccessBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='SUCCESS'",
                Integer.class, teacherId));
        List<Map<String,Object>> gradeFactsBeforeDeniedTeacherDestinationCourse = db.queryForList(
                "SELECT * FROM grade_record ORDER BY id");
        List<Map<String,Object>> summariesBeforeDeniedTeacherDestinationCourse = db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        List<Map<String,Object>> rankingsBeforeDeniedTeacherDestinationCourse = db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        int censusBeforeDeniedTeacherDestinationCourse = db.queryForObject(
                "SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class);
        int destinationCourseFailuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId);
        mvc.perform(patch("/api/v1/grades/" + allowedGradeId).header("Authorization", "Bearer " + teacherToken)
                        .contentType("application/json")
                        .content("{\"version\":2,\"courseId\":\"" + courseTwoId + "\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        assertEquals(gradeFactsBeforeDeniedTeacherDestinationCourse, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBeforeDeniedTeacherDestinationCourse, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBeforeDeniedTeacherDestinationCourse, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(censusBeforeDeniedTeacherDestinationCourse, db.queryForObject(
                "SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class));
        assertEquals(destinationCourseFailuresBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId));
        List<Map<String,Object>> factsBeforeDeniedDestinationClass = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        List<Map<String,Object>> summariesBeforeDeniedDestinationClass = db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        List<Map<String,Object>> rankingsBeforeDeniedDestinationClass = db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        int censusBeforeDeniedDestinationClass = db.queryForObject(
                "SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class);
        int destinationClassFailuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId);
        mvc.perform(patch("/api/v1/grades/"+allowedGradeId).header("Authorization","Bearer "+teacherToken).contentType("application/json")
                        .content("{\"version\":2,\"studentId\":\""+classTwoStudentId+"\",\"courseId\":\""+courseOneId+"\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        assertEquals(factsBeforeDeniedDestinationClass, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBeforeDeniedDestinationClass, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBeforeDeniedDestinationClass, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(censusBeforeDeniedDestinationClass, db.queryForObject(
                "SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class));
        assertEquals(destinationClassFailuresBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId));
        assertEquals(studentTwoId,db.queryForObject("SELECT student_id FROM grade_record WHERE id=?",Long.class,allowedGradeId));
        long outsideGradeId=db.queryForObject("SELECT id FROM grade_record WHERE student_id=? AND course_id=?",Long.class,studentOneId,courseTwoId);
        List<Map<String,Object>> gradeFactsBeforeDeniedTeacherMaintenance = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        List<Map<String,Object>> summariesBeforeDeniedTeacherMaintenance = db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        List<Map<String,Object>> rankingsBeforeDeniedTeacherMaintenance = db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        Map<String,Integer> censusBeforeDeniedTeacherMaintenance = db.query("SELECT id,student_count FROM academic_class ORDER BY id",
                (rs, row) -> Map.entry(Integer.toString(rs.getInt("id")), rs.getInt("student_count")))
                .stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (first, second) -> first, java.util.LinkedHashMap::new));
        int teacherUpdateFailuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId);
        mvc.perform(patch("/api/v1/grades/"+outsideGradeId).header("Authorization","Bearer "+teacherToken).contentType("application/json")
                        .content("{\"version\":0,\"courseId\":\""+courseOneId+"\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        assertEquals(gradeFactsBeforeDeniedTeacherMaintenance, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBeforeDeniedTeacherMaintenance, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBeforeDeniedTeacherMaintenance, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(censusBeforeDeniedTeacherMaintenance, db.query("SELECT id,student_count FROM academic_class ORDER BY id",
                (rs, row) -> Map.entry(Integer.toString(rs.getInt("id")), rs.getInt("student_count")))
                .stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (first, second) -> first, java.util.LinkedHashMap::new)));
        assertEquals(teacherUpdateFailuresBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId));
        int teacherDeleteFailuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId);
        mvc.perform(delete("/api/v1/grades/"+outsideGradeId).param("version","1").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        assertEquals(gradeFactsBeforeDeniedTeacherMaintenance, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBeforeDeniedTeacherMaintenance, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBeforeDeniedTeacherMaintenance, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(censusBeforeDeniedTeacherMaintenance, db.query("SELECT id,student_count FROM academic_class ORDER BY id",
                (rs, row) -> Map.entry(Integer.toString(rs.getInt("id")), rs.getInt("student_count")))
                .stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (first, second) -> first, java.util.LinkedHashMap::new)));
        assertEquals(teacherDeleteFailuresBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId));
        insertStudent("TEST-STUDENT-BATCH-ALLOWED","Test Student Batch Allowed",classOneId);
        long allowedBatchStudentId=db.queryForObject("SELECT id FROM student_profile WHERE student_no='TEST-STUDENT-BATCH-ALLOWED'",Long.class);
        mvc.perform(post("/api/v1/grades/batch").header("Authorization","Bearer "+teacherToken).contentType("application/json")
                        .content("[{\"studentId\":"+allowedBatchStudentId+",\"courseId\":"+courseOneId+",\"termId\":"+termId+",\"score\":\"88\",\"assessmentType\":\"EXAM\"}]"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.created").value(1));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=?",Integer.class,allowedBatchStudentId,courseOneId));
        insertStudent("TEST-STUDENT-BATCH","Test Student Batch",classOneId);
        long batchStudentId=db.queryForObject("SELECT id FROM student_profile WHERE student_no='TEST-STUDENT-BATCH'",Long.class);
        int gradesBeforeDeniedTeacherMixedBatch = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBeforeDeniedTeacherMixedBatch = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBeforeDeniedTeacherMixedBatch = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int scopeBatchFailuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId);
        mvc.perform(post("/api/v1/grades/batch").header("Authorization","Bearer "+teacherToken).contentType("application/json")
                        .content("[{\"studentId\":\""+batchStudentId+"\",\"courseId\":\""+courseOneId+"\",\"termId\":\""+termId+"\",\"score\":\"88\",\"assessmentType\":\"EXAM\"},{\"studentId\":\""+batchStudentId+"\",\"courseId\":\""+courseTwoId+"\",\"termId\":\""+termId+"\",\"score\":\"88\",\"assessmentType\":\"EXAM\"}]"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("第2条")));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=?",Integer.class,batchStudentId));
        assertEquals(gradesBeforeDeniedTeacherMixedBatch, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBeforeDeniedTeacherMixedBatch, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBeforeDeniedTeacherMixedBatch, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(scopeBatchFailuresBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId));
        mvc.perform(get("/api/v1/grades/export").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ROLE_REQUIRED"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_EXPORT' AND outcome='FAILURE' AND error_code='ROLE_REQUIRED'",
                Integer.class, studentAccountId));
        String validGrade="{\"studentId\":\""+studentOneId+"\",\"courseId\":\""+courseOneId+"\",\"termId\":\""+termId+"\",\"score\":\"88\",\"assessmentType\":\"EXAM\"}";
        int gradesBeforeDeniedCounselorStudentCreate = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBeforeDeniedCounselorStudentCreate = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBeforeDeniedCounselorStudentCreate = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int counselorCreateDeniedBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, counselorId);
        int studentCreateDeniedBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, studentAccountId);
        mvc.perform(post("/api/v1/grades").header("Authorization","Bearer "+counselorToken).contentType("application/json").content(validGrade))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(post("/api/v1/grades").header("Authorization","Bearer "+studentToken).contentType("application/json").content(validGrade))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        assertEquals(gradesBeforeDeniedCounselorStudentCreate, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBeforeDeniedCounselorStudentCreate, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBeforeDeniedCounselorStudentCreate, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(counselorCreateDeniedBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, counselorId));
        assertEquals(studentCreateDeniedBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, studentAccountId));
        int gradesBeforeDeniedStudentBatch = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBeforeDeniedStudentBatch = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBeforeDeniedStudentBatch = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int censusBeforeDeniedStudentBatch = db.queryForObject("SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class);
        int studentBatchFailuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, studentAccountId);
        mvc.perform(post("/api/v1/grades/batch").header("Authorization","Bearer "+studentToken).contentType("application/json")
                        .content("[{\"studentId\":\""+batchStudentId+"\",\"courseId\":\""+courseOneId+"\",\"termId\":\""+termId+"\",\"score\":\"88\",\"assessmentType\":\"EXAM\"}]"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        assertEquals(gradesBeforeDeniedStudentBatch, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBeforeDeniedStudentBatch, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBeforeDeniedStudentBatch, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(censusBeforeDeniedStudentBatch, db.queryForObject("SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",
                Integer.class, batchStudentId, courseOneId, termId));
        assertEquals(studentBatchFailuresBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, studentAccountId));
        mvc.perform(patch("/api/v1/grades/"+allowedGradeId).header("Authorization","Bearer "+studentToken).contentType("application/json")
                        .content("{\"version\":1,\"score\":\"92\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/grades/"+allowedGradeId).param("version","1").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isForbidden());
        int gradesBeforeDeniedImports = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBeforeDeniedImports = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBeforeDeniedImports = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int censusBeforeDeniedImports = db.queryForObject("SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class);
        int auditsBeforeDeniedImports = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        mvc.perform(get("/api/v1/grades/import-template").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/v1/grades/import").file(new MockMultipartFile("file","grades.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",new byte[]{1}))
                        .header("Authorization","Bearer "+studentToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/grades/import-template").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(multipart("/api/v1/grades/import").file(new MockMultipartFile("file","grades.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",new byte[]{1}))
                        .header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertEquals(gradesBeforeDeniedImports, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBeforeDeniedImports, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBeforeDeniedImports, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(censusBeforeDeniedImports, db.queryForObject("SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class));
        assertEquals(auditsBeforeDeniedImports, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        mvc.perform(get("/api/v1/admin/classes/statistics").param("departmentId",Long.toString(departmentId))
                        .header("Authorization","Bearer "+adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].class_id").value(Long.toString(classOneId)))
                .andExpect(jsonPath("$.data[1].class_id").value(Long.toString(classTwoId)))
                .andExpect(jsonPath("$.data[0].department_id").value(Long.toString(departmentId)))
                .andExpect(jsonPath("$.data[1].department_id").value(Long.toString(departmentId)));
        mvc.perform(get("/api/v1/admin/classes/statistics").param("entryYear","2099")
                        .header("Authorization","Bearer "+adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].entry_year").value(2099))
                .andExpect(jsonPath("$.data[1].entry_year").value(2099));
        mvc.perform(get("/api/v1/admin/classes/statistics").param("departmentId",Long.toString(departmentId+9999))
                        .header("Authorization","Bearer "+adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(get("/api/v1/admin/classes/statistics").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/v1/admin/classes/statistics").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/v1/admin/classes/statistics").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(post("/api/v1/admin/derived-data/rebuild").header("Authorization","Bearer "+adminToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/audit-events").header("Authorization","Bearer "+adminToken))
                .andExpect(status().isOk());
        int summariesBeforeDeniedAdminOperations = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBeforeDeniedAdminOperations = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int censusBeforeDeniedAdminOperations = db.queryForObject("SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class);
        int auditEventsBeforeDeniedAdminOperations = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        mvc.perform(post("/api/v1/admin/derived-data/rebuild"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/v1/admin/audit-events").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/v1/admin/audit-events").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/v1/admin/audit-events").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(post("/api/v1/admin/derived-data/rebuild").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(post("/api/v1/admin/derived-data/rebuild").header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(post("/api/v1/admin/derived-data/rebuild").header("Authorization","Bearer "+studentToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertEquals(summariesBeforeDeniedAdminOperations,
                db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBeforeDeniedAdminOperations,
                db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(censusBeforeDeniedAdminOperations,
                db.queryForObject("SELECT COALESCE(SUM(student_count),0) FROM academic_class", Integer.class));
        assertEquals(auditEventsBeforeDeniedAdminOperations,
                db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));

        db.update("DELETE FROM staff_class_scope WHERE staff_account_id=?", teacherId);
        db.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=?", teacherId);
        int gradesBeforeEmptyTeacherWrites = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBeforeEmptyTeacherWrites = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBeforeEmptyTeacherWrites = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int gradeCreateFailuresBeforeEmptyTeacherWrites = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId);
        int gradeBatchFailuresBeforeEmptyTeacherWrites = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId);
        mvc.perform(get("/api/v1/students").header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
        mvc.perform(get("/api/v1/grades").header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
        mvc.perform(get("/api/v1/analytics/overview").header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.recordCount").value(0))
                .andExpect(jsonPath("$.data.studentCount").value(0));
        mvc.perform(get("/api/v1/scope/options").header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.classes.length()").value(0))
                .andExpect(jsonPath("$.data.courses.length()").value(0));
        mvc.perform(get("/api/v1/students/{id}/grade-summary", studentOneId)
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(post("/api/v1/grades").header("Authorization", "Bearer " + teacherToken)
                        .contentType("application/json")
                        .content("{\"studentId\":\"" + batchStudentId + "\",\"courseId\":\"" + courseOneId
                                + "\",\"termId\":\"" + termId + "\",\"score\":\"88\",\"assessmentType\":\"EXAM\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(post("/api/v1/grades/batch").header("Authorization", "Bearer " + teacherToken)
                        .contentType("application/json")
                        .content("[{\"studentId\":\"" + batchStudentId + "\",\"courseId\":\"" + courseOneId
                                + "\",\"termId\":\"" + termId + "\",\"score\":\"88\",\"assessmentType\":\"EXAM\"}]"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        byte[] emptyTeacherExport = mvc.perform(get("/api/v1/grades/export").header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (var workbook = org.apache.poi.ss.usermodel.WorkbookFactory.create(new java.io.ByteArrayInputStream(emptyTeacherExport))) {
            assertEquals(0, workbook.getSheetAt(0).getLastRowNum());
        }
        assertEquals(gradesBeforeEmptyTeacherWrites, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBeforeEmptyTeacherWrites, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBeforeEmptyTeacherWrites, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=?",
                Integer.class, batchStudentId, courseOneId));
        assertEquals(gradeCreateFailuresBeforeEmptyTeacherWrites + 1,
                db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                        Integer.class, teacherId));
        assertEquals(gradeBatchFailuresBeforeEmptyTeacherWrites + 1,
                db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                        Integer.class, teacherId));
        insertStudent("SCOPE-COUNSELOR-BATCH", "Scope Counselor Batch", classOneId);
        db.update("UPDATE academic_class SET student_count=student_count+1 WHERE id=?", classOneId);
        long counselorBatchStudentId = db.queryForObject(
                "SELECT id FROM student_profile WHERE student_no='SCOPE-COUNSELOR-BATCH'", Long.class);
        int gradesBeforeCounselorBatch = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBeforeCounselorBatch = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBeforeCounselorBatch = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int counselorBatchFailuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, counselorId);
        mvc.perform(post("/api/v1/grades/batch").header("Authorization", "Bearer " + counselorToken)
                        .contentType("application/json")
                        .content("[{\"studentId\":\"" + counselorBatchStudentId + "\",\"courseId\":\"" + courseOneId
                                + "\",\"termId\":\"" + termId + "\",\"score\":\"88\",\"assessmentType\":\"EXAM\"}]"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        assertEquals(gradesBeforeCounselorBatch, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBeforeCounselorBatch, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBeforeCounselorBatch, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",
                Integer.class, counselorBatchStudentId, courseOneId, termId));
        assertEquals(counselorBatchFailuresBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, counselorId));
    }

    @Test
    void teacherScopeOptionsSerializeWithConcurrentGrantReplacement() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "test-teacher", "TEACHER", 0, null));
        CountDownLatch optionsRequestStarted = new CountDownLatch(1);
        String writeSignal = "scopeopt_" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 24);
        var executor = Executors.newFixedThreadPool(2);
        db.execute("CREATE TRIGGER stage3_pause_teacher_scope_options BEFORE INSERT ON teacher_course_scope FOR EACH ROW "
                + "BEGIN IF NEW.teacher_account_id=" + teacherId + " THEN DO GET_LOCK('" + writeSignal
                + "',0); DO SLEEP(2); END IF; END");
        try {
            String adminToken = jwt.issue(admin());
            Future<org.springframework.test.web.servlet.MvcResult> replacement = executor.submit(() ->
                    mvc.perform(put("/api/v1/admin/accounts/{id}/course-scope", teacherId)
                                    .header("Authorization", "Bearer " + adminToken)
                                    .contentType("application/json")
                                    .content("{\"courseIds\":[\"" + courseTwoId + "\"]}"))
                            .andReturn());
            awaitMySqlNamedLock(writeSignal);

            Future<org.springframework.test.web.servlet.MvcResult> options = executor.submit(() -> {
                optionsRequestStarted.countDown();
                return mvc.perform(get("/api/v1/scope/options").header("Authorization", "Bearer " + teacherToken))
                        .andReturn();
            });
            assertTrue(optionsRequestStarted.await(5, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> options.get(1, TimeUnit.SECONDS),
                    "scope-options must wait until the grant transaction holding the account row commits");

            var replacementResponse = replacement.get(5, TimeUnit.SECONDS);
            assertEquals(200, replacementResponse.getResponse().getStatus());
            var response = options.get(5, TimeUnit.SECONDS);
            assertEquals(200, response.getResponse().getStatus());
            org.springframework.test.util.JsonPathExpectationsHelper classes =
                    new org.springframework.test.util.JsonPathExpectationsHelper("$.data.classes[0].id");
            org.springframework.test.util.JsonPathExpectationsHelper courses =
                    new org.springframework.test.util.JsonPathExpectationsHelper("$.data.courses[0].id");
            classes.assertValue(response.getResponse().getContentAsString(), Long.toString(classOneId));
            courses.assertValue(response.getResponse().getContentAsString(), Long.toString(courseTwoId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=? AND course_id=?", Integer.class, teacherId, courseTwoId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND outcome='SUCCESS' AND target_id=?", Integer.class, adminId, Long.toString(teacherId)));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_scope_options");
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void counselorScopeOptionsSerializeWithConcurrentClassGrantReplacement() throws Exception {
        String counselorToken = jwt.issue(new CurrentUser(counselorId, "test-counselor", "test-counselor", "COUNSELOR", 0, null));
        CountDownLatch optionsRequestStarted = new CountDownLatch(1);
        String writeSignal = "scopeopt_" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 24);
        var executor = Executors.newFixedThreadPool(2);
        db.execute("CREATE TRIGGER stage3_pause_counselor_scope_options BEFORE INSERT ON staff_class_scope FOR EACH ROW "
                + "BEGIN IF NEW.staff_account_id=" + counselorId + " THEN DO GET_LOCK('" + writeSignal
                + "',0); DO SLEEP(2); END IF; END");
        try {
            String adminToken = jwt.issue(admin());
            Future<org.springframework.test.web.servlet.MvcResult> replacement = executor.submit(() ->
                    mvc.perform(put("/api/v1/admin/accounts/{id}/class-scope", counselorId)
                                    .header("Authorization", "Bearer " + adminToken)
                                    .contentType("application/json")
                                    .content("{\"classIds\":[\"" + classTwoId + "\"]}"))
                            .andReturn());
            awaitMySqlNamedLock(writeSignal);

            Future<org.springframework.test.web.servlet.MvcResult> options = executor.submit(() -> {
                optionsRequestStarted.countDown();
                return mvc.perform(get("/api/v1/scope/options").header("Authorization", "Bearer " + counselorToken))
                        .andReturn();
            });
            assertTrue(optionsRequestStarted.await(5, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> options.get(1, TimeUnit.SECONDS),
                    "counselor options must wait for the class grant transaction");

            var replacementResponse = replacement.get(5, TimeUnit.SECONDS);
            assertEquals(200, replacementResponse.getResponse().getStatus());
            var response = options.get(5, TimeUnit.SECONDS);
            assertEquals(200, response.getResponse().getStatus());
            String body = response.getResponse().getContentAsString();
            new org.springframework.test.util.JsonPathExpectationsHelper("$.data.classes.length()")
                    .assertValue(body, 1);
            new org.springframework.test.util.JsonPathExpectationsHelper("$.data.classes[0].id")
                    .assertValue(body, Long.toString(classTwoId));
            new org.springframework.test.util.JsonPathExpectationsHelper("$.data.courses.length()")
                    .assertValue(body, 0);
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=? AND class_id=?", Integer.class, counselorId, classTwoId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND outcome='SUCCESS' AND target_id=?", Integer.class, adminId, Long.toString(counselorId)));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_counselor_scope_options");
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void scopeOptionsRejectCredentialChangedWhileRequestWaitsForAccountLock() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "test-teacher", "TEACHER", 0, null));
        CountDownLatch accountChangedButUncommitted = new CountDownLatch(1);
        CountDownLatch allowAccountCommit = new CountDownLatch(1);
        CountDownLatch optionsRequestStarted = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> roleChange = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                db.queryForObject("SELECT id FROM iam_account WHERE id=? FOR UPDATE", Long.class, teacherId);
                db.update("UPDATE iam_account SET role='COUNSELOR',auth_version=auth_version+1 WHERE id=?", teacherId);
                accountChangedButUncommitted.countDown();
                try {
                    if (!allowAccountCommit.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("scope option identity test did not release account transaction");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(interrupted);
                }
                return null;
            }));
            assertTrue(accountChangedButUncommitted.await(5, TimeUnit.SECONDS));

            Future<org.springframework.test.web.servlet.MvcResult> options = executor.submit(() -> {
                optionsRequestStarted.countDown();
                return mvc.perform(get("/api/v1/scope/options").header("Authorization", "Bearer " + teacherToken))
                        .andReturn();
            });
            assertTrue(optionsRequestStarted.await(5, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> options.get(1, TimeUnit.SECONDS),
                    "scope-options must wait for the account mutation that follows bearer authentication");

            allowAccountCommit.countDown();
            roleChange.get(5, TimeUnit.SECONDS);
            var response = options.get(5, TimeUnit.SECONDS);
            assertEquals(401, response.getResponse().getStatus());
            new org.springframework.test.util.JsonPathExpectationsHelper("$.code")
                    .assertValue(response.getResponse().getContentAsString(), "UNAUTHORIZED");
            assertEquals("COUNSELOR", db.queryForObject("SELECT role FROM iam_account WHERE id=?", String.class, teacherId));
            assertEquals(1L, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, teacherId));
        } finally {
            allowAccountCommit.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void scopeOptionsRejectsDisabledAndDeletedAccountAfterBearerAuthentication() throws Exception {
        String[] mutations = {
                "UPDATE iam_account SET status='DISABLED',auth_version=auth_version+1 WHERE id=?",
                "UPDATE iam_account SET deleted_at=CURRENT_TIMESTAMP(6),auth_version=auth_version+1 WHERE id=?"
        };
        var executor = Executors.newFixedThreadPool(2);
        try {
            for (int index = 0; index < mutations.length; index++) {
                if (index == 1) {
                    db.update("UPDATE iam_account SET status='ACTIVE',deleted_at=NULL,auth_version=0 WHERE id=?", teacherId);
                }
                int mutationIndex = index;
                String token = jwt.issue(new CurrentUser(teacherId, "test-teacher", "test-teacher", "TEACHER", 0, null));
                CountDownLatch accountChangedButUncommitted = new CountDownLatch(1);
                CountDownLatch allowAccountCommit = new CountDownLatch(1);
                CountDownLatch optionsRequestStarted = new CountDownLatch(1);
                Future<?> accountMutation = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                    db.queryForObject("SELECT id FROM iam_account WHERE id=? FOR UPDATE", Long.class, teacherId);
                    db.update(mutations[mutationIndex], teacherId);
                    accountChangedButUncommitted.countDown();
                    try {
                        if (!allowAccountCommit.await(10, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("scope option account-state test did not release mutation transaction");
                        }
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(interrupted);
                    }
                    return null;
                }));
                assertTrue(accountChangedButUncommitted.await(5, TimeUnit.SECONDS));

                Future<org.springframework.test.web.servlet.MvcResult> options = executor.submit(() -> {
                    optionsRequestStarted.countDown();
                    return mvc.perform(get("/api/v1/scope/options").header("Authorization", "Bearer " + token))
                            .andReturn();
                });
                try {
                    assertTrue(optionsRequestStarted.await(5, TimeUnit.SECONDS));
                    assertThrows(TimeoutException.class, () -> options.get(1, TimeUnit.SECONDS),
                            "options must wait for account disable/delete after bearer authentication");
                } finally {
                    allowAccountCommit.countDown();
                }
                accountMutation.get(5, TimeUnit.SECONDS);
                var response = options.get(5, TimeUnit.SECONDS);
                assertEquals(401, response.getResponse().getStatus());
                new org.springframework.test.util.JsonPathExpectationsHelper("$.code")
                        .assertValue(response.getResponse().getContentAsString(), "UNAUTHORIZED");
            }
            assertEquals("ACTIVE", db.queryForObject("SELECT status FROM iam_account WHERE id=?", String.class, teacherId));
            assertEquals(1L, db.queryForObject("SELECT auth_version FROM iam_account WHERE id=?", Long.class, teacherId));
            assertTrue(db.queryForObject("SELECT deleted_at IS NOT NULL FROM iam_account WHERE id=?", Boolean.class, teacherId));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void studentScopeOptionsRejectBindingChangedWhileRequestWaitsForAccountLock() throws Exception {
        String studentToken = jwt.issue(new CurrentUser(studentAccountId, "test-student", "Test Student One", "STUDENT", 0, studentOneId));
        CountDownLatch bindingChangedButUncommitted = new CountDownLatch(1);
        CountDownLatch allowBindingCommit = new CountDownLatch(1);
        CountDownLatch optionsRequestStarted = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> unbind = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                db.queryForObject("SELECT id FROM iam_account WHERE id=? FOR UPDATE", Long.class, studentAccountId);
                db.update("UPDATE student_profile SET account_id=NULL WHERE id=?", studentOneId);
                db.update("UPDATE iam_account SET student_id=NULL,auth_version=auth_version+1 WHERE id=?", studentAccountId);
                bindingChangedButUncommitted.countDown();
                try {
                    if (!allowBindingCommit.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("student scope option test did not release binding transaction");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(interrupted);
                }
                return null;
            }));
            assertTrue(bindingChangedButUncommitted.await(5, TimeUnit.SECONDS));

            Future<org.springframework.test.web.servlet.MvcResult> options = executor.submit(() -> {
                optionsRequestStarted.countDown();
                return mvc.perform(get("/api/v1/scope/options").header("Authorization", "Bearer " + studentToken))
                        .andReturn();
            });
            assertTrue(optionsRequestStarted.await(5, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> options.get(1, TimeUnit.SECONDS),
                    "student options must wait for the account binding transaction");

            allowBindingCommit.countDown();
            unbind.get(5, TimeUnit.SECONDS);
            var response = options.get(5, TimeUnit.SECONDS);
            assertEquals(401, response.getResponse().getStatus());
            new org.springframework.test.util.JsonPathExpectationsHelper("$.code")
                    .assertValue(response.getResponse().getContentAsString(), "UNAUTHORIZED");
            assertNull(db.queryForObject("SELECT student_id FROM iam_account WHERE id=?", Long.class, studentAccountId));
            assertNull(db.queryForObject("SELECT account_id FROM student_profile WHERE id=?", Long.class, studentOneId));
        } finally {
            allowBindingCommit.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void concurrentScopeOptionsReadsShareTheAccountValidationLock() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "test-teacher", "TEACHER", 0, null));
        CountDownLatch sharedLockAcquired = new CountDownLatch(1);
        CountDownLatch allowLockRelease = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(3);
        try {
            Future<?> sharedLock = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                db.queryForObject("SELECT id FROM iam_account WHERE id=? FOR SHARE", Long.class, teacherId);
                sharedLockAcquired.countDown();
                try {
                    if (!allowLockRelease.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("concurrent option reads did not release the shared lock");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(interrupted);
                }
                return null;
            }));
            assertTrue(sharedLockAcquired.await(5, TimeUnit.SECONDS));

            Future<org.springframework.test.web.servlet.MvcResult> firstRead = executor.submit(() ->
                    mvc.perform(get("/api/v1/scope/options").header("Authorization", "Bearer " + teacherToken))
                            .andReturn());
            Future<org.springframework.test.web.servlet.MvcResult> secondRead = executor.submit(() ->
                    mvc.perform(get("/api/v1/scope/options").header("Authorization", "Bearer " + teacherToken))
                            .andReturn());

            var firstResponse = firstRead.get(3, TimeUnit.SECONDS);
            var secondResponse = secondRead.get(3, TimeUnit.SECONDS);
            assertEquals(200, firstResponse.getResponse().getStatus());
            assertEquals(200, secondResponse.getResponse().getStatus());
            new org.springframework.test.util.JsonPathExpectationsHelper("$.data.classes[0].id")
                    .assertValue(firstResponse.getResponse().getContentAsString(), Long.toString(classOneId));
            new org.springframework.test.util.JsonPathExpectationsHelper("$.data.courses[0].id")
                    .assertValue(firstResponse.getResponse().getContentAsString(), Long.toString(courseOneId));
            new org.springframework.test.util.JsonPathExpectationsHelper("$.data.classes[0].id")
                    .assertValue(secondResponse.getResponse().getContentAsString(), Long.toString(classOneId));
            new org.springframework.test.util.JsonPathExpectationsHelper("$.data.courses[0].id")
                    .assertValue(secondResponse.getResponse().getContentAsString(), Long.toString(courseOneId));
        } finally {
            allowLockRelease.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void teacherSingleGradeCreateRequiresBothClassAndCourseGrants() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        insertStudent("SCOPE-INTERSECTION-OUTSIDE-CLASS", "Scope Intersection Outside Class", classTwoId);
        db.update("UPDATE academic_class SET student_count=student_count+1 WHERE id=?", classTwoId);
        long outsideClassStudentId = db.queryForObject(
                "SELECT id FROM student_profile WHERE student_no='SCOPE-INTERSECTION-OUTSIDE-CLASS'", Long.class);
        int gradeCountBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summaryCountBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingCountBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int classOneCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId);
        int classTwoCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId);
        int deniedCreatesBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId);

        mvc.perform(post("/api/v1/grades").header("Authorization", "Bearer " + teacherToken)
                        .contentType("application/json").content("{\"studentId\":\"" + studentOneId
                                + "\",\"courseId\":\"" + courseTwoId + "\",\"termId\":\"" + termId
                                + "\",\"score\":\"88\",\"assessmentType\":\"EXAM\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        mvc.perform(post("/api/v1/grades").header("Authorization", "Bearer " + teacherToken)
                        .contentType("application/json").content("{\"studentId\":\"" + outsideClassStudentId
                                + "\",\"courseId\":\"" + courseOneId + "\",\"termId\":\"" + termId
                                + "\",\"score\":\"88\",\"assessmentType\":\"EXAM\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));

        assertEquals(gradeCountBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summaryCountBefore, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingCountBefore, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(classOneCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(classTwoCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId));
        assertEquals(deniedCreatesBefore + 2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'",
                Integer.class, teacherId));
    }

    @Test
    void httpGradeMutationRejectsStaleVersionAndBatchReportsFailingRow() throws Exception {
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"90"));
        var adminToken=jwt.issue(admin());
        long id=db.queryForObject("SELECT id FROM grade_record WHERE student_id=?",Long.class,studentOneId);
        int gradeRowsBeforeStaleMutations = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summaryRowsBeforeStaleMutations = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingRowsBeforeStaleMutations = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        mvc.perform(patch("/api/v1/grades/"+id).header("Authorization","Bearer "+adminToken).contentType("application/json").content("{\"version\":1,\"score\":\"70\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        mvc.perform(delete("/api/v1/grades/" + id).param("version", "1").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        assertEquals(0L, db.queryForObject("SELECT version FROM grade_record WHERE id=?", Long.class, id));
        assertEquals(new java.math.BigDecimal("90.00"), db.queryForObject("SELECT score_value FROM grade_record WHERE id=?", java.math.BigDecimal.class, id));
        assertEquals(gradeRowsBeforeStaleMutations, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summaryRowsBeforeStaleMutations, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingRowsBeforeStaleMutations, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' AND error_code='VERSION_CONFLICT'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='FAILURE' AND error_code='VERSION_CONFLICT'", Integer.class, adminId));
        var rows=List.of(grade(studentTwoId,courseOneId,"80"),grade(studentTwoId,courseTwoId,"101"));
        mvc.perform(post("/api/v1/grades/batch").header("Authorization","Bearer "+adminToken).contentType("application/json").content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(rows)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("第2条")));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM grade_record",Integer.class));
    }

    @Test
    void gradeGpaAspectAndCensusAspectAreActiveAndTransactional() {
        assertTrue(org.springframework.aop.support.AopUtils.isAopProxy(contextBean(GradeGpaCalculator.class)));
        assertEquals(new java.math.BigDecimal("4.0"),contextBean(GradeGpaCalculator.class).calculate(new java.math.BigDecimal("90")).gradePoint());
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"90"));
        domain.updateStudent(admin(),studentOneId,Map.of("classId",classTwoId));
        assertEquals(1,db.queryForObject("SELECT student_count FROM academic_class WHERE id=?",Integer.class,classOneId));
        assertEquals(1,db.queryForObject("SELECT student_count FROM academic_class WHERE id=?",Integer.class,classTwoId));
    }

    @Test
    void allTermRankingQueryKeepsTermPartitionsAndStableOrder() {
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"90"));
        db.update("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES('STAGE3-TEST-2','Stage 3 Test Term 2','2099-2100',2)");
        long secondTerm=db.queryForObject("SELECT id FROM academic_term WHERE code='STAGE3-TEST-2'",Long.class);
        var second=new java.util.HashMap<>(grade(studentOneId,courseTwoId,"80"));second.put("termId",Long.toString(secondTerm));
        domain.addGrade(admin(),second);
        var rows=domain.allTermRankings(admin(),classOneId);
        assertEquals(4,rows.size());
        assertEquals(Long.toString(termId),rows.get(0).get("term_id"));
        assertEquals(Long.toString(secondTerm),rows.get(2).get("term_id"));
        assertEquals(1,rows.get(0).get("competition_rank"));
        assertEquals(1,rows.get(2).get("competition_rank"));
    }

    @Test
    void allScopeSummaryAggregatesTermsRefreshesOnUpdateDeleteAndRebuild() {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "90"));
        db.update("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES('STAGE3-ALL-2','Stage 3 All Scope Term 2','2099-2100',2)");
        long secondTerm = db.queryForObject("SELECT id FROM academic_term WHERE code='STAGE3-ALL-2'", Long.class);
        var second = new java.util.HashMap<>(grade(studentOneId, courseTwoId, "70"));
        second.put("termId", Long.toString(secondTerm));
        domain.addGrade(admin(), second);

        assertEquals("ALL", db.queryForObject("SELECT scope_key FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", String.class, studentOneId));
        assertNull(db.queryForObject("SELECT term_id FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", Long.class, studentOneId));
        assertEquals(2, db.queryForObject("SELECT record_count FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", Integer.class, studentOneId));
        assertEquals(new java.math.BigDecimal("160.00"), db.queryForObject("SELECT total_score FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", java.math.BigDecimal.class, studentOneId));
        assertEquals(new java.math.BigDecimal("82.00"), db.queryForObject("SELECT weighted_average FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", java.math.BigDecimal.class, studentOneId));
        assertEquals(new java.math.BigDecimal("3.20"), db.queryForObject("SELECT gpa FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", java.math.BigDecimal.class, studentOneId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=? AND term_id=?", Integer.class, studentOneId, termId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=? AND term_id=?", Integer.class, studentOneId, secondTerm));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", Integer.class, studentTwoId));

        long secondGradeId = db.queryForObject("SELECT id FROM grade_record WHERE student_id=? AND term_id=?", Long.class, studentOneId, secondTerm);
        domain.updateGrade(admin(), secondGradeId, Map.of("version", 0, "score", "80"));
        assertEquals(new java.math.BigDecimal("170.00"), db.queryForObject("SELECT total_score FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", java.math.BigDecimal.class, studentOneId));
        assertEquals(new java.math.BigDecimal("3.60"), db.queryForObject("SELECT gpa FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", java.math.BigDecimal.class, studentOneId));

        db.update("UPDATE student_term_summary SET record_count=99,total_score=0,weight_sum=0,weighted_average=NULL,gpa=NULL,total_credits=0,passed_credits=0 WHERE student_id=? AND scope_key='ALL'", studentOneId);
        domain.rebuildDerivedData(admin());
        assertEquals(2, db.queryForObject("SELECT record_count FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", Integer.class, studentOneId));
        assertEquals(new java.math.BigDecimal("170.00"), db.queryForObject("SELECT total_score FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", java.math.BigDecimal.class, studentOneId));

        domain.deleteGrade(admin(), secondGradeId, 1);
        assertEquals(1, db.queryForObject("SELECT record_count FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", Integer.class, studentOneId));
        assertEquals(new java.math.BigDecimal("90.00"), db.queryForObject("SELECT total_score FROM student_term_summary WHERE student_id=? AND scope_key='ALL'", java.math.BigDecimal.class, studentOneId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=? AND term_id=?", Integer.class, studentOneId, secondTerm));
    }

    @Test
    void allScopeKeyIsReservedAndCannotBeCreatedAsAnAcademicTerm() {
        ApiException rejected = assertThrows(ApiException.class, () -> domain.create(admin(), "terms", Map.of(
                "code", "all", "name", "Invalid Reserved Term", "academicYear", "2099-2100", "termOrder", 3)));
        assertEquals("TERM_CODE_RESERVED", rejected.code());
        assertThrows(org.springframework.dao.DataAccessException.class, () ->
                db.update("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES('ALL','Direct ALL','2099-2100',3)"));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM academic_term WHERE UPPER(code)='ALL'", Integer.class));
    }

    @Test
    void gradeUpdateMoveAndDeleteRefreshOldAndNewScopes() {
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"90"));
        assertEquals("SUCCESS",db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        long gradeId=db.queryForObject("SELECT id FROM grade_record WHERE student_id=?",Long.class,studentOneId);
        db.update("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES('STAGE3-MOVE','Stage 3 Move Term','2099-2100',2)");
        long newTerm=db.queryForObject("SELECT id FROM academic_term WHERE code='STAGE3-MOVE'",Long.class);
        var change=new java.util.HashMap<String,Object>();change.put("version",0);change.put("studentId",Long.toString(studentTwoId));change.put("courseId",Long.toString(courseTwoId));change.put("termId",Long.toString(newTerm));change.put("score","75");
        domain.updateGrade(admin(),gradeId,change);
        assertEquals("SUCCESS",db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals(Long.toString(gradeId),db.queryForObject("SELECT target_id FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=? AND term_id=?",Integer.class,studentOneId,termId));
        assertEquals(1,db.queryForObject("SELECT record_count FROM student_term_summary WHERE student_id=? AND term_id=?",Integer.class,studentTwoId,newTerm));
        assertEquals(classOneId,db.queryForObject("SELECT class_id FROM class_term_ranking WHERE student_id=? AND term_id=?",Long.class,studentTwoId,newTerm));
        domain.deleteGrade(admin(),gradeId,1);
        assertEquals("SUCCESS",db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals(Long.toString(gradeId),db.queryForObject("SELECT target_id FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM grade_record",Integer.class));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM student_term_summary",Integer.class));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM class_term_ranking",Integer.class));
    }

    @Test
    void emptyAndZeroCreditScopesKeepNullAveragesDistinctFromZeroScore() {
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"0"));
        var empty=domain.studentGradeDetail(admin(),studentTwoId,termId,null);
        @SuppressWarnings("unchecked") var emptySummaries=(List<Map<String,Object>>)empty.get("summaries");
        assertEquals(0,emptySummaries.getFirst().get("recordCount"));
        assertEquals(null,emptySummaries.getFirst().get("weightedAverage"));
        assertEquals(new java.math.BigDecimal("0.00"),db.queryForObject("SELECT weighted_average FROM student_term_summary WHERE student_id=? AND term_id=?",java.math.BigDecimal.class,studentOneId,termId));
    }

    @Test
    void studentLifecycleHttpRoutesTransferBindUnbindAndDelete() throws Exception {
        domain.addStudentsBatch(admin(),List.of(student("TEST-LIFECYCLE",classOneId)));
        long profile=db.queryForObject("SELECT id FROM student_profile WHERE student_no='TEST-LIFECYCLE'",Long.class);
        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES('test-lifecycle','test-lifecycle','not-used','Test Lifecycle','STUDENT')");
        long account=db.queryForObject("SELECT id FROM iam_account WHERE business_no='test-lifecycle'",Long.class);
        var adminToken=jwt.issue(admin());
        var teacherToken=jwt.issue(new CurrentUser(teacherId,"test-teacher","Teacher","TEACHER",0,null));
        var counselorToken=jwt.issue(new CurrentUser(counselorId,"test-counselor","Counselor","COUNSELOR",0,null));
        var studentToken=jwt.issue(new CurrentUser(studentAccountId,"test-student","Student","STUDENT",0,studentOneId));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/admin/students/"+profile)
                        .header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/admin/students/"+profile)
                        .header("Authorization","Bearer "+counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/admin/students/"+profile)
                        .header("Authorization","Bearer "+studentToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=?", Integer.class, profile));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='STUDENT_DELETE'", Integer.class));
        mvc.perform(patch("/api/v1/admin/students/"+profile).header("Authorization","Bearer "+adminToken).contentType("application/json").content("{\"classId\":\""+classTwoId+"\"}"))
                .andExpect(status().isOk());
        assertEquals("SUCCESS", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='STUDENT_UPDATE' AND target_id=? ORDER BY id DESC LIMIT 1",String.class,adminId,Long.toString(profile)));
        assertEquals(1,db.queryForObject("SELECT student_count FROM academic_class WHERE id=?",Integer.class,classTwoId));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/admin/students/"+profile+"/account").header("Authorization","Bearer "+adminToken).contentType("application/json").content("{\"accountId\":\""+account+"\"}"))
                .andExpect(status().isOk());
        assertEquals("SUCCESS", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='STUDENT_ACCOUNT_BINDING' AND target_id=? ORDER BY id DESC LIMIT 1",String.class,adminId,Long.toString(profile)));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/admin/students/"+profile).header("Authorization","Bearer "+adminToken))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STUDENT_ACCOUNT_BOUND"));
        assertEquals("STUDENT_ACCOUNT_BOUND", db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='STUDENT_DELETE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/admin/students/"+profile+"/account").header("Authorization","Bearer "+adminToken).contentType("application/json").content("{\"accountId\":null}"))
                .andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/admin/students/"+profile).header("Authorization","Bearer "+adminToken))
                .andExpect(status().isOk());
        assertEquals("SUCCESS", db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='STUDENT_DELETE' AND outcome='SUCCESS' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=?", Integer.class, profile));
        assertEquals(db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE class_id=?", Integer.class, classOneId),
                db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE class_id=?", Integer.class, classTwoId),
                db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId));
    }

    @Test
    void studentDeleteHttpRouteProtectsProfileReferencedByGrades() throws Exception {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "90"));
        String adminToken = jwt.issue(admin());

        mvc.perform(delete("/api/v1/admin/students/" + studentOneId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDENT_HAS_GRADES"));

        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=?", Integer.class, studentOneId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=?", Integer.class, studentOneId));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM student_term_summary WHERE student_id=?", Integer.class, studentOneId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking WHERE student_id=?", Integer.class, studentOneId));
        assertEquals("FAILURE", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='STUDENT_DELETE' AND target_id=? ORDER BY id DESC LIMIT 1",
                String.class, adminId, Long.toString(studentOneId)));
        assertEquals("STUDENT_HAS_GRADES", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='STUDENT_DELETE' AND target_id=? ORDER BY id DESC LIMIT 1",
                String.class, adminId, Long.toString(studentOneId)));
    }

    @Test
    void httpRoutesEnforceRoleAndExposeFilteredPageEnvelope() throws Exception {
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"90"));
        var teacher=new CurrentUser(teacherId,"test-teacher","Teacher","TEACHER",0,null);
        var adminToken=jwt.issue(admin());var teacherToken=jwt.issue(teacher);

        mvc.perform(get("/api/v1/grades").header("Authorization","Bearer "+adminToken).param("page","1").param("pageSize","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.page").value(1)).andExpect(jsonPath("$.data.total").value(1)).andExpect(jsonPath("$.data.items.length()").value(1));
        mvc.perform(get("/api/v1/admin/audit-events").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/grades").header("Authorization","Bearer "+adminToken).param("pageSize","101"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/admin/students").header("Authorization","Bearer "+teacherToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminStudentDirectoryHttpFiltersPaginatesAndDoesNotMutate() throws Exception {
        insertStudent("TEST-STUDENT-CLASS2", "Test Student Class Two", classTwoId);
        long classTwoStudentId = db.queryForObject(
                "SELECT id FROM student_profile WHERE student_no='TEST-STUDENT-CLASS2'", Long.class);
        String adminToken = jwt.issue(admin());
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        String counselorToken = jwt.issue(new CurrentUser(counselorId, "test-counselor", "Counselor", "COUNSELOR", 0, null));
        String studentToken = jwt.issue(new CurrentUser(studentAccountId, "test-student", "Student", "STUDENT", 0, studentOneId));
        int studentRowsBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int classOneCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId);
        int classTwoCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId);
        int auditRowsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);

        mvc.perform(get("/api/v1/admin/students").header("Authorization", "Bearer " + adminToken)
                        .param("keyword", "TEST-STUDENT").param("page", "1").param("pageSize", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.page").value(1)).andExpect(jsonPath("$.data.pageSize").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].student_no").value("TEST-STUDENT-1"));
        mvc.perform(get("/api/v1/admin/students").header("Authorization", "Bearer " + adminToken)
                        .param("keyword", "Test Student Two"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(studentTwoId)));
        mvc.perform(get("/api/v1/admin/students").header("Authorization", "Bearer " + adminToken)
                        .param("classId", Long.toString(classTwoId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(classTwoStudentId)));
        mvc.perform(get("/api/v1/admin/students").header("Authorization", "Bearer " + adminToken)
                        .param("classId", Long.toString(classTwoId + 99_999)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
        mvc.perform(get("/api/v1/admin/students").header("Authorization", "Bearer " + adminToken)
                        .param("pageSize", "101"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mvc.perform(get("/api/v1/admin/students").header("Authorization", "Bearer " + adminToken)
                        .param("classId", "not-a-long"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/v1/admin/students").header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/v1/admin/students").header("Authorization", "Bearer " + counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/v1/admin/students").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        String deniedCreatePayload = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                student("DENIED-SINGLE-STUDENT-CREATE", classOneId));
        for (String nonAdminToken : List.of(teacherToken, counselorToken, studentToken)) {
            mvc.perform(post("/api/v1/admin/students").header("Authorization", "Bearer " + nonAdminToken)
                            .contentType("application/json").content(deniedCreatePayload))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        assertEquals(studentRowsBefore, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no='DENIED-SINGLE-STUDENT-CREATE'", Integer.class));
        assertEquals(classOneCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(classTwoCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId));
        assertEquals(auditRowsBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
    }

    @Test
    void adminStudentGradeDetailReturnsNotFoundForMissingProfileWithoutMutation() throws Exception {
        String adminToken = jwt.issue(admin());
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        String counselorToken = jwt.issue(new CurrentUser(counselorId, "test-counselor", "Counselor", "COUNSELOR", 0, null));
        db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES('Detail Privacy Unassigned Class',2097,?)", departmentId);
        long unassignedClassId = db.queryForObject("SELECT id FROM academic_class WHERE name='Detail Privacy Unassigned Class'", Long.class);
        insertStudent("TEST-DETAIL-PRIVACY-OUTSIDE", "Detail Privacy Outside", classTwoId);
        long classBStudentId = db.queryForObject("SELECT id FROM student_profile WHERE student_no='TEST-DETAIL-PRIVACY-OUTSIDE'", Long.class);
        insertStudent("TEST-DETAIL-PRIVACY-UNASSIGNED", "Detail Privacy Unassigned", unassignedClassId);
        long outOfScopeStudentId = db.queryForObject("SELECT id FROM student_profile WHERE student_no='TEST-DETAIL-PRIVACY-UNASSIGNED'", Long.class);
        long missingStudentId = studentOneId + 999_999;
        int gradesBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summariesBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingsBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int auditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);

        mvc.perform(get("/api/v1/students/{id}/grade-summary", missingStudentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(get("/api/v1/students/{id}/grade-summary", missingStudentId)
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"));
        String missingTargetMessage = mvc.perform(get("/api/v1/students/{id}/grade-summary", missingStudentId)
                        .header("Authorization", "Bearer " + counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/v1/students/{id}/grade-summary", classBStudentId)
                        .header("Authorization", "Bearer " + counselorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()").value(0));
        String outOfScopeMessage = mvc.perform(get("/api/v1/students/{id}/grade-summary", outOfScopeStudentId)
                        .header("Authorization", "Bearer " + counselorToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SCOPE_DENIED"))
                .andReturn().getResponse().getContentAsString();
        assertEquals(com.jayway.jsonpath.JsonPath.parse(outOfScopeMessage).read("$.message", String.class),
                com.jayway.jsonpath.JsonPath.parse(missingTargetMessage).read("$.message", String.class));

        assertEquals(gradesBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBefore, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingsBefore, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(auditsBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
    }

    @Test
    void teacherHttpListOnlyIncludesGrantedCourseAndPageTotalIsScoped() throws Exception {
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"90"));
        domain.addGrade(admin(),grade(studentTwoId,courseTwoId,"80"));
        var token=jwt.issue(new CurrentUser(teacherId,"test-teacher","Teacher","TEACHER",0,null));
        mvc.perform(get("/api/v1/grades").header("Authorization","Bearer "+token).param("page","1").param("pageSize","10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1)).andExpect(jsonPath("$.data.items[0].course_id").value(Long.toString(courseOneId)));
        int gradeCountBeforeFilters = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int auditCountBeforeFilters = db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class);
        mvc.perform(get("/api/v1/grades").header("Authorization", "Bearer " + token)
                        .param("classId", Long.toString(classOneId)).param("courseId", Long.toString(courseOneId))
                        .param("scoreMin", "85").param("keyword", "Test Student One"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].student_id").value(Long.toString(studentOneId)))
                .andExpect(jsonPath("$.data.items[0].course_id").value(Long.toString(courseOneId)))
                .andExpect(jsonPath("$.data.items[0].score_value").value(90.0));
        mvc.perform(get("/api/v1/grades").header("Authorization", "Bearer " + token)
                        .param("classId", Long.toString(classOneId)).param("courseId", Long.toString(courseTwoId))
                        .param("scoreMin", "0").param("keyword", "Test Student One"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
        assertEquals(gradeCountBeforeFilters, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(auditCountBeforeFilters, db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
    }

    @Test
    void studentNumberRenameInvalidatesPriorCredentialAndKeepsNewLoginAlias() {
        assertTrue(identity.isCredentialCurrent(studentAccountId,0,"no-revocation-row"));
        identity.authenticate("TEST-STUDENT-1","Stage3Pass!234");
        domain.updateStudent(admin(),studentOneId,Map.of("studentNo","TEST-STUDENT-1-RENAMED","fullName","Renamed Student"));
        assertEquals(false,identity.isCredentialCurrent(studentAccountId,0,"no-revocation-row"));
        assertEquals("STUDENT",identity.authenticate("TEST-STUDENT-1-RENAMED","Stage3Pass!234").role());
    }

    @Test
    void derivedDataRebuildRepairsClassCensusFromStudentFacts(){
        db.update("UPDATE academic_class SET student_count=99 WHERE id=?",classOneId);
        domain.rebuildDerivedData(admin());
        assertEquals(2,db.queryForObject("SELECT student_count FROM academic_class WHERE id=?",Integer.class,classOneId));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='DERIVED_DATA_REBUILD' AND outcome='SUCCESS'",Integer.class));
    }

    @Test
    void derivedDataRebuildFailureRollsBackExistingProjectionsOverHttp() throws Exception {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "87"));
        db.update("UPDATE academic_class SET student_count=99 WHERE id=?", classOneId);
        List<Map<String, Object>> summariesBefore = db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        List<Map<String, Object>> rankingsBefore = db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        int gradeCountBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int successBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='SUCCESS'", Integer.class, adminId);
        int failureBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='FAILURE'", Integer.class, adminId);
        db.execute("CREATE TRIGGER stage3_fail_rebuild_summary BEFORE INSERT ON student_term_summary FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected rebuild summary failure'");
        try {
            mvc.perform(post("/api/v1/admin/derived-data/rebuild").header("Authorization", "Bearer " + jwt.issue(admin())))
                    .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_rebuild_summary");
        }

        assertEquals(gradeCountBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBefore, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(99, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(successBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='SUCCESS'", Integer.class, adminId));
        assertEquals(failureBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='FAILURE'", Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void derivedDataRebuildRankingFailureRollsBackExistingProjectionsOverHttp() throws Exception {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "90"));
        db.update("UPDATE academic_class SET student_count=99 WHERE id=?", classOneId);
        List<Map<String, Object>> summariesBefore = db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        List<Map<String, Object>> rankingsBefore = db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        int successBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='SUCCESS'",
                Integer.class, adminId);
        int failureBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='FAILURE'",
                Integer.class, adminId);
        db.execute("CREATE TRIGGER stage3_fail_rebuild_ranking BEFORE INSERT ON class_term_ranking FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected rebuild ranking failure'");
        try {
            mvc.perform(post("/api/v1/admin/derived-data/rebuild").header("Authorization", "Bearer " + jwt.issue(admin())))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_rebuild_ranking");
        }
        assertEquals(summariesBefore, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(99, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(successBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='SUCCESS'",
                Integer.class, adminId));
        assertEquals(failureBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='FAILURE'",
                Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void derivedDataRebuildCensusFailureRollsBackExistingProjectionsOverHttp() throws Exception {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "90"));
        db.update("UPDATE academic_class SET student_count=99 WHERE id=?", classOneId);
        List<Map<String, Object>> summariesBefore = db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        List<Map<String, Object>> rankingsBefore = db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        int successBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='SUCCESS'",
                Integer.class, adminId);
        int failureBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='FAILURE'",
                Integer.class, adminId);
        db.execute("CREATE TRIGGER stage3_fail_rebuild_census BEFORE UPDATE ON academic_class FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected rebuild census failure'");
        try {
            mvc.perform(post("/api/v1/admin/derived-data/rebuild").header("Authorization", "Bearer " + jwt.issue(admin())))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_rebuild_census");
        }
        assertEquals(summariesBefore, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(99, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(successBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='SUCCESS'",
                Integer.class, adminId));
        assertEquals(failureBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='FAILURE'",
                Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='DERIVED_DATA_REBUILD' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void optimisticVersionConflictLeavesGradeAndProjectionsUntouched() {
        domain.addGrade(admin(),grade(studentOneId,courseOneId,"90"));
        long id=db.queryForObject("SELECT id FROM grade_record WHERE student_id=?",Long.class,studentOneId);
        var error=assertThrows(ApiException.class,()->domain.updateGrade(admin(),id,Map.of("version",1,"score","70")));
        assertEquals("VERSION_CONFLICT",error.code());
        assertEquals("VERSION_CONFLICT",db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals(90,db.queryForObject("SELECT score_value FROM grade_record WHERE id=?",java.math.BigDecimal.class,id).intValue());
        assertEquals(90,db.queryForObject("SELECT weighted_average FROM student_term_summary WHERE student_id=? AND term_id=?",java.math.BigDecimal.class,studentOneId,termId).intValue());
    }

    @Test
    void studentBatchIsAtomicAndRecountsEachAffectedClass() {
        var one=student("TEST-BATCH-1",classOneId);
        var invalid=student("TEST-BATCH-2",classTwoId);
        invalid.put("departmentId",Long.toString(departmentId+1000));

        assertThrows(ApiException.class,()->domain.addStudentsBatch(admin(),List.of(one,invalid)));
        assertEquals("FAILURE",db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals("CLASS_DEPARTMENT_MISMATCH",db.queryForObject("SELECT error_code FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM student_profile",Integer.class));

        domain.addStudentsBatch(admin(),List.of(one,student("TEST-BATCH-3",classTwoId)));
        assertEquals("SUCCESS",db.queryForObject("SELECT outcome FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='SUCCESS' ORDER BY id DESC LIMIT 1",String.class,adminId));
        assertEquals(3,db.queryForObject("SELECT student_count FROM academic_class WHERE id=?",Integer.class,classOneId));
        assertEquals(1,db.queryForObject("SELECT student_count FROM academic_class WHERE id=?",Integer.class,classTwoId));
    }

    @Test
    void adminStudentBatchHttpIsAtomicAndSynchronizesClassCensus() throws Exception {
        String adminToken = jwt.issue(admin());
        int studentsBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int classOneCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId);
        int classTwoCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId);
        int auditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE'", Integer.class, adminId);

        var firstValid = student("HTTP-BATCH-ROLLBACK-1", classOneId);
        var secondInvalid = student("HTTP-BATCH-ROLLBACK-2", classTwoId);
        secondInvalid.put("departmentId", Long.toString(departmentId + 99_999));
        String invalidBatch = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(firstValid, secondInvalid));
        mvc.perform(post("/api/v1/admin/students/batch").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(invalidBatch))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CLASS_DEPARTMENT_MISMATCH"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("第2条")));

        assertEquals(studentsBefore, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no LIKE 'HTTP-BATCH-ROLLBACK-%'", Integer.class));
        assertEquals(classOneCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(classTwoCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId));
        assertEquals(auditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE'", Integer.class, adminId));
        assertEquals("FAILURE", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
        assertEquals("CLASS_DEPARTMENT_MISMATCH", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));

        mvc.perform(post("/api/v1/admin/students/batch").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content("[]"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMPTY_BATCH"));
        String duplicateBatch = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(
                student("HTTP-BATCH-DUPLICATE", classOneId), student("HTTP-BATCH-DUPLICATE", classOneId)));
        mvc.perform(post("/api/v1/admin/students/batch").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(duplicateBatch))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STUDENT_NUMBER_EXISTS"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("第2条")));
        String existingNumberBatch = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(
                student("TEST-STUDENT-1", classOneId)));
        mvc.perform(post("/api/v1/admin/students/batch").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(existingNumberBatch))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STUDENT_NUMBER_EXISTS"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("第1条")));
        var oversizedBatchRow = student("HTTP-BATCH-OVERSIZED", classOneId);
        String oversizedBatch = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                java.util.Collections.nCopies(1001, oversizedBatchRow));
        mvc.perform(post("/api/v1/admin/students/batch").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(oversizedBatch))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BATCH_TOO_LARGE"));

        assertEquals(studentsBefore, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(classOneCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(classTwoCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId));
        assertEquals(auditsBefore + 5, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE'", Integer.class, adminId));
        assertEquals(2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='FAILURE' AND error_code='STUDENT_NUMBER_EXISTS'",
                Integer.class, adminId));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='FAILURE' AND error_code='EMPTY_BATCH'",
                Integer.class, adminId));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='FAILURE' AND error_code='BATCH_TOO_LARGE'",
                Integer.class, adminId));

        var firstCommitStudent = student("HTTP-BATCH-COMMIT-1", classOneId);
        var secondCommitStudent = student("HTTP-BATCH-COMMIT-2", classTwoId);
        String validBatch = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(firstCommitStudent, secondCommitStudent));
        mvc.perform(post("/api/v1/admin/students/batch").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(validBatch))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.created").value(2));

        assertEquals(studentsBefore + 2, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(classOneCountBefore + 1, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(classTwoCountBefore + 1, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId));
        assertEquals(6, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE'", Integer.class, adminId) - auditsBefore);
        assertEquals("SUCCESS", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
        assertNull(db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void adminSingleStudentCreateRejectsDepartmentMismatchAndDuplicateNumberWithoutMutation() throws Exception {
        String adminToken = jwt.issue(admin());
        int studentsBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int classOneCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId);
        int classTwoCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId);
        int auditBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId);

        var mismatchedDepartment = student("HTTP-SINGLE-MISMATCH", classOneId);
        mismatchedDepartment.put("departmentId", Long.toString(departmentId + 99_999));
        String mismatchPayload = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(mismatchedDepartment);
        mvc.perform(post("/api/v1/admin/students").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(mismatchPayload))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CLASS_DEPARTMENT_MISMATCH"));

        String duplicatePayload = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(student("TEST-STUDENT-1", classOneId));
        mvc.perform(post("/api/v1/admin/students").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(duplicatePayload))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STUDENT_NUMBER_EXISTS"));

        assertEquals(studentsBefore, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no='HTTP-SINGLE-MISMATCH'", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no='TEST-STUDENT-1'", Integer.class));
        assertEquals(classOneCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(classTwoCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId));
        assertEquals(auditBefore + 2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='CLASS_DEPARTMENT_MISMATCH'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='STUDENT_NUMBER_EXISTS'", Integer.class, adminId));
    }

    @Test
    void censusFailureRollsBackAdminStudentBatchOverHttp() throws Exception {
        String adminToken = jwt.issue(admin());
        int studentsBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int classOneCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId);
        int classTwoCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId);
        int successBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='SUCCESS'", Integer.class, adminId);
        int failureBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='FAILURE'", Integer.class, adminId);
        db.execute("CREATE TRIGGER stage3_fail_student_census BEFORE UPDATE ON academic_class FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected census failure'");
        try {
            mvc.perform(post("/api/v1/admin/students/batch").header("Authorization", "Bearer " + adminToken)
                            .contentType("application/json").content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(
                                    student("HTTP-CENSUS-ROLLBACK-1", classOneId), student("HTTP-CENSUS-ROLLBACK-2", classTwoId)))))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_student_census");
        }
        assertEquals(studentsBefore, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no LIKE 'HTTP-CENSUS-ROLLBACK-%'", Integer.class));
        assertEquals(classOneCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(classTwoCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classTwoId));
        assertEquals(successBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='SUCCESS'", Integer.class, adminId));
        assertEquals(failureBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='FAILURE'", Integer.class, adminId));
    }

    @Test
    void censusFailureRollsBackAdminSingleStudentCreateOverHttp() throws Exception {
        String adminToken = jwt.issue(admin());
        int studentsBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int classOneCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId);
        int successBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='SUCCESS'", Integer.class, adminId);
        int failureBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE'", Integer.class, adminId);
        String studentNo = "HTTP-SINGLE-CENSUS-ROLLBACK";
        db.execute("CREATE TRIGGER stage3_fail_single_student_census BEFORE UPDATE ON academic_class FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected single-create census failure'");
        try {
            mvc.perform(post("/api/v1/admin/students").header("Authorization", "Bearer " + adminToken)
                            .contentType("application/json")
                            .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(student(studentNo, classOneId))))
                    .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_single_student_census");
        }
        assertEquals(studentsBefore, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no=?", Integer.class, studentNo));
        assertEquals(classOneCountBefore, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(successBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='SUCCESS'", Integer.class, adminId));
        assertEquals(failureBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE'", Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void summaryFailureRollsBackAdminSingleGradeCreateOverHttp() throws Exception {
        String adminToken = jwt.issue(admin());
        int gradeCountBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int summaryCountBefore = db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class);
        int rankingCountBefore = db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class);
        int successBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='SUCCESS'", Integer.class, adminId);
        int failureBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE'", Integer.class, adminId);
        db.execute("CREATE TRIGGER stage3_fail_single_grade_summary BEFORE INSERT ON student_term_summary FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected single-grade summary failure'");
        try {
            mvc.perform(post("/api/v1/grades").header("Authorization", "Bearer " + adminToken)
                            .contentType("application/json")
                            .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                                    grade(studentOneId, courseOneId, "89"))))
                    .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_single_grade_summary");
        }
        assertEquals(gradeCountBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?", Integer.class, studentOneId, courseOneId, termId));
        assertEquals(summaryCountBefore, db.queryForObject("SELECT COUNT(*) FROM student_term_summary", Integer.class));
        assertEquals(rankingCountBefore, db.queryForObject("SELECT COUNT(*) FROM class_term_ranking", Integer.class));
        assertEquals(successBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='SUCCESS'", Integer.class, adminId));
        assertEquals(failureBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE'", Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void rankingFailureRollsBackAdminSingleGradeCreateOverHttp() throws Exception {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "90"));
        String adminToken = jwt.issue(admin());
        List<Map<String, Object>> summariesBefore = db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        List<Map<String, Object>> rankingsBefore = db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        int gradeCountBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int successBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='SUCCESS'",
                Integer.class, adminId);
        int failureBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE'",
                Integer.class, adminId);
        db.execute("CREATE TRIGGER stage3_fail_single_grade_ranking BEFORE INSERT ON class_term_ranking FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected single-grade ranking failure'");
        try {
            mvc.perform(post("/api/v1/grades").header("Authorization", "Bearer " + adminToken)
                            .contentType("application/json")
                            .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                                    grade(studentTwoId, courseOneId, "80"))))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_single_grade_ranking");
        }
        assertEquals(gradeCountBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(0, db.queryForObject(
                "SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",
                Integer.class, studentTwoId, courseOneId, termId));
        assertEquals(summariesBefore, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(successBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='SUCCESS'",
                Integer.class, adminId));
        assertEquals(failureBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE'",
                Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void rankingFailureRollsBackAdminGradeBatchOverHttp() throws Exception {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "90"));
        String adminToken = jwt.issue(admin());
        List<Map<String, Object>> summariesBefore = db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        List<Map<String, Object>> rankingsBefore = db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        int gradeCountBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int successBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='SUCCESS'",
                Integer.class, adminId);
        int failureBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE'",
                Integer.class, adminId);
        String batch = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(
                grade(studentTwoId, courseOneId, "80"), grade(studentOneId, courseTwoId, "70")));
        db.execute("CREATE TRIGGER stage3_fail_grade_batch_ranking BEFORE INSERT ON class_term_ranking FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected grade-batch ranking failure'");
        try {
            mvc.perform(post("/api/v1/grades/batch").header("Authorization", "Bearer " + adminToken)
                            .contentType("application/json").content(batch))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_grade_batch_ranking");
        }
        assertEquals(gradeCountBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(0, db.queryForObject(
                "SELECT COUNT(*) FROM grade_record WHERE term_id=? AND ((student_id=? AND course_id=?) OR (student_id=? AND course_id=?))",
                Integer.class, termId, studentTwoId, courseOneId, studentOneId, courseTwoId));
        assertEquals(summariesBefore, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(successBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='SUCCESS'",
                Integer.class, adminId));
        assertEquals(failureBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE'",
                Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void summaryFailureRollsBackAdminGradeBatchOverHttp() throws Exception {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "90"));
        String adminToken = jwt.issue(admin());
        List<Map<String, Object>> summariesBefore = db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        List<Map<String, Object>> rankingsBefore = db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        int gradeCountBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int successBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='SUCCESS'",
                Integer.class, adminId);
        int failureBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE'",
                Integer.class, adminId);
        String batch = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(
                grade(studentTwoId, courseOneId, "80"), grade(studentOneId, courseTwoId, "70")));
        db.execute("CREATE TRIGGER stage3_fail_grade_batch_summary BEFORE INSERT ON student_term_summary FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected grade-batch summary failure'");
        try {
            mvc.perform(post("/api/v1/grades/batch").header("Authorization", "Bearer " + adminToken)
                            .contentType("application/json").content(batch))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_grade_batch_summary");
        }
        assertEquals(gradeCountBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(0, db.queryForObject(
                "SELECT COUNT(*) FROM grade_record WHERE term_id=? AND ((student_id=? AND course_id=?) OR (student_id=? AND course_id=?))",
                Integer.class, termId, studentTwoId, courseOneId, studentOneId, courseTwoId));
        assertEquals(summariesBefore, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(successBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='SUCCESS'",
                Integer.class, adminId));
        assertEquals(failureBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE'",
                Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void rankingFailureRollsBackAdminGradeUpdateAndDeleteOverHttp() throws Exception {
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "90"));
        domain.addGrade(admin(), grade(studentTwoId, courseOneId, "80"));
        long gradeId = db.queryForObject(
                "SELECT id FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",
                Long.class, studentOneId, courseOneId, termId);
        String adminToken = jwt.issue(admin());
        List<Map<String, Object>> summariesBefore = db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        List<Map<String, Object>> rankingsBefore = db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        int gradeCountBefore = db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class);
        int updateSuccessBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='SUCCESS'",
                Integer.class, adminId);
        int updateFailureBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE'",
                Integer.class, adminId);
        db.execute("CREATE TRIGGER stage3_fail_grade_update_ranking BEFORE INSERT ON class_term_ranking FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected grade-update ranking failure'");
        try {
            mvc.perform(patch("/api/v1/grades/" + gradeId).header("Authorization", "Bearer " + adminToken)
                            .contentType("application/json").content("{\"version\":0,\"score\":\"91\"}"))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_grade_update_ranking");
        }
        assertEquals(90, db.queryForObject("SELECT score_value FROM grade_record WHERE id=?", java.math.BigDecimal.class, gradeId).intValue());
        assertEquals(0, db.queryForObject("SELECT version FROM grade_record WHERE id=?", Integer.class, gradeId));
        assertEquals(gradeCountBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBefore, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(updateSuccessBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='SUCCESS'",
                Integer.class, adminId));
        assertEquals(updateFailureBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE'",
                Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));

        int deleteSuccessBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='SUCCESS'",
                Integer.class, adminId);
        int deleteFailureBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='FAILURE'",
                Integer.class, adminId);
        db.execute("CREATE TRIGGER stage3_fail_grade_delete_ranking BEFORE INSERT ON class_term_ranking FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected grade-delete ranking failure'");
        try {
            mvc.perform(delete("/api/v1/grades/" + gradeId).param("version", "0")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_grade_delete_ranking");
        }
        assertEquals(90, db.queryForObject("SELECT score_value FROM grade_record WHERE id=?", java.math.BigDecimal.class, gradeId).intValue());
        assertEquals(0, db.queryForObject("SELECT version FROM grade_record WHERE id=?", Integer.class, gradeId));
        assertEquals(gradeCountBefore, db.queryForObject("SELECT COUNT(*) FROM grade_record", Integer.class));
        assertEquals(summariesBefore, db.queryForList(
                "SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList(
                "SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(deleteSuccessBefore, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='SUCCESS'",
                Integer.class, adminId));
        assertEquals(deleteFailureBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='FAILURE'",
                Integer.class, adminId));
        assertEquals("OPERATION_FAILED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test
    void concurrentAdminStudentBatchCreatesSameNumberOnceAndAuditsLoser() throws Exception {
        String adminToken = jwt.issue(admin());
        String studentNo = "HTTP-BATCH-CONCURRENT";
        var row = student(studentNo, classOneId);
        String payload = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(row));
        int studentsBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int classCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId);
        int successBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='SUCCESS'",
                Integer.class, adminId);
        int duplicateFailuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='FAILURE' AND error_code='STUDENT_NUMBER_EXISTS'",
                Integer.class, adminId);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);

        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> submitStudentBatchAtBarrier(adminToken, payload, ready, start));
            var second = pool.submit(() -> submitStudentBatchAtBarrier(adminToken, payload, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var firstResponse = first.get(15, TimeUnit.SECONDS).getResponse();
            var secondResponse = second.get(15, TimeUnit.SECONDS).getResponse();
            List<Integer> statuses = List.of(firstResponse.getStatus(), secondResponse.getStatus());
            List<String> bodies = List.of(firstResponse.getContentAsString(), secondResponse.getContentAsString());
            assertEquals(1, statuses.stream().filter(status -> status == 200).count(), bodies.toString());
            assertEquals(1, statuses.stream().filter(status -> status == 409).count(), bodies.toString());
            assertEquals(1, bodies.stream().filter(body -> body.contains("STUDENT_NUMBER_EXISTS")).count(), bodies.toString());
            assertTrue(bodies.stream().filter(body -> body.contains("STUDENT_NUMBER_EXISTS"))
                    .anyMatch(body -> body.contains("第1条")), bodies.toString());
        }

        assertEquals(studentsBefore + 1, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no=?", Integer.class, studentNo));
        assertEquals(classCountBefore + 1, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no LIKE 'HTTP-BATCH-CONCURRENT-%' AND student_no<>?", Integer.class, studentNo));
        assertEquals(successBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='SUCCESS'",
                Integer.class, adminId));
        assertEquals(duplicateFailuresBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='FAILURE' AND error_code='STUDENT_NUMBER_EXISTS'",
                Integer.class, adminId));
    }

    @Test
    void concurrentPartiallyOverlappingStudentBatchesRemainAtomic() throws Exception {
        String adminToken = jwt.issue(admin());
        String sharedNumber = "HTTP-BATCH-OVERLAP-SHARED";
        String firstOnlyNumber = "HTTP-BATCH-OVERLAP-FIRST";
        String secondOnlyNumber = "HTTP-BATCH-OVERLAP-SECOND";
        String firstPayload = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(
                student(sharedNumber, classOneId), student(firstOnlyNumber, classOneId)));
        String secondPayload = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(
                student(secondOnlyNumber, classOneId), student(sharedNumber, classOneId)));
        int studentsBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int classCountBefore = db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE id=?", Integer.class, classOneId);
        db.update("UPDATE academic_class SET student_count=(SELECT COUNT(*) FROM student_profile WHERE class_id=?) WHERE id=?", classOneId, classOneId);
        classCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId);
        int successBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='SUCCESS'", Integer.class, adminId);
        int conflictBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='FAILURE' AND error_code='STUDENT_NUMBER_EXISTS'", Integer.class, adminId);
        db.execute("CREATE TRIGGER stage3_pause_overlap_batch_census BEFORE UPDATE ON academic_class FOR EACH ROW "
                + "BEGIN IF OLD.id=" + classOneId + " THEN DO SLEEP(1); END IF; END");
        try {
            var ready = new CountDownLatch(2);
            var start = new CountDownLatch(1);
            org.springframework.test.web.servlet.MvcResult firstResponse;
            org.springframework.test.web.servlet.MvcResult secondResponse;
            try (var pool = Executors.newFixedThreadPool(2)) {
                var first = pool.submit(() -> submitStudentBatchAtBarrier(adminToken, firstPayload, ready, start));
                var second = pool.submit(() -> submitStudentBatchAtBarrier(adminToken, secondPayload, ready, start));
                assertTrue(ready.await(5, TimeUnit.SECONDS));
                start.countDown();
                firstResponse = first.get(15, TimeUnit.SECONDS);
                secondResponse = second.get(15, TimeUnit.SECONDS);
            }
            List<Integer> statuses = List.of(firstResponse.getResponse().getStatus(), secondResponse.getResponse().getStatus()).stream().sorted().toList();
            List<String> bodies = List.of(firstResponse.getResponse().getContentAsString(), secondResponse.getResponse().getContentAsString());
            assertEquals(List.of(200, 409), statuses, bodies.toString());
            assertEquals(1, bodies.stream().filter(body -> body.contains("STUDENT_NUMBER_EXISTS")).count(), bodies.toString());
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_overlap_batch_census");
        }

        assertEquals(studentsBefore + 2, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no=?", Integer.class, sharedNumber));
        int exclusiveRows = db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no IN (?,?)", Integer.class, firstOnlyNumber, secondOnlyNumber);
        assertEquals(1, exclusiveRows, "losing batch's non-conflicting row must roll back atomically");
        assertEquals(classCountBefore + 2, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(successBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='SUCCESS'", Integer.class, adminId));
        assertEquals(conflictBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE' AND outcome='FAILURE' AND error_code='STUDENT_NUMBER_EXISTS'", Integer.class, adminId));
    }

    @Test
    void concurrentSingleAndBatchStudentCreateCannotPersistSameNumberTwice() throws Exception {
        String adminToken = jwt.issue(admin());
        String studentNo = "HTTP-CROSS-ENTRY-RACE";
        String singlePayload = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                student(studentNo, classOneId));
        String batchPayload = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                List.of(student(studentNo, classOneId)));
        int studentsBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int classCountBefore = db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId);
        int createAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId);
        int batchAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='STUDENT_BATCH_CREATE'", Integer.class, adminId);
        int successAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action IN ('DOMAIN_CREATE','STUDENT_BATCH_CREATE') AND outcome='SUCCESS'",
                Integer.class, adminId);
        int duplicateFailuresBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action IN ('DOMAIN_CREATE','STUDENT_BATCH_CREATE') AND outcome='FAILURE' AND error_code='STUDENT_NUMBER_EXISTS'",
                Integer.class, adminId);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);

        try (var pool = Executors.newFixedThreadPool(2)) {
            var single = pool.submit(() -> submitStudentCreateAtBarrier(adminToken, singlePayload, ready, start));
            var batch = pool.submit(() -> submitStudentBatchAtBarrier(adminToken, batchPayload, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var singleResponse = single.get(15, TimeUnit.SECONDS).getResponse();
            var batchResponse = batch.get(15, TimeUnit.SECONDS).getResponse();
            List<Integer> statuses = List.of(singleResponse.getStatus(), batchResponse.getStatus());
            List<String> bodies = List.of(singleResponse.getContentAsString(), batchResponse.getContentAsString());
            assertEquals(1, statuses.stream().filter(status -> status == 200).count(), bodies.toString());
            assertEquals(1, statuses.stream().filter(status -> status == 409).count(), bodies.toString());
            assertEquals(1, bodies.stream().filter(body -> body.contains("STUDENT_NUMBER_EXISTS")).count(), bodies.toString());
        }

        assertEquals(studentsBefore + 1, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE student_no=?", Integer.class, studentNo));
        assertEquals(classCountBefore + 1, db.queryForObject("SELECT student_count FROM academic_class WHERE id=?", Integer.class, classOneId));
        assertEquals(2, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action IN ('DOMAIN_CREATE','STUDENT_BATCH_CREATE')",
                Integer.class, adminId) - createAuditsBefore - batchAuditsBefore);
        assertEquals(successAuditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action IN ('DOMAIN_CREATE','STUDENT_BATCH_CREATE') AND outcome='SUCCESS'",
                Integer.class, adminId));
        assertEquals(duplicateFailuresBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action IN ('DOMAIN_CREATE','STUDENT_BATCH_CREATE') AND outcome='FAILURE' AND error_code='STUDENT_NUMBER_EXISTS'",
                Integer.class, adminId));
    }

    @Test
    void teacherGradeWriteAndCourseGrantRevocationSerialize() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        String adminToken = jwt.issue(new CurrentUser(adminId, "test-admin", "Test Admin", "ADMIN", 0, null));
        String payload = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                grade(studentOneId, courseOneId, "87"));
        String gradeLockSignal = "stage3-grade-create-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_grade_insert BEFORE INSERT ON grade_record FOR EACH ROW "
                + "BEGIN IF NEW.created_by=" + teacherId + " THEN DO GET_LOCK('" + gradeLockSignal + "',0); DO SLEEP(2); END IF; END");
        var ready = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var gradeWrite = pool.submit(() -> {
                ready.countDown();
                return mvc.perform(post("/api/v1/grades").header("Authorization", "Bearer " + teacherToken)
                                .contentType("application/json").content(payload))
                        .andReturn().getResponse().getStatus();
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            awaitMySqlNamedLock(gradeLockSignal);
            int revokeStatus = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                                    "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                            .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                            .content("{\"courseIds\":[]}"))
                    .andReturn().getResponse().getStatus();
            int gradeStatus = gradeWrite.get(10, TimeUnit.SECONDS);
            assertEquals(200, revokeStatus);
            assertEquals(200, gradeStatus);
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=? AND term_id=? AND created_by=?",
                    Integer.class, studentOneId, courseOneId, termId, teacherId));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_grade_insert");
        }

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                .content("{\"courseIds\":[" + courseOneId + "]}"))
                .andExpect(status().isOk());
        String secondPayload = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                grade(studentTwoId, courseOneId, "76"));
        var factsBefore = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        var summariesBefore = db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        var rankingsBefore = db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        String revokeLockSignal = "stage3-grade-revoke-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_scope_revoke BEFORE DELETE ON teacher_course_scope FOR EACH ROW "
                + "BEGIN IF OLD.teacher_account_id=" + teacherId + " THEN DO GET_LOCK('" + revokeLockSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var revocation = pool.submit(() -> mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                                    "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                            .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                            .content("{\"courseIds\":[]}"))
                    .andReturn().getResponse().getStatus());
            awaitMySqlNamedLock(revokeLockSignal);
            var deniedWrite = pool.submit(() -> mvc.perform(post("/api/v1/grades")
                            .header("Authorization", "Bearer " + teacherToken).contentType("application/json").content(secondPayload))
                    .andReturn());
            assertEquals(200, revocation.get(10, TimeUnit.SECONDS));
            var deniedResponse = deniedWrite.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(403, deniedResponse.getStatus(), deniedResponse.getContentAsString());
            assertTrue(deniedResponse.getContentAsString().contains("SCOPE_DENIED"), deniedResponse.getContentAsString());
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_scope_revoke");
        }
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(factsBefore, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBefore, db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId));
    }

    @Test
    void teacherGradeBatchWriteAndCourseGrantRevocationSerialize() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        String adminToken = jwt.issue(new CurrentUser(adminId, "test-admin", "Test Admin", "ADMIN", 0, null));
        insertStudent("TEST-STUDENT-BATCH-RACE-3", "Test Student Batch Race Three", classOneId);
        insertStudent("TEST-STUDENT-BATCH-RACE-4", "Test Student Batch Race Four", classOneId);
        long studentThree = db.queryForObject("SELECT id FROM student_profile WHERE student_no=?", Long.class, "TEST-STUDENT-BATCH-RACE-3");
        long studentFour = db.queryForObject("SELECT id FROM student_profile WHERE student_no=?", Long.class, "TEST-STUDENT-BATCH-RACE-4");
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        String firstBatch = mapper.writeValueAsString(List.of(grade(studentOneId, courseOneId, "84"),
                grade(studentTwoId, courseOneId, "78")));
        String batchLockSignal = "stage3-grade-batch-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_batch_insert BEFORE INSERT ON grade_record FOR EACH ROW "
                + "BEGIN IF NEW.created_by=" + teacherId + " THEN DO GET_LOCK('" + batchLockSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var batchWrite = pool.submit(() -> mvc.perform(post("/api/v1/grades/batch")
                            .header("Authorization", "Bearer " + teacherToken).contentType("application/json").content(firstBatch))
                    .andReturn());
            awaitMySqlNamedLock(batchLockSignal);
            var revoke = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                    .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                    .content("{\"courseIds\":[]}"))
                    .andReturn();
            assertEquals(200, revoke.getResponse().getStatus(), revoke.getResponse().getContentAsString());
            var batchResponse = batchWrite.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(200, batchResponse.getStatus(), batchResponse.getContentAsString());
            assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE created_by=?", Integer.class, teacherId));
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_batch_insert");
        }

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                .content("{\"courseIds\":[" + courseOneId + "]}"))
                .andExpect(status().isOk());
        String secondBatch = mapper.writeValueAsString(List.of(grade(studentThree, courseOneId, "91"),
                grade(studentFour, courseOneId, "89")));
        var factsBefore = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        var summariesBefore = db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        var rankingsBefore = db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        String batchRevokeLockSignal = "stage3-batch-revoke-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_batch_revoke BEFORE DELETE ON teacher_course_scope FOR EACH ROW "
                + "BEGIN IF OLD.teacher_account_id=" + teacherId + " THEN DO GET_LOCK('" + batchRevokeLockSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var revoke = pool.submit(() -> mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                                    "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                            .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                            .content("{\"courseIds\":[]}"))
                    .andReturn());
            awaitMySqlNamedLock(batchRevokeLockSignal);
            var deniedBatch = pool.submit(() -> mvc.perform(post("/api/v1/grades/batch")
                            .header("Authorization", "Bearer " + teacherToken).contentType("application/json").content(secondBatch))
                    .andReturn());
            assertEquals(200, revoke.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            var deniedResponse = deniedBatch.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(403, deniedResponse.getStatus(), deniedResponse.getContentAsString());
            assertTrue(deniedResponse.getContentAsString().contains("SCOPE_DENIED"), deniedResponse.getContentAsString());
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_batch_revoke");
        }
        assertEquals(factsBefore, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBefore, db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId));
    }

    @Test
    void teacherGradeUpdateAndDeleteSerializeWithCourseGrantRevocation() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        String adminToken = jwt.issue(new CurrentUser(adminId, "test-admin", "Test Admin", "ADMIN", 0, null));
        domain.addGrade(admin(), grade(studentOneId, courseOneId, "80"));
        long updateFirstGradeId = db.queryForObject("SELECT id FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",
                Long.class, studentOneId, courseOneId, termId);
        String updateSignal = "stage3-grade-update-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_grade_update BEFORE UPDATE ON grade_record FOR EACH ROW "
                + "BEGIN IF OLD.id=" + updateFirstGradeId + " THEN DO GET_LOCK('" + updateSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var update = pool.submit(() -> mvc.perform(patch("/api/v1/grades/" + updateFirstGradeId)
                            .header("Authorization", "Bearer " + teacherToken).contentType("application/json")
                            .content("{\"version\":0,\"score\":\"94\"}"))
                    .andReturn());
            awaitMySqlNamedLock(updateSignal);
            var revoke = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                    .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                    .content("{\"courseIds\":[]}"))
                    .andReturn();
            assertEquals(200, revoke.getResponse().getStatus(), revoke.getResponse().getContentAsString());
            var response = update.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(200, response.getStatus(), response.getContentAsString());
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_grade_update");
        }
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(94, db.queryForObject("SELECT score_value FROM grade_record WHERE id=?", java.math.BigDecimal.class, updateFirstGradeId).intValue());
        assertEquals(1, db.queryForObject("SELECT version FROM grade_record WHERE id=?", Integer.class, updateFirstGradeId));
        assertEquals(new java.math.BigDecimal("94.00"), db.queryForObject(
                "SELECT weighted_average FROM student_term_summary WHERE student_id=? AND scope_key='ALL' AND term_id IS NULL",
                java.math.BigDecimal.class, studentOneId));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                .content("{\"courseIds\":[" + courseOneId + "]}"))
                .andExpect(status().isOk());
        domain.addGrade(admin(), grade(studentTwoId, courseOneId, "82"));
        long updateAfterRevokeGradeId = db.queryForObject("SELECT id FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",
                Long.class, studentTwoId, courseOneId, termId);
        var updateFactsBefore = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        var updateSummariesBefore = db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        var updateRankingsBefore = db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        int updateScopeFailuresBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId);
        String updateRevokeSignal = "stage3-grade-update-revoke-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_update_revoke BEFORE DELETE ON teacher_course_scope FOR EACH ROW "
                + "BEGIN IF OLD.teacher_account_id=" + teacherId + " THEN DO GET_LOCK('" + updateRevokeSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var revoke = pool.submit(() -> mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                                    "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                            .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                            .content("{\"courseIds\":[]}"))
                    .andReturn());
            awaitMySqlNamedLock(updateRevokeSignal);
            var denied = pool.submit(() -> mvc.perform(patch("/api/v1/grades/" + updateAfterRevokeGradeId)
                            .header("Authorization", "Bearer " + teacherToken).contentType("application/json")
                            .content("{\"version\":0,\"score\":\"99\"}"))
                    .andReturn());
            assertEquals(200, revoke.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            var response = denied.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(403, response.getStatus(), response.getContentAsString());
            assertTrue(response.getContentAsString().contains("SCOPE_DENIED"), response.getContentAsString());
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_update_revoke");
        }
        assertEquals(updateFactsBefore, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(updateSummariesBefore, db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(updateRankingsBefore, db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(updateScopeFailuresBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_UPDATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                .content("{\"courseIds\":[" + courseOneId + "," + courseTwoId + "]}"))
                .andExpect(status().isOk());
        domain.addGrade(admin(), grade(studentTwoId, courseTwoId, "71"));
        long deleteFirstGradeId = db.queryForObject("SELECT id FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",
                Long.class, studentTwoId, courseTwoId, termId);
        String deleteSignal = "stage3-grade-delete-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_grade_delete BEFORE DELETE ON grade_record FOR EACH ROW "
                + "BEGIN IF OLD.id=" + deleteFirstGradeId + " THEN DO GET_LOCK('" + deleteSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var deletion = pool.submit(() -> mvc.perform(delete("/api/v1/grades/" + deleteFirstGradeId)
                            .param("version", "0").header("Authorization", "Bearer " + teacherToken))
                    .andReturn());
            awaitMySqlNamedLock(deleteSignal);
            var revoke = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                    .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                    .content("{\"courseIds\":[]}"))
                    .andReturn();
            assertEquals(200, revoke.getResponse().getStatus(), revoke.getResponse().getContentAsString());
            var response = deletion.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(200, response.getStatus(), response.getContentAsString());
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_grade_delete");
        }
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE id=?", Integer.class, deleteFirstGradeId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                .content("{\"courseIds\":[" + courseTwoId + "]}"))
                .andExpect(status().isOk());
        domain.addGrade(admin(), grade(studentOneId, courseTwoId, "73"));
        long deleteAfterRevokeGradeId = db.queryForObject("SELECT id FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?",
                Long.class, studentOneId, courseTwoId, termId);
        var deleteFactsBefore = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        var deleteSummariesBefore = db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        var deleteRankingsBefore = db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        int deleteScopeFailuresBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId);
        String deleteRevokeSignal = "stage3-grade-delete-revoke-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_delete_revoke BEFORE DELETE ON teacher_course_scope FOR EACH ROW "
                + "BEGIN IF OLD.teacher_account_id=" + teacherId + " THEN DO GET_LOCK('" + deleteRevokeSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var revoke = pool.submit(() -> mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                                    "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                            .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                            .content("{\"courseIds\":[]}"))
                    .andReturn());
            awaitMySqlNamedLock(deleteRevokeSignal);
            var denied = pool.submit(() -> mvc.perform(delete("/api/v1/grades/" + deleteAfterRevokeGradeId)
                            .param("version", "0").header("Authorization", "Bearer " + teacherToken))
                    .andReturn());
            assertEquals(200, revoke.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            var response = denied.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(403, response.getStatus(), response.getContentAsString());
            assertTrue(response.getContentAsString().contains("SCOPE_DENIED"), response.getContentAsString());
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_delete_revoke");
        }
        assertEquals(deleteFactsBefore, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(deleteSummariesBefore, db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(deleteRankingsBefore, db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(deleteScopeFailuresBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_DELETE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId));
    }

    @Test
    void teacherGradeBatchWriteAndClassGrantRevocationSerialize() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        String adminToken = jwt.issue(new CurrentUser(adminId, "test-admin", "Test Admin", "ADMIN", 0, null));
        insertStudent("TEST-STUDENT-CLASS-RACE-1", "Test Student Class Race One", classOneId);
        insertStudent("TEST-STUDENT-CLASS-RACE-2", "Test Student Class Race Two", classOneId);
        long studentThree = db.queryForObject("SELECT id FROM student_profile WHERE student_no=?", Long.class, "TEST-STUDENT-CLASS-RACE-1");
        long studentFour = db.queryForObject("SELECT id FROM student_profile WHERE student_no=?", Long.class, "TEST-STUDENT-CLASS-RACE-2");
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        String firstBatch = mapper.writeValueAsString(List.of(grade(studentOneId, courseOneId, "88"),
                grade(studentTwoId, courseOneId, "79")));
        String writeSignal = "stage3-grade-class-write-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_class_batch_insert BEFORE INSERT ON grade_record FOR EACH ROW "
                + "BEGIN IF NEW.created_by=" + teacherId + " THEN DO GET_LOCK('" + writeSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var batchWrite = pool.submit(() -> mvc.perform(post("/api/v1/grades/batch")
                            .header("Authorization", "Bearer " + teacherToken).contentType("application/json").content(firstBatch))
                    .andReturn());
            awaitMySqlNamedLock(writeSignal);
            var revoke = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            "/api/v1/admin/accounts/" + teacherId + "/class-scope")
                    .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                    .content("{\"classIds\":[]}"))
                    .andReturn();
            assertEquals(200, revoke.getResponse().getStatus(), revoke.getResponse().getContentAsString());
            var response = batchWrite.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(200, response.getStatus(), response.getContentAsString());
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_class_batch_insert");
        }
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE created_by=?", Integer.class, teacherId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/v1/admin/accounts/" + teacherId + "/class-scope")
                .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                .content("{\"classIds\":[" + classOneId + "]}"))
                .andExpect(status().isOk());
        String secondBatch = mapper.writeValueAsString(List.of(grade(studentThree, courseOneId, "92"),
                grade(studentFour, courseOneId, "86")));
        var factsBefore = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        var summariesBefore = db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        var rankingsBefore = db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        var censusBefore = db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id");
        int deniedBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId);
        String revokeSignal = "stage3-grade-class-revoke-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_class_revoke BEFORE DELETE ON staff_class_scope FOR EACH ROW "
                + "BEGIN IF OLD.staff_account_id=" + teacherId + " THEN DO GET_LOCK('" + revokeSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var revoke = pool.submit(() -> mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                                    "/api/v1/admin/accounts/" + teacherId + "/class-scope")
                            .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                            .content("{\"classIds\":[]}"))
                    .andReturn());
            awaitMySqlNamedLock(revokeSignal);
            var deniedBatch = pool.submit(() -> mvc.perform(post("/api/v1/grades/batch")
                            .header("Authorization", "Bearer " + teacherToken).contentType("application/json").content(secondBatch))
                    .andReturn());
            assertEquals(200, revoke.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            var response = deniedBatch.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(403, response.getStatus(), response.getContentAsString());
            assertTrue(response.getContentAsString().contains("SCOPE_DENIED"), response.getContentAsString());
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_class_revoke");
        }
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId));
        assertEquals(factsBefore, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBefore, db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(censusBefore, db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id"));
        assertEquals(deniedBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId));
    }

    @Test
    void teacherGradeImportAndCourseGrantRevocationSerialize() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        String adminToken = jwt.issue(new CurrentUser(adminId, "test-admin", "Test Admin", "ADMIN", 0, null));
        insertStudent("TEST-STUDENT-IMPORT-RACE-1", "Test Student Import Race One", classOneId);
        insertStudent("TEST-STUDENT-IMPORT-RACE-2", "Test Student Import Race Two", classOneId);
        long studentThree = db.queryForObject("SELECT id FROM student_profile WHERE student_no=?", Long.class, "TEST-STUDENT-IMPORT-RACE-1");
        long studentFour = db.queryForObject("SELECT id FROM student_profile WHERE student_no=?", Long.class, "TEST-STUDENT-IMPORT-RACE-2");
        String studentOneNo = db.queryForObject("SELECT student_no FROM student_profile WHERE id=?", String.class, studentOneId);
        String studentTwoNo = db.queryForObject("SELECT student_no FROM student_profile WHERE id=?", String.class, studentTwoId);
        String studentThreeNo = db.queryForObject("SELECT student_no FROM student_profile WHERE id=?", String.class, studentThree);
        String studentFourNo = db.queryForObject("SELECT student_no FROM student_profile WHERE id=?", String.class, studentFour);
        String courseName = db.queryForObject("SELECT name FROM course_catalog WHERE id=?", String.class, courseOneId);
        String termCode = db.queryForObject("SELECT code FROM academic_term WHERE id=?", String.class, termId);
        byte[] firstWorkbook = gradeImportWorkbook(new String[][]{
                {studentOneNo, courseName, "3", "考试", termCode, "88"},
                {studentTwoNo, courseName, "3", "考试", termCode, "79"}});
        String writeSignal = "stage3-grade-import-write-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_import_insert BEFORE INSERT ON grade_record FOR EACH ROW "
                + "BEGIN IF NEW.created_by=" + teacherId + " THEN DO GET_LOCK('" + writeSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var importFuture = pool.submit(() -> mvc.perform(multipart("/api/v1/grades/import")
                            .file(new MockMultipartFile("file", "grades.xlsx",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", firstWorkbook))
                            .header("Authorization", "Bearer " + teacherToken))
                    .andReturn());
            awaitMySqlNamedLock(writeSignal);
            var revoke = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                    .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                    .content("{\"courseIds\":[]}"))
                    .andReturn();
            assertEquals(200, revoke.getResponse().getStatus(), revoke.getResponse().getContentAsString());
            var response = importFuture.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(200, response.getStatus(), response.getContentAsString());
            assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE created_by=?", Integer.class, teacherId));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_import_insert");
        }
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                .content("{\"courseIds\":[" + courseOneId + "]}"))
                .andExpect(status().isOk());
        byte[] secondWorkbook = gradeImportWorkbook(new String[][]{
                {studentThreeNo, courseName, "3", "考试", termCode, "92"},
                {studentFourNo, courseName, "3", "考试", termCode, "86"}});
        var factsBefore = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        var summariesBefore = db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        var rankingsBefore = db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        var censusBefore = db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id");
        int importDeniedBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='GRADE_IMPORT_REJECTED'", Integer.class, teacherId);
        int batchDeniedBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId);
        String revokeSignal = "stage3-grade-import-revoke-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_import_revoke BEFORE DELETE ON teacher_course_scope FOR EACH ROW "
                + "BEGIN IF OLD.teacher_account_id=" + teacherId + " THEN DO GET_LOCK('" + revokeSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var revoke = pool.submit(() -> mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                                    "/api/v1/admin/accounts/" + teacherId + "/course-scope")
                            .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                            .content("{\"courseIds\":[]}"))
                    .andReturn());
            awaitMySqlNamedLock(revokeSignal);
            var deniedImport = pool.submit(() -> mvc.perform(multipart("/api/v1/grades/import")
                            .file(new MockMultipartFile("file", "grades.xlsx",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", secondWorkbook))
                            .header("Authorization", "Bearer " + teacherToken))
                    .andReturn());
            assertEquals(200, revoke.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            var response = deniedImport.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(403, response.getStatus(), response.getContentAsString());
            assertTrue(response.getContentAsString().contains("GRADE_IMPORT_REJECTED"), response.getContentAsString());
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_import_revoke");
        }
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=?", Integer.class, teacherId));
        assertEquals(factsBefore, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBefore, db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(censusBefore, db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id"));
        assertEquals(importDeniedBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='GRADE_IMPORT_REJECTED'", Integer.class, teacherId));
        assertEquals(batchDeniedBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId));
    }

    @Test
    void teacherGradeImportAndClassGrantRevocationSerialize() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        String adminToken = jwt.issue(new CurrentUser(adminId, "test-admin", "Test Admin", "ADMIN", 0, null));
        String studentOneNo = db.queryForObject("SELECT student_no FROM student_profile WHERE id=?", String.class, studentOneId);
        String studentTwoNo = db.queryForObject("SELECT student_no FROM student_profile WHERE id=?", String.class, studentTwoId);
        String courseName = db.queryForObject("SELECT name FROM course_catalog WHERE id=?", String.class, courseOneId);
        String termCode = db.queryForObject("SELECT code FROM academic_term WHERE id=?", String.class, termId);
        byte[] firstWorkbook = gradeImportWorkbook(new String[][]{
                {studentOneNo, courseName, "3", "考试", termCode, "87"},
                {studentTwoNo, courseName, "3", "考试", termCode, "81"}});
        String writeSignal = "stage3-grade-import-class-write-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_class_import BEFORE INSERT ON grade_record FOR EACH ROW "
                + "BEGIN IF NEW.created_by=" + teacherId + " THEN DO GET_LOCK('" + writeSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var importFuture = pool.submit(() -> mvc.perform(multipart("/api/v1/grades/import")
                            .file(new MockMultipartFile("file", "grades.xlsx",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", firstWorkbook))
                            .header("Authorization", "Bearer " + teacherToken))
                    .andReturn());
            awaitMySqlNamedLock(writeSignal);
            var revoke = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            "/api/v1/admin/accounts/" + teacherId + "/class-scope")
                    .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                    .content("{\"classIds\":[]}"))
                    .andReturn();
            assertEquals(200, revoke.getResponse().getStatus(), revoke.getResponse().getContentAsString());
            var response = importFuture.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(200, response.getStatus(), response.getContentAsString());
            assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE created_by=?", Integer.class, teacherId));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_class_import");
        }
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/v1/admin/accounts/" + teacherId + "/class-scope")
                .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                .content("{\"classIds\":[" + classOneId + "]}"))
                .andExpect(status().isOk());
        insertStudent("TEST-STUDENT-CLASS-IMPORT-RACE-3", "Test Student Class Import Race Three", classOneId);
        insertStudent("TEST-STUDENT-CLASS-IMPORT-RACE-4", "Test Student Class Import Race Four", classOneId);
        String studentThreeNo = "TEST-STUDENT-CLASS-IMPORT-RACE-3";
        String studentFourNo = "TEST-STUDENT-CLASS-IMPORT-RACE-4";
        byte[] secondWorkbook = gradeImportWorkbook(new String[][]{
                {studentThreeNo, courseName, "3", "考试", termCode, "93"},
                {studentFourNo, courseName, "3", "考试", termCode, "85"}});
        var factsBefore = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        var summariesBefore = db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        var rankingsBefore = db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        var censusBefore = db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id");
        int importDeniedBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='GRADE_IMPORT_REJECTED'", Integer.class, teacherId);
        int batchDeniedBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId);
        String revokeSignal = "stage3-grade-import-class-revoke-" + teacherId;
        db.execute("CREATE TRIGGER stage3_pause_teacher_class_import_revoke BEFORE DELETE ON staff_class_scope FOR EACH ROW "
                + "BEGIN IF OLD.staff_account_id=" + teacherId + " THEN DO GET_LOCK('" + revokeSignal + "',0); DO SLEEP(2); END IF; END");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var revoke = pool.submit(() -> mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                                    "/api/v1/admin/accounts/" + teacherId + "/class-scope")
                            .header("Authorization", "Bearer " + adminToken).contentType("application/json")
                            .content("{\"classIds\":[]}"))
                    .andReturn());
            awaitMySqlNamedLock(revokeSignal);
            var deniedImport = pool.submit(() -> mvc.perform(multipart("/api/v1/grades/import")
                            .file(new MockMultipartFile("file", "grades.xlsx",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", secondWorkbook))
                            .header("Authorization", "Bearer " + teacherToken))
                    .andReturn());
            assertEquals(200, revoke.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            var response = deniedImport.get(10, TimeUnit.SECONDS).getResponse();
            assertEquals(403, response.getStatus(), response.getContentAsString());
            assertTrue(response.getContentAsString().contains("GRADE_IMPORT_REJECTED"), response.getContentAsString());
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_pause_teacher_class_import_revoke");
        }
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=?", Integer.class, teacherId));
        assertEquals(factsBefore, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBefore, db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(censusBefore, db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id"));
        assertEquals(importDeniedBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='GRADE_IMPORT_REJECTED'", Integer.class, teacherId));
        assertEquals(batchDeniedBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE' AND outcome='FAILURE' AND error_code='SCOPE_DENIED'", Integer.class, teacherId));
    }

    @Test
    void teacherGradeImportInvalidLaterRowLeavesNoPartialFactsOrProjections() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        String studentOneNo = db.queryForObject("SELECT student_no FROM student_profile WHERE id=?", String.class, studentOneId);
        String studentTwoNo = db.queryForObject("SELECT student_no FROM student_profile WHERE id=?", String.class, studentTwoId);
        String courseName = db.queryForObject("SELECT name FROM course_catalog WHERE id=?", String.class, courseOneId);
        String termCode = db.queryForObject("SELECT code FROM academic_term WHERE id=?", String.class, termId);
        byte[] workbook = gradeImportWorkbook(new String[][]{
                {studentOneNo, courseName, "3", "考试", termCode, "88"},
                {studentTwoNo, courseName, "3", "考试", termCode, "101"}});
        var factsBefore = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        var summariesBefore = db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        var rankingsBefore = db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        var censusBefore = db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id");
        int importFailureBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='GRADE_IMPORT_INVALID_ROW'", Integer.class, teacherId);
        int importSuccessBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='SUCCESS'", Integer.class, teacherId);
        int batchAuditBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE'", Integer.class, teacherId);
        mvc.perform(multipart("/api/v1/grades/import")
                        .file(new MockMultipartFile("file", "grades.xlsx",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", workbook))
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("GRADE_IMPORT_INVALID_ROW"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("第3行")));
        assertEquals(factsBefore, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBefore, db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(censusBefore, db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id"));
        assertEquals(importFailureBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='GRADE_IMPORT_INVALID_ROW'", Integer.class, teacherId));
        assertEquals(importSuccessBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='SUCCESS'", Integer.class, teacherId));
        assertEquals(batchAuditBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE'", Integer.class, teacherId));
    }

    @Test
    void teacherGradeImportRejectsEmptyWorkbookAndMalformedHeaderWithoutWrites() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        byte[] emptyWorkbook;
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             var output = new java.io.ByteArrayOutputStream()) {
            workbook.createSheet("empty");
            workbook.write(output);
            emptyWorkbook = output.toByteArray();
        }
        byte[] malformedHeaderWorkbook;
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             var output = new java.io.ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("grades");
            var header = sheet.createRow(0);
            String[] columns = {"学号", "课程", "学分", "考核性质", "学期编码", "成绩"};
            for (int i = 0; i < columns.length; i++) header.createCell(i).setCellValue(columns[i]);
            workbook.write(output);
            malformedHeaderWorkbook = output.toByteArray();
        }
        byte[] multipleSheetWorkbook;
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             var output = new java.io.ByteArrayOutputStream()) {
            var first = workbook.createSheet("grades");
            var header = first.createRow(0);
            String[] columns = {"学号", "课程名称", "学分", "考核性质", "学期编码", "成绩"};
            for (int i = 0; i < columns.length; i++) header.createCell(i).setCellValue(columns[i]);
            workbook.createSheet("extra");
            workbook.write(output);
            multipleSheetWorkbook = output.toByteArray();
        }
        var factsBefore = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        var summariesBefore = db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        var rankingsBefore = db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        var censusBefore = db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id");
        int failuresBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='GRADE_IMPORT_INVALID_ROW'", Integer.class, teacherId);
        int sheetFailuresBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='FILE_SHEET_COUNT_INVALID'", Integer.class, teacherId);
        int successesBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='SUCCESS'", Integer.class, teacherId);
        int batchesBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE'", Integer.class, teacherId);
        for (byte[] bytes : List.of(emptyWorkbook, malformedHeaderWorkbook)) {
            mvc.perform(multipart("/api/v1/grades/import")
                            .file(new MockMultipartFile("file", "grades.xlsx",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes))
                            .header("Authorization", "Bearer " + teacherToken))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("GRADE_IMPORT_INVALID_ROW"))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("第1行")));
        }
        mvc.perform(multipart("/api/v1/grades/import")
                        .file(new MockMultipartFile("file", "multi-sheet-grades.xlsx",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", multipleSheetWorkbook))
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FILE_SHEET_COUNT_INVALID"));
        assertEquals(factsBefore, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBefore, db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(censusBefore, db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id"));
        assertEquals(failuresBefore + 2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='GRADE_IMPORT_INVALID_ROW'", Integer.class, teacherId));
        assertEquals(sheetFailuresBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='FILE_SHEET_COUNT_INVALID'", Integer.class, teacherId));
        assertEquals(successesBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='SUCCESS'", Integer.class, teacherId));
        assertEquals(batchesBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE'", Integer.class, teacherId));
    }

    @Test
    void teacherGradeImportRejectsDuplicateGradeKeysAndFormulaCellsAtomically() throws Exception {
        String teacherToken = jwt.issue(new CurrentUser(teacherId, "test-teacher", "Teacher", "TEACHER", 0, null));
        String studentOneNo = db.queryForObject("SELECT student_no FROM student_profile WHERE id=?", String.class, studentOneId);
        String courseName = db.queryForObject("SELECT name FROM course_catalog WHERE id=?", String.class, courseOneId);
        String termCode = db.queryForObject("SELECT code FROM academic_term WHERE id=?", String.class, termId);
        byte[] duplicateWorkbook = gradeImportWorkbook(new String[][]{
                {studentOneNo, courseName, "3", "考试", termCode, "88"},
                {studentOneNo, courseName, "3", "考试", termCode, "89"}});
        byte[] formulaWorkbook;
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             var output = new java.io.ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("grades");
            String[] headers = {"学号", "课程名称", "学分", "考核性质", "学期编码", "成绩"};
            var header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);
            var row = sheet.createRow(1);
            row.createCell(0).setCellValue(studentOneNo);
            row.createCell(1).setCellValue(courseName);
            row.createCell(2).setCellValue(3);
            row.createCell(3).setCellValue("考试");
            row.createCell(4).setCellValue(termCode);
            row.createCell(5).setCellFormula("88+1");
            workbook.write(output);
            formulaWorkbook = output.toByteArray();
        }
        var factsBefore = db.queryForList("SELECT * FROM grade_record ORDER BY id");
        var summariesBefore = db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key");
        var rankingsBefore = db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id");
        var censusBefore = db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id");
        int duplicateFailuresBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='GRADE_IMPORT_INVALID_ROW'", Integer.class, teacherId);
        int formulaFailuresBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='FILE_FORMULA_NOT_ALLOWED'", Integer.class, teacherId);
        int successBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='SUCCESS'", Integer.class, teacherId);
        int batchAuditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE'", Integer.class, teacherId);

        mvc.perform(multipart("/api/v1/grades/import")
                        .file(new MockMultipartFile("file", "duplicate-grades.xlsx",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", duplicateWorkbook))
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("GRADE_IMPORT_INVALID_ROW"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("第3行")));
        mvc.perform(multipart("/api/v1/grades/import")
                        .file(new MockMultipartFile("file", "formula-grades.xlsx",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", formulaWorkbook))
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FILE_FORMULA_NOT_ALLOWED"));

        assertEquals(factsBefore, db.queryForList("SELECT * FROM grade_record ORDER BY id"));
        assertEquals(summariesBefore, db.queryForList("SELECT student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits FROM student_term_summary ORDER BY student_id,scope_key"));
        assertEquals(rankingsBefore, db.queryForList("SELECT student_id,class_id,term_id,weighted_total,weight_sum,competition_rank FROM class_term_ranking ORDER BY student_id,class_id,term_id"));
        assertEquals(censusBefore, db.queryForList("SELECT id,student_count FROM academic_class ORDER BY id"));
        assertEquals(duplicateFailuresBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='GRADE_IMPORT_INVALID_ROW'", Integer.class, teacherId));
        assertEquals(formulaFailuresBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='FAILURE' AND error_code='FILE_FORMULA_NOT_ALLOWED'", Integer.class, teacherId));
        assertEquals(successBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_IMPORT' AND outcome='SUCCESS'", Integer.class, teacherId));
        assertEquals(batchAuditsBefore, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='GRADE_BATCH_CREATE'", Integer.class, teacherId));
    }

    private byte[] gradeImportWorkbook(String[][] rows) throws java.io.IOException {
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             var output = new java.io.ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("成绩导入");
            String[] headers = {"学号", "课程名称", "学分", "考核性质", "学期编码", "成绩"};
            var header = sheet.createRow(0);
            for (int column = 0; column < headers.length; column++) header.createCell(column).setCellValue(headers[column]);
            for (int rowIndex = 0; rowIndex < rows.length; rowIndex++) {
                var row = sheet.createRow(rowIndex + 1);
                for (int column = 0; column < rows[rowIndex].length; column++) row.createCell(column).setCellValue(rows[rowIndex][column]);
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private void awaitMySqlNamedLock(String lockName) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Boolean acquired = db.queryForObject("SELECT IS_USED_LOCK(?) IS NOT NULL", Boolean.class, lockName);
            if (Boolean.TRUE.equals(acquired)) return;
            Thread.sleep(10);
        }
        throw new IllegalStateException("Timed out waiting for concurrent transaction signal");
    }

    private org.springframework.test.web.servlet.MvcResult submitStudentCreateAtBarrier(
            String bearer, String payload, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("single student create race did not start");
        return mvc.perform(post("/api/v1/admin/students").header("Authorization", "Bearer " + bearer)
                        .contentType("application/json").content(payload))
                .andReturn();
    }

    private org.springframework.test.web.servlet.MvcResult submitStudentBatchAtBarrier(
            String bearer, String payload, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("student batch race did not start");
        return mvc.perform(post("/api/v1/admin/students/batch").header("Authorization", "Bearer " + bearer)
                        .contentType("application/json").content(payload))
                .andReturn();
    }

    @Test
    void projectionFailureRollsBackGradeAndSummary() {
        db.execute("CREATE TRIGGER stage3_fail_ranking BEFORE INSERT ON class_term_ranking FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected ranking failure'");
        try {
            assertThrows(RuntimeException.class,()->domain.addGrade(admin(),grade(studentOneId,courseOneId,"90")));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS stage3_fail_ranking");
        }
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM grade_record",Integer.class));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM student_term_summary",Integer.class));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM class_term_ranking",Integer.class));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='GRADE_CREATE' AND outcome='FAILURE'",Integer.class));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='GRADE_CREATE' AND outcome='SUCCESS'",Integer.class));
    }

    @Test
    void scopedDetailAndAnalyticsUseDocumentedMetrics() {
        var first=grade(studentOneId,courseOneId,"90");
        var second=new java.util.HashMap<>(grade(studentOneId,courseTwoId,"60"));
        second.put("assessmentType","ASSESSMENT");second.put("credits","2");
        domain.addGrade(admin(),first);domain.addGrade(admin(),second);
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='GRADE_CREATE' AND outcome='SUCCESS'",Integer.class));

        var detail=domain.studentGradeDetail(admin(),studentOneId,termId,null);
        @SuppressWarnings("unchecked") var summaries=(List<Map<String,Object>>)detail.get("summaries");
        assertEquals(2,summaries.getFirst().get("recordCount"));
        assertEquals(new java.math.BigDecimal("75.00"),summaries.getFirst().get("arithmeticAverage"));
        assertEquals(new java.math.BigDecimal("82.50"),summaries.getFirst().get("weightedAverage"));
        assertEquals(new java.math.BigDecimal("3.25"),summaries.getFirst().get("gpa"));

        var analytics=domain.analyticsOverview(admin(),termId,classOneId,null);
        assertEquals(1,analytics.get("studentCount"));
        assertEquals(2,analytics.get("recordCount"));
        assertEquals(new java.math.BigDecimal("75.0"),analytics.get("arithmeticAverage"));
        assertEquals(new java.math.BigDecimal("100.0"),analytics.get("passRate"));
        assertEquals(new java.math.BigDecimal("82.5"),analytics.get("weightedAverage"));
        assertEquals(new java.math.BigDecimal("3.25"),analytics.get("gpa"));
    }

    private void insertStudent(String number,String name,long classId) {
        db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES(?,?,?,?, 'CS')",number,name,departmentId,classId);
    }
    private long insertAccount(String name,String role,Long student){db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role,student_id) VALUES(?,?, 'not-used',?,?,?)",name,name,name,role,student);return db.queryForObject("SELECT id FROM iam_account WHERE business_no=?",Long.class,name);}

    private Map<String,Object> grade(long studentId,long courseId,String score) {
        return Map.of("studentId",Long.toString(studentId),"courseId",Long.toString(courseId),"termId",Long.toString(termId),"score",score,"assessmentType","EXAM");
    }

    private Map<String,Object> student(String number,long classId) {
        return new java.util.HashMap<>(Map.of("studentNo",number,"fullName",number,"departmentId",Long.toString(departmentId),"classId",Long.toString(classId),"major","CS"));
    }

    private CurrentUser admin() { return new CurrentUser(adminId,"test-admin","Test Admin","ADMIN",0,null); }

    @Autowired org.springframework.context.ApplicationContext context;
    private <T> T contextBean(Class<T> type) { return context.getBean(type); }

    private static void await(CountDownLatch latch) {
        try { if(!latch.await(10,TimeUnit.SECONDS))throw new IllegalStateException("Concurrent test start timed out"); }
        catch(InterruptedException e) { Thread.currentThread().interrupt();throw new IllegalStateException(e); }
    }
}
