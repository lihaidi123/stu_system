package edu.stusystem.service;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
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
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_URL", matches=".*stu_stage3_test.*")
class TeachingCatalogAdminMySqlTest {
    static final String URL=System.getenv("MYSQL_TEST_URL"), REDIS=System.getenv("REDIS_TEST_PORT");
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        if(URL==null||!URL.matches("jdbc:mysql://[^/]+/stu_stage3_test(?:_[A-Za-z0-9]+)?(?:\\?.*)?")) throw new IllegalStateException("dedicated stu_stage3_test required");
        if(REDIS==null||!REDIS.matches("[0-9]{1,5}")||Integer.parseInt(REDIS)==6379) throw new IllegalStateException("isolated Redis required");
        r.add("spring.datasource.url",()->URL); r.add("spring.datasource.username",()->System.getenv("MYSQL_TEST_USERNAME"));
        r.add("spring.datasource.password",()->System.getenv("MYSQL_TEST_PASSWORD")); r.add("security.jwt.secret",()->"stage3-catalog-test-secret-at-least-32-bytes");
        r.add("spring.data.redis.host",()->"127.0.0.1"); r.add("spring.data.redis.port",()->REDIS);
    }
    @Autowired JdbcTemplate db; @Autowired MockMvc mvc; @Autowired JwtService jwt;
    long adminId, teacherId, counselorId, studentAccountId, dept, dept2, clazz, emptyClass, course, emptyCourse, term, emptyTerm, student;
    @BeforeEach void seed(){
        db.update("UPDATE student_profile SET account_id=NULL"); db.update("UPDATE iam_account SET student_id=NULL");
        for(String t:new String[]{"token_revocation","grade_record","student_term_summary","class_term_ranking","student_profile","staff_class_scope","teacher_course_scope","audit_event","iam_account","course_catalog","academic_term","academic_class","academic_department"}) db.update("DELETE FROM "+t);
        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES('catalog-admin','catalog-admin','x','Admin','ADMIN'),('catalog-teacher','catalog-teacher','x','Teacher','TEACHER'),('catalog-counselor','catalog-counselor','x','Counselor','COUNSELOR'),('catalog-student','catalog-student','x','Student','STUDENT')");
        adminId=db.queryForObject("SELECT id FROM iam_account WHERE username='catalog-admin'",Long.class); teacherId=db.queryForObject("SELECT id FROM iam_account WHERE username='catalog-teacher'",Long.class);
        counselorId=db.queryForObject("SELECT id FROM iam_account WHERE username='catalog-counselor'",Long.class); studentAccountId=db.queryForObject("SELECT id FROM iam_account WHERE username='catalog-student'",Long.class);
        db.update("INSERT INTO academic_department(name) VALUES('Catalog Department'),('Other Department')");
        dept=db.queryForObject("SELECT id FROM academic_department WHERE name='Catalog Department'",Long.class); dept2=db.queryForObject("SELECT id FROM academic_department WHERE name='Other Department'",Long.class);
        db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES('Catalog Class',2099,?),('Empty Class',2098,?)",dept,dept2);
        clazz=db.queryForObject("SELECT id FROM academic_class WHERE name='Catalog Class'",Long.class);emptyClass=db.queryForObject("SELECT id FROM academic_class WHERE name='Empty Class'",Long.class);
        db.update("INSERT INTO course_catalog(name,default_credits,department_id) VALUES('Catalog Course',3,?),('Empty Course',2,?)",dept,dept2);
        course=db.queryForObject("SELECT id FROM course_catalog WHERE name='Catalog Course'",Long.class);emptyCourse=db.queryForObject("SELECT id FROM course_catalog WHERE name='Empty Course'",Long.class);
        db.update("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES('CATALOG-TERM','Catalog Term','2099-2100',1),('EMPTY-TERM','Empty Term','2098-2099',2)");
        term=db.queryForObject("SELECT id FROM academic_term WHERE code='CATALOG-TERM'",Long.class);emptyTerm=db.queryForObject("SELECT id FROM academic_term WHERE code='EMPTY-TERM'",Long.class);
        db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES('catalog-student','Student',?,?,'Testing')",dept,clazz);
        student=db.queryForObject("SELECT id FROM student_profile WHERE student_no='catalog-student'",Long.class);
        db.update("INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(?,?)",teacherId,clazz);
        db.update("INSERT INTO teacher_course_scope(teacher_account_id,course_id) VALUES(?,?)",teacherId,course);
    }
    String token(long id,String name,String role){return jwt.issue(new CurrentUser(id,name,name,role,0,null));}
    String auth(String token){return "Bearer "+token;}

    @Test void itemGetExistsAndIsAdminOnly() throws Exception {
        mvc.perform(get("/api/v1/admin/departments/{id}",dept).header("Authorization",auth(token(adminId,"catalog-admin","ADMIN"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("Catalog Department"));
        mvc.perform(get("/api/v1/admin/departments/{id}",dept).header("Authorization",auth(token(teacherId,"catalog-teacher","TEACHER"))))
                .andExpect(status().isForbidden());
    }

    @Test void catalogManagementRoutesDenyEveryNonAdminRoleWithoutMutation() throws Exception {
        int departments = db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class);
        int classes = db.queryForObject("SELECT COUNT(*) FROM academic_class", Integer.class);
        int courses = db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class);
        int terms = db.queryForObject("SELECT COUNT(*) FROM academic_term", Integer.class);
        for (long accountId : new long[]{teacherId, counselorId, studentAccountId}) {
            String bearer = auth(token(accountId, "catalog-non-admin", accountId == teacherId ? "TEACHER" : accountId == counselorId ? "COUNSELOR" : "STUDENT"));
            mvc.perform(get("/api/v1/admin/departments").header("Authorization", bearer))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(get("/api/v1/admin/classes/{id}", clazz).header("Authorization", bearer))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(get("/api/v1/admin/courses/{id}", course).header("Authorization", bearer))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(get("/api/v1/admin/terms/{id}", term).header("Authorization", bearer))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(post("/api/v1/admin/terms").header("Authorization", bearer)
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("{\"code\":\"DENIED-TERM\",\"name\":\"Denied Term\",\"academicYear\":\"2099-2100\",\"termOrder\":3}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(patch("/api/v1/admin/departments/{id}", dept).header("Authorization", bearer)
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"name\":\"Denied Rename\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(delete("/api/v1/admin/classes/{id}", emptyClass).header("Authorization", bearer))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(delete("/api/v1/admin/courses/{id}", emptyCourse).header("Authorization", bearer))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(delete("/api/v1/admin/terms/{id}", emptyTerm).header("Authorization", bearer))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(delete("/api/v1/admin/departments/{id}", dept2).header("Authorization", bearer))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        assertEquals(departments, db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class));
        assertEquals(classes, db.queryForObject("SELECT COUNT(*) FROM academic_class", Integer.class));
        assertEquals(courses, db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class));
        assertEquals(terms, db.queryForObject("SELECT COUNT(*) FROM academic_term", Integer.class));
        assertEquals("Catalog Department", db.queryForObject("SELECT name FROM academic_department WHERE id=?", String.class, dept));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM academic_term WHERE code='DENIED-TERM'", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action IN ('DOMAIN_CREATE','DOMAIN_UPDATE','DOMAIN_DELETE')", Integer.class));
    }

    @Test void anonymousCatalogCreateUpdateAndDeleteRoutesReturnUnauthorizedWithoutMutation() throws Exception {
        Map<String, Integer> countsBefore = Map.of(
                "academic_department", db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class),
                "academic_class", db.queryForObject("SELECT COUNT(*) FROM academic_class", Integer.class),
                "course_catalog", db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class),
                "academic_term", db.queryForObject("SELECT COUNT(*) FROM academic_term", Integer.class),
                "audit_event", db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));

        mvc.perform(post("/api/v1/admin/departments").contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Anonymous Department\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(patch("/api/v1/admin/departments/{id}", dept).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Anonymous Rename\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(delete("/api/v1/admin/departments/{id}", dept2))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mvc.perform(post("/api/v1/admin/classes").contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Anonymous Class\",\"entryYear\":2097,\"departmentId\":" + dept2 + "}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(patch("/api/v1/admin/classes/{id}", emptyClass).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Anonymous Class Rename\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(delete("/api/v1/admin/classes/{id}", emptyClass))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mvc.perform(post("/api/v1/admin/courses").contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Anonymous Course\",\"defaultCredits\":3,\"departmentId\":" + dept2 + "}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(patch("/api/v1/admin/courses/{id}", emptyCourse).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"defaultCredits\":4}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(delete("/api/v1/admin/courses/{id}", emptyCourse))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mvc.perform(post("/api/v1/admin/terms").contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"ANON-TERM\",\"name\":\"Anonymous Term\",\"academicYear\":\"2097-2098\",\"termOrder\":1}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(patch("/api/v1/admin/terms/{id}", emptyTerm).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Anonymous Term Rename\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(delete("/api/v1/admin/terms/{id}", emptyTerm))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        assertEquals(countsBefore.get("academic_department"), db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class));
        assertEquals(countsBefore.get("academic_class"), db.queryForObject("SELECT COUNT(*) FROM academic_class", Integer.class));
        assertEquals(countsBefore.get("course_catalog"), db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class));
        assertEquals(countsBefore.get("academic_term"), db.queryForObject("SELECT COUNT(*) FROM academic_term", Integer.class));
        assertEquals(countsBefore.get("audit_event"), db.queryForObject("SELECT COUNT(*) FROM audit_event", Integer.class));
        assertEquals("Catalog Department", db.queryForObject("SELECT name FROM academic_department WHERE id=?", String.class, dept));
        assertEquals("Empty Class", db.queryForObject("SELECT name FROM academic_class WHERE id=?", String.class, emptyClass));
        assertEquals(new java.math.BigDecimal("2.00"), db.queryForObject("SELECT default_credits FROM course_catalog WHERE id=?", java.math.BigDecimal.class, emptyCourse));
        assertEquals("EMPTY-TERM", db.queryForObject("SELECT code FROM academic_term WHERE id=?", String.class, emptyTerm));
    }

    @Test void classAndCourseDirectoriesApplyServerSideFiltersAndPagination() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        mvc.perform(get("/api/v1/admin/classes").param("keyword", "Class").param("page", "1").param("pageSize", "1")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(1));
        String firstPageId = mvc.perform(get("/api/v1/admin/classes").param("keyword", "Class").param("page", "1").param("pageSize", "1")
                        .header("Authorization", admin))
                .andReturn().getResponse().getContentAsString();
        String secondPageId = mvc.perform(get("/api/v1/admin/classes").param("keyword", "Class").param("page", "2").param("pageSize", "1")
                        .header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                .andReturn().getResponse().getContentAsString();
        String firstId = com.jayway.jsonpath.JsonPath.parse(firstPageId).read("$.data.items[0].id", String.class);
        String secondId = com.jayway.jsonpath.JsonPath.parse(secondPageId).read("$.data.items[0].id", String.class);
        org.junit.jupiter.api.Assertions.assertNotEquals(firstId, secondId);

        mvc.perform(get("/api/v1/admin/classes").param("departmentId", Long.toString(dept2)).param("entryYear", "2098")
                        .header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(String.valueOf(emptyClass)));
        mvc.perform(get("/api/v1/admin/courses").param("departmentId", Long.toString(dept2)).param("keyword", "Empty")
                        .param("page", "1").param("pageSize", "10").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(String.valueOf(emptyCourse)));
        mvc.perform(get("/api/v1/admin/courses").param("pageSize", "101").header("Authorization", admin))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/v1/admin/classes").header("Authorization", auth(token(teacherId, "catalog-teacher", "TEACHER"))))
                .andExpect(status().isForbidden());
    }

    @Test void departmentAndTermDirectoriesApplySearchFilteringAndPagination() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        mvc.perform(get("/api/v1/admin/departments").param("keyword", "Catalog").param("page", "1").param("pageSize", "10")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(10))
                .andExpect(jsonPath("$.data.items[0].name").value("Catalog Department"));
        mvc.perform(get("/api/v1/admin/departments").param("page", "2").param("pageSize", "1")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("Other Department"));
        mvc.perform(get("/api/v1/admin/terms").param("keyword", "EMPTY-TERM").param("pageSize", "10")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].code").value("EMPTY-TERM"));
        mvc.perform(get("/api/v1/admin/terms").param("academicYear", "2098-2099").param("pageSize", "10")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("Empty Term"));
        mvc.perform(get("/api/v1/admin/departments").param("departmentId", Long.toString(dept))
                        .header("Authorization", admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_FILTER"));
        mvc.perform(get("/api/v1/admin/terms").param("academicYear", "2098-2099")
                        .header("Authorization", auth(token(teacherId, "catalog-teacher", "TEACHER"))))
                .andExpect(status().isForbidden());
    }

    @Test void adminCanPatchEachCatalogAndKeepsTermCodeStable() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        mvc.perform(patch("/api/v1/admin/departments/{id}", dept).header("Authorization", admin)
                        .contentType("application/json").content("{\"name\":\"Renamed Department\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.updated").value(true));
        mvc.perform(patch("/api/v1/admin/classes/{id}", emptyClass).header("Authorization", admin)
                        .contentType("application/json").content("{\"name\":\"Renamed Class\",\"entryYear\":2100,\"departmentId\":" + dept + "}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/v1/admin/courses/{id}", emptyCourse).header("Authorization", admin)
                        .contentType("application/json").content("{\"name\":\"Renamed Course\",\"defaultCredits\":\"3.50\",\"departmentId\":" + dept + "}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/v1/admin/terms/{id}", emptyTerm).header("Authorization", admin)
                        .contentType("application/json").content("{\"name\":\"Renamed Term\",\"academicYear\":\"2100-2101\",\"termOrder\":3}"))
                .andExpect(status().isOk());

        assertEquals("Renamed Department", db.queryForObject("SELECT name FROM academic_department WHERE id=?", String.class, dept));
        assertEquals("Renamed Class", db.queryForObject("SELECT name FROM academic_class WHERE id=?", String.class, emptyClass));
        assertEquals(2100, db.queryForObject("SELECT entry_year FROM academic_class WHERE id=?", Integer.class, emptyClass));
        assertEquals(new java.math.BigDecimal("3.50"), db.queryForObject("SELECT default_credits FROM course_catalog WHERE id=?", java.math.BigDecimal.class, emptyCourse));
        assertEquals("EMPTY-TERM", db.queryForObject("SELECT code FROM academic_term WHERE id=?", String.class, emptyTerm));
        assertEquals(3, db.queryForObject("SELECT term_order FROM academic_term WHERE id=?", Integer.class, emptyTerm));
        assertEquals(4, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_UPDATE' AND actor_id=? AND outcome='SUCCESS'", Integer.class, adminId));
    }

    @Test void patchRejectsDuplicateNamesInvalidCreditsAndInconsistentClassDepartment() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        mvc.perform(patch("/api/v1/admin/departments/{id}", dept).header("Authorization", admin)
                        .contentType("application/json").content("{\"name\":\"Other Department\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEPARTMENT_NAME_TAKEN"));
        mvc.perform(patch("/api/v1/admin/courses/{id}", course).header("Authorization", admin)
                        .contentType("application/json").content("{\"defaultCredits\":\"-1\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CREDITS"));
        mvc.perform(patch("/api/v1/admin/classes/{id}", clazz).header("Authorization", admin)
                        .contentType("application/json").content("{\"departmentId\":" + dept2 + "}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CLASS_HAS_STUDENTS"));
        mvc.perform(patch("/api/v1/admin/terms/{id}", term).header("Authorization", admin)
                        .contentType("application/json").content("{\"code\":\"CHANGED-CODE\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TERM_CODE_IMMUTABLE"));
        assertEquals("Catalog Department", db.queryForObject("SELECT name FROM academic_department WHERE id=?", String.class, dept));
        assertEquals(new java.math.BigDecimal("3.00"), db.queryForObject("SELECT default_credits FROM course_catalog WHERE id=?", java.math.BigDecimal.class, course));
        assertEquals(dept, db.queryForObject("SELECT department_id FROM academic_class WHERE id=?", Long.class, clazz));
        assertEquals("CATALOG-TERM", db.queryForObject("SELECT code FROM academic_term WHERE id=?", String.class, term));
    }

    @Test void termPatchRejectsInvalidYearOrderAndDuplicateYearOrderWithoutMutation() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        Map<String, Object> termBefore = db.queryForMap(
                "SELECT code,name,academic_year,term_order FROM academic_term WHERE id=?", emptyTerm);
        int auditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_UPDATE'", Integer.class, adminId);

        mvc.perform(patch("/api/v1/admin/terms/{id}", emptyTerm).header("Authorization", admin)
                        .contentType("application/json").content("{\"academicYear\":\"2099/2100\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ACADEMIC_YEAR"));
        mvc.perform(patch("/api/v1/admin/terms/{id}", emptyTerm).header("Authorization", admin)
                        .contentType("application/json").content("{\"termOrder\":4}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_TERM_ORDER"));
        mvc.perform(patch("/api/v1/admin/terms/{id}", emptyTerm).header("Authorization", admin)
                        .contentType("application/json").content("{\"academicYear\":\"2099-2100\",\"termOrder\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TERM_ORDER_TAKEN"));

        assertEquals(termBefore, db.queryForMap(
                "SELECT code,name,academic_year,term_order FROM academic_term WHERE id=?", emptyTerm));
        assertEquals(auditsBefore + 3, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_UPDATE'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_UPDATE' AND outcome='FAILURE' AND error_code='INVALID_ACADEMIC_YEAR'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_UPDATE' AND outcome='FAILURE' AND error_code='INVALID_TERM_ORDER'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_UPDATE' AND outcome='FAILURE' AND error_code='TERM_ORDER_TAKEN'", Integer.class, adminId));
    }

    @Test void adminCannotCreateReservedAllTermCode() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        int termRowsBefore = db.queryForObject("SELECT COUNT(*) FROM academic_term", Integer.class);
        int createAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId);

        mvc.perform(post("/api/v1/admin/terms").header("Authorization", admin)
                        .contentType("application/json")
                        .content("{\"code\":\"ALL\",\"name\":\"Reserved All\",\"academicYear\":\"2100-2101\",\"termOrder\":1}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TERM_CODE_RESERVED"));

        assertEquals(termRowsBefore, db.queryForObject("SELECT COUNT(*) FROM academic_term", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM academic_term WHERE UPPER(code)='ALL'", Integer.class));
        assertEquals(createAuditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId));
        assertEquals("FAILURE", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
        assertEquals("TERM_CODE_RESERVED", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test void adminTermCreateRejectsInvalidYearOrderAndDuplicateOrderWithoutMutation() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        int termRowsBefore = db.queryForObject("SELECT COUNT(*) FROM academic_term", Integer.class);
        int createAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId);

        mvc.perform(post("/api/v1/admin/terms").header("Authorization", admin).contentType("application/json")
                        .content("{\"code\":\"BAD-YEAR\",\"name\":\"Bad Year\",\"academicYear\":\"2099/2100\",\"termOrder\":3}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ACADEMIC_YEAR"));
        mvc.perform(post("/api/v1/admin/terms").header("Authorization", admin).contentType("application/json")
                        .content("{\"code\":\"BAD-ORDER\",\"name\":\"Bad Order\",\"academicYear\":\"2100-2101\",\"termOrder\":4}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_TERM_ORDER"));
        mvc.perform(post("/api/v1/admin/terms").header("Authorization", admin).contentType("application/json")
                        .content("{\"code\":\"DUP-ORDER\",\"name\":\"Duplicate Order\",\"academicYear\":\"2099-2100\",\"termOrder\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TERM_ORDER_TAKEN"));
        mvc.perform(post("/api/v1/admin/terms").header("Authorization", admin).contentType("application/json")
                        .content("{\"code\":\"CATALOG-TERM\",\"name\":\"Duplicate Code\",\"academicYear\":\"2101-2102\",\"termOrder\":3}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TERM_CODE_TAKEN"));

        assertEquals(termRowsBefore, db.queryForObject("SELECT COUNT(*) FROM academic_term", Integer.class));
        for (String code : List.of("BAD-YEAR", "BAD-ORDER", "DUP-ORDER")) {
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM academic_term WHERE code=?", Integer.class, code));
        }
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_term WHERE code='CATALOG-TERM'", Integer.class));
        assertEquals(createAuditsBefore + 4, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='INVALID_ACADEMIC_YEAR'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='INVALID_TERM_ORDER'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='TERM_ORDER_TAKEN'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='TERM_CODE_TAKEN'", Integer.class, adminId));
    }

    @Test void concurrentAdminTermCreatesClassifyDuplicateCodeAndYearOrderConflicts() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        int termsBefore = db.queryForObject("SELECT COUNT(*) FROM academic_term", Integer.class);
        int auditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId);
        db.execute("CREATE TRIGGER trg_test_term_create_unique_race BEFORE INSERT ON academic_term FOR EACH ROW "
                + "BEGIN IF NEW.code LIKE 'RACE-%' THEN DO SLEEP(1); END IF; END");
        try {
            List<org.springframework.test.web.servlet.MvcResult> orderResults = raceConcurrentRequests(
                    () -> mvc.perform(post("/api/v1/admin/terms").header("Authorization", admin).contentType("application/json")
                            .content("{\"code\":\"RACE-ORDER-A\",\"name\":\"Race Order A\",\"academicYear\":\"2110-2111\",\"termOrder\":1}")).andReturn(),
                    () -> mvc.perform(post("/api/v1/admin/terms").header("Authorization", admin).contentType("application/json")
                            .content("{\"code\":\"RACE-ORDER-B\",\"name\":\"Race Order B\",\"academicYear\":\"2110-2111\",\"termOrder\":1}")).andReturn());
            List<org.springframework.test.web.servlet.MvcResult> codeResults = raceConcurrentRequests(
                    () -> mvc.perform(post("/api/v1/admin/terms").header("Authorization", admin).contentType("application/json")
                            .content("{\"code\":\"RACE-DUP-CODE\",\"name\":\"Race Code A\",\"academicYear\":\"2111-2112\",\"termOrder\":2}")).andReturn(),
                    () -> mvc.perform(post("/api/v1/admin/terms").header("Authorization", admin).contentType("application/json")
                            .content("{\"code\":\"RACE-DUP-CODE\",\"name\":\"Race Code B\",\"academicYear\":\"2112-2113\",\"termOrder\":2}")).andReturn());

            assertOneSuccessOneConflict(orderResults, "TERM_ORDER_TAKEN");
            assertOneSuccessOneConflict(codeResults, "TERM_CODE_TAKEN");
            assertEquals(termsBefore + 2, db.queryForObject("SELECT COUNT(*) FROM academic_term", Integer.class));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_term WHERE academic_year='2110-2111' AND term_order=1", Integer.class));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_term WHERE code='RACE-DUP-CODE'", Integer.class));
            assertEquals(auditsBefore + 4, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId));
            assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='SUCCESS'", Integer.class, adminId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='TERM_ORDER_TAKEN'", Integer.class, adminId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='TERM_CODE_TAKEN'", Integer.class, adminId));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS trg_test_term_create_unique_race");
        }
    }

    @Test void adminCatalogCreateRejectsInvalidReferencesCoreFieldsAndDuplicateNamesWithoutMutation() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        int departmentRowsBefore = db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class);
        int classRowsBefore = db.queryForObject("SELECT COUNT(*) FROM academic_class", Integer.class);
        int courseRowsBefore = db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class);
        int createAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId);

        mvc.perform(post("/api/v1/admin/classes").header("Authorization", admin).contentType("application/json")
                        .content("{\"name\":\"Invalid Year Class\",\"entryYear\":1899,\"departmentId\":" + dept + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ENTRY_YEAR"));
        mvc.perform(post("/api/v1/admin/classes").header("Authorization", admin).contentType("application/json")
                        .content("{\"name\":\"Missing Department Class\",\"entryYear\":2100,\"departmentId\":999999999}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DEPARTMENT_NOT_FOUND"));
        mvc.perform(post("/api/v1/admin/courses").header("Authorization", admin).contentType("application/json")
                        .content("{\"name\":\"Negative Credit Course\",\"defaultCredits\":-1,\"departmentId\":" + dept + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CREDITS"));
        mvc.perform(post("/api/v1/admin/courses").header("Authorization", admin).contentType("application/json")
                        .content("{\"name\":\"Missing Department Course\",\"defaultCredits\":3,\"departmentId\":999999999}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DEPARTMENT_NOT_FOUND"));
        mvc.perform(post("/api/v1/admin/departments").header("Authorization", admin).contentType("application/json")
                        .content("{\"name\":\"Catalog Department\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEPARTMENT_NAME_TAKEN"));
        mvc.perform(post("/api/v1/admin/classes").header("Authorization", admin).contentType("application/json")
                        .content("{\"name\":\"Catalog Class\",\"entryYear\":2100,\"departmentId\":" + dept2 + "}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CLASS_NAME_TAKEN"));
        mvc.perform(post("/api/v1/admin/courses").header("Authorization", admin).contentType("application/json")
                        .content("{\"name\":\"Catalog Course\",\"defaultCredits\":4,\"departmentId\":" + dept2 + "}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("COURSE_NAME_TAKEN"));

        assertEquals(departmentRowsBefore, db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class));
        assertEquals(classRowsBefore, db.queryForObject("SELECT COUNT(*) FROM academic_class", Integer.class));
        assertEquals(courseRowsBefore, db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_department WHERE name='Catalog Department'", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE name='Catalog Class'", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE name='Catalog Course'", Integer.class));
        for (String name : List.of("Invalid Year Class", "Missing Department Class")) {
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE name=?", Integer.class, name));
        }
        for (String name : List.of("Negative Credit Course", "Missing Department Course")) {
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE name=?", Integer.class, name));
        }
        assertEquals(createAuditsBefore + 7, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='INVALID_ENTRY_YEAR'", Integer.class, adminId));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='DEPARTMENT_NOT_FOUND'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='INVALID_CREDITS'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='DEPARTMENT_NAME_TAKEN'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='CLASS_NAME_TAKEN'", Integer.class, adminId));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='COURSE_NAME_TAKEN'", Integer.class, adminId));
    }

    @Test void concurrentAdminClassCreatesWithTheSameNameReturnOneSuccessAndOneStableConflict() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        String className = "Concurrent Unique Class";
        int classRowsBefore = db.queryForObject("SELECT COUNT(*) FROM academic_class", Integer.class);
        int createAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId);
        db.execute("CREATE TRIGGER trg_test_class_create_unique_race BEFORE INSERT ON academic_class FOR EACH ROW "
                + "BEGIN IF NEW.name='Concurrent Unique Class' THEN DO SLEEP(1); END IF; END");
        try {
            var ready = new CountDownLatch(2);
            var start = new CountDownLatch(1);
            org.springframework.test.web.servlet.MvcResult first;
            org.springframework.test.web.servlet.MvcResult second;
            try (var pool = Executors.newFixedThreadPool(2)) {
                var requestA = pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("first request did not start");
                    return mvc.perform(post("/api/v1/admin/classes").header("Authorization", admin)
                                    .contentType("application/json")
                                    .content("{\"name\":\"" + className + "\",\"entryYear\":2101,\"departmentId\":" + dept + "}"))
                            .andReturn();
                });
                var requestB = pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("second request did not start");
                    return mvc.perform(post("/api/v1/admin/classes").header("Authorization", admin)
                                    .contentType("application/json")
                                    .content("{\"name\":\"" + className + "\",\"entryYear\":2101,\"departmentId\":" + dept + "}"))
                            .andReturn();
                });
                assertTrue(ready.await(5, TimeUnit.SECONDS));
                start.countDown();
                first = requestA.get(12, TimeUnit.SECONDS);
                second = requestB.get(12, TimeUnit.SECONDS);
            }

            List<Integer> statuses = List.of(first.getResponse().getStatus(), second.getResponse().getStatus()).stream().sorted().toList();
            assertEquals(List.of(200, 409), statuses);
            org.springframework.test.web.servlet.MvcResult conflict = first.getResponse().getStatus() == 409 ? first : second;
            assertEquals("CLASS_NAME_TAKEN",
                    com.jayway.jsonpath.JsonPath.parse(conflict.getResponse().getContentAsString()).read("$.code", String.class));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE name=?", Integer.class, className));
            assertEquals(classRowsBefore + 1, db.queryForObject("SELECT COUNT(*) FROM academic_class", Integer.class));
            assertEquals(createAuditsBefore + 2, db.queryForObject(
                    "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='SUCCESS' AND target_type='domain'", Integer.class, adminId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='CLASS_NAME_TAKEN'", Integer.class, adminId));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS trg_test_class_create_unique_race");
        }
    }

    @Test void courseDeleteIsProtectedByTeacherGrantEvenWithoutGradeReferences() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE course_id=?", Integer.class, course));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE course_id=?", Integer.class, course));
        int courseRowsBefore = db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class);
        int grantRowsBefore = db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope", Integer.class);
        int deleteAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_DELETE'", Integer.class);

        mvc.perform(delete("/api/v1/admin/courses/{id}", course).header("Authorization", admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("COURSE_IN_USE"));

        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE id=?", Integer.class, course));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE teacher_account_id=? AND course_id=?",
                Integer.class, teacherId, course));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE course_id=?", Integer.class, course));
        assertEquals(courseRowsBefore, db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class));
        assertEquals(grantRowsBefore, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope", Integer.class));
        assertEquals(deleteAuditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_DELETE'", Integer.class));
        assertEquals("FAILURE", db.queryForObject(
                "SELECT outcome FROM audit_event WHERE actor_id=? AND action='DOMAIN_DELETE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
        assertEquals("COURSE_IN_USE", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='DOMAIN_DELETE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test void concurrentAdminDepartmentAndCourseCreatesMapDuplicateNamesToStableConflicts() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        String departmentName = "Concurrent Unique Department";
        String courseName = "Concurrent Unique Course";
        int departmentsBefore = db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class);
        int coursesBefore = db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class);
        int auditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId);
        db.execute("CREATE TRIGGER trg_test_department_create_unique_race BEFORE INSERT ON academic_department FOR EACH ROW "
                + "BEGIN IF NEW.name='Concurrent Unique Department' THEN DO SLEEP(1); END IF; END");
        db.execute("CREATE TRIGGER trg_test_course_create_unique_race BEFORE INSERT ON course_catalog FOR EACH ROW "
                + "BEGIN IF NEW.name='Concurrent Unique Course' THEN DO SLEEP(1); END IF; END");
        try {
            List<org.springframework.test.web.servlet.MvcResult> departmentResults = raceConcurrentRequests(
                    () -> mvc.perform(post("/api/v1/admin/departments").header("Authorization", admin)
                            .contentType("application/json").content("{\"name\":\"" + departmentName + "\"}")).andReturn(),
                    () -> mvc.perform(post("/api/v1/admin/departments").header("Authorization", admin)
                            .contentType("application/json").content("{\"name\":\"" + departmentName + "\"}")).andReturn());
            List<org.springframework.test.web.servlet.MvcResult> courseResults = raceConcurrentRequests(
                    () -> mvc.perform(post("/api/v1/admin/courses").header("Authorization", admin)
                            .contentType("application/json").content("{\"name\":\"" + courseName + "\",\"defaultCredits\":3,\"departmentId\":" + dept + "}")).andReturn(),
                    () -> mvc.perform(post("/api/v1/admin/courses").header("Authorization", admin)
                            .contentType("application/json").content("{\"name\":\"" + courseName + "\",\"defaultCredits\":3,\"departmentId\":" + dept + "}")).andReturn());

            assertOneSuccessOneConflict(departmentResults, "DEPARTMENT_NAME_TAKEN");
            assertOneSuccessOneConflict(courseResults, "COURSE_NAME_TAKEN");
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_department WHERE name=?", Integer.class, departmentName));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE name=?", Integer.class, courseName));
            assertEquals(departmentsBefore + 1, db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class));
            assertEquals(coursesBefore + 1, db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class));
            assertEquals(auditsBefore + 4, db.queryForObject(
                    "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE'", Integer.class, adminId));
            assertEquals(2, db.queryForObject(
                    "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='SUCCESS'", Integer.class, adminId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='DEPARTMENT_NAME_TAKEN'", Integer.class, adminId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_CREATE' AND outcome='FAILURE' AND error_code='COURSE_NAME_TAKEN'", Integer.class, adminId));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS trg_test_department_create_unique_race");
            db.execute("DROP TRIGGER IF EXISTS trg_test_course_create_unique_race");
        }
    }

    private List<org.springframework.test.web.servlet.MvcResult> raceConcurrentRequests(
            java.util.concurrent.Callable<org.springframework.test.web.servlet.MvcResult> first,
            java.util.concurrent.Callable<org.springframework.test.web.servlet.MvcResult> second) throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var requestA = pool.submit(() -> { ready.countDown(); if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("first request did not start"); return first.call(); });
            var requestB = pool.submit(() -> { ready.countDown(); if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("second request did not start"); return second.call(); });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return List.of(requestA.get(12, TimeUnit.SECONDS), requestB.get(12, TimeUnit.SECONDS));
        }
    }

    private static void assertOneSuccessOneConflict(List<org.springframework.test.web.servlet.MvcResult> results, String expectedCode) throws Exception {
        List<Integer> statuses = results.stream().map(result -> result.getResponse().getStatus()).sorted().toList();
        assertEquals(List.of(200, 409), statuses);
        var conflict = results.stream().filter(result -> result.getResponse().getStatus() == 409).findFirst().orElseThrow();
        assertEquals(expectedCode, com.jayway.jsonpath.JsonPath.parse(conflict.getResponse().getContentAsString()).read("$.code", String.class));
    }

    @Test void departmentDeleteIsProtectedByItsOnlyCourseReference() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));

        db.update("INSERT INTO academic_department(name) VALUES('Class Ref Only Department')");
        long classOnlyDepartment = db.queryForObject(
                "SELECT id FROM academic_department WHERE name='Class Ref Only Department'", Long.class);
        db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES('Class Ref Only Class',2097,?)", classOnlyDepartment);
        long classOnlyClass = db.queryForObject(
                "SELECT id FROM academic_class WHERE name='Class Ref Only Class'", Long.class);
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE department_id=?", Integer.class, classOnlyDepartment));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE department_id=?", Integer.class, classOnlyDepartment));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE department_id=?", Integer.class, classOnlyDepartment));

        mvc.perform(delete("/api/v1/admin/departments/{id}", classOnlyDepartment).header("Authorization", admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEPARTMENT_IN_USE"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_department WHERE id=?", Integer.class, classOnlyDepartment));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE id=? AND department_id=?",
                Integer.class, classOnlyClass, classOnlyDepartment));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE class_id=?", Integer.class, classOnlyClass));
        assertEquals("DEPARTMENT_IN_USE", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='DOMAIN_DELETE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
        mvc.perform(delete("/api/v1/admin/classes/{id}", classOnlyClass).header("Authorization", admin))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/admin/departments/{id}", classOnlyDepartment).header("Authorization", admin))
                .andExpect(status().isOk());

        mvc.perform(delete("/api/v1/admin/classes/{id}", emptyClass).header("Authorization", admin))
                .andExpect(status().isOk());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE department_id=?", Integer.class, dept2));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE department_id=?", Integer.class, dept2));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE department_id=?", Integer.class, dept2));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM grade_record g JOIN course_catalog c ON c.id=g.course_id WHERE c.department_id=?", Integer.class, dept2));
        int departmentsBeforeDelete = db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class);
        int coursesBeforeDelete = db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class);
        int deleteAuditsBefore = db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_DELETE'", Integer.class);

        mvc.perform(delete("/api/v1/admin/departments/{id}", dept2).header("Authorization", admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEPARTMENT_IN_USE"));

        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_department WHERE id=?", Integer.class, dept2));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE id=? AND department_id=?", Integer.class, emptyCourse, dept2));
        assertEquals(departmentsBeforeDelete, db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class));
        assertEquals(coursesBeforeDelete, db.queryForObject("SELECT COUNT(*) FROM course_catalog", Integer.class));
        assertEquals(deleteAuditsBefore + 1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_DELETE'", Integer.class));
        assertEquals("DEPARTMENT_IN_USE", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='DOMAIN_DELETE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));

        mvc.perform(delete("/api/v1/admin/courses/{id}", emptyCourse).header("Authorization", admin))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/admin/departments/{id}", dept2).header("Authorization", admin))
                .andExpect(status().isOk());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM academic_department WHERE id=?", Integer.class, dept2));
    }

    @Test void departmentDeleteIsProtectedByStudentProfileReferenceWithoutClassOrCourseRows() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        db.update("INSERT INTO academic_department(name) VALUES('Student Ref Only Department')");
        long studentOnlyDepartment = db.queryForObject(
                "SELECT id FROM academic_department WHERE name='Student Ref Only Department'", Long.class);
        db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES('Student Ref Only Class',2096,?)", studentOnlyDepartment);
        long studentOnlyClass = db.queryForObject(
                "SELECT id FROM academic_class WHERE name='Student Ref Only Class'", Long.class);
        db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES('catalog-dept-only-student','Dept Only Student',?,?, 'Testing')",
                studentOnlyDepartment, studentOnlyClass);
        long studentOnlyProfile = db.queryForObject(
                "SELECT id FROM student_profile WHERE student_no='catalog-dept-only-student'", Long.class);
        int departmentRowsBefore = db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class);
        int studentRowsBefore = db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class);
        int deleteAuditsBefore = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_DELETE'", Integer.class);
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE department_id=?", Integer.class, studentOnlyDepartment));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE department_id=?", Integer.class, studentOnlyDepartment));

        mvc.perform(delete("/api/v1/admin/departments/{id}", studentOnlyDepartment).header("Authorization", admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEPARTMENT_IN_USE"));

        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_department WHERE id=?", Integer.class, studentOnlyDepartment));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=? AND department_id=?", Integer.class,
                studentOnlyProfile, studentOnlyDepartment));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE id=? AND department_id=?", Integer.class,
                studentOnlyClass, studentOnlyDepartment));
        assertEquals(departmentRowsBefore, db.queryForObject("SELECT COUNT(*) FROM academic_department", Integer.class));
        assertEquals(studentRowsBefore, db.queryForObject("SELECT COUNT(*) FROM student_profile", Integer.class));
        assertEquals(deleteAuditsBefore + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_DELETE'", Integer.class));
        assertEquals("DEPARTMENT_IN_USE", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='DOMAIN_DELETE' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, adminId));
    }

    @Test void concurrentCourseDeleteAndTeacherScopeReplacementSerializeWithoutOrphanGrant() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        long secondCourse = db.queryForObject("SELECT id FROM course_catalog WHERE id<>? ORDER BY id LIMIT 1", Long.class, course);
        db.update("INSERT IGNORE INTO teacher_course_scope(teacher_account_id,course_id) VALUES(?,?)", teacherId, secondCourse);
        db.execute("CREATE TRIGGER trg_test_course_delete_pause BEFORE DELETE ON course_catalog FOR EACH ROW "
                + "BEGIN IF OLD.id=" + course + " THEN DO SLEEP(1); END IF; END");
        try {
            var ready = new CountDownLatch(2);
            var start = new CountDownLatch(1);
            org.springframework.test.web.servlet.MvcResult deleteResult;
            org.springframework.test.web.servlet.MvcResult replaceResult;
            try (var pool = Executors.newFixedThreadPool(2)) {
                var deletion = pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("delete request did not start");
                    return mvc.perform(delete("/api/v1/admin/courses/{id}", course).header("Authorization", admin)).andReturn();
                });
                var replacement = pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("scope request did not start");
                    return mvc.perform(put("/api/v1/admin/accounts/{id}/course-scope", teacherId)
                                    .header("Authorization", admin).contentType("application/json")
                                    .content("{\"courseIds\":[" + course + "," + secondCourse + "]}"))
                            .andReturn();
                });
                assertEquals(true, ready.await(5, TimeUnit.SECONDS));
                start.countDown();
                deleteResult = deletion.get(12, TimeUnit.SECONDS);
                replaceResult = replacement.get(12, TimeUnit.SECONDS);
            }

            int deleteStatus = deleteResult.getResponse().getStatus();
            int replaceStatus = replaceResult.getResponse().getStatus();
            boolean courseExists = db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE id=?", Integer.class, course) == 1;
            int references = db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope WHERE course_id=?", Integer.class, course);

            if (deleteStatus == 409 && replaceStatus == 200) {
                assertEquals(1, references, "scope replacement committed before delete checked references");
                assertEquals("COURSE_IN_USE", com.jayway.jsonpath.JsonPath.parse(deleteResult.getResponse().getContentAsString()).read("$.code", String.class));
            } else {
                assertEquals(200, deleteStatus, deleteResult.getResponse().getContentAsString());
                assertEquals(400, replaceStatus, replaceResult.getResponse().getContentAsString());
                assertEquals("SCOPE_TARGET_NOT_FOUND", com.jayway.jsonpath.JsonPath.parse(replaceResult.getResponse().getContentAsString()).read("$.code", String.class));
                assertEquals(0, references, "scope replacement must not leave a grant to a deleted course");
                assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM teacher_course_scope x LEFT JOIN course_catalog c ON c.id=x.course_id WHERE c.id IS NULL", Integer.class));
            }
            assertEquals(courseExists ? 1 : 0, db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE id=?", Integer.class, course));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND outcome='SUCCESS'", Integer.class, adminId));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_DELETE' AND outcome=?", Integer.class, adminId, deleteStatus == 200 ? "SUCCESS" : "FAILURE"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS trg_test_course_delete_pause");
        }
    }

    @Test void concurrentClassDeleteAndCounselorScopeReplacementSerializeWithoutOrphanGrant() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        db.execute("CREATE TRIGGER trg_test_class_delete_pause BEFORE DELETE ON academic_class FOR EACH ROW "
                + "BEGIN IF OLD.id=" + emptyClass + " THEN DO SLEEP(1); END IF; END");
        try {
            var ready = new CountDownLatch(2);
            var start = new CountDownLatch(1);
            org.springframework.test.web.servlet.MvcResult deleteResult;
            org.springframework.test.web.servlet.MvcResult replaceResult;
            try (var pool = Executors.newFixedThreadPool(2)) {
                var deletion = pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("class delete request did not start");
                    return mvc.perform(delete("/api/v1/admin/classes/{id}", emptyClass).header("Authorization", admin)).andReturn();
                });
                var replacement = pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("class scope request did not start");
                    return mvc.perform(put("/api/v1/admin/accounts/{id}/class-scope", counselorId)
                                    .header("Authorization", admin).contentType("application/json")
                                    .content("{\"classIds\":[" + emptyClass + "," + clazz + "]}"))
                            .andReturn();
                });
                assertTrue(ready.await(5, TimeUnit.SECONDS));
                start.countDown();
                deleteResult = deletion.get(12, TimeUnit.SECONDS);
                replaceResult = replacement.get(12, TimeUnit.SECONDS);
            }

            int deleteStatus = deleteResult.getResponse().getStatus();
            int replaceStatus = replaceResult.getResponse().getStatus();
            boolean classExists = db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE id=?", Integer.class, emptyClass) == 1;
            int references = db.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=? AND class_id=?",
                    Integer.class, counselorId, emptyClass);

            if (deleteStatus == 409 && replaceStatus == 200) {
                assertEquals("CLASS_IN_USE", com.jayway.jsonpath.JsonPath.parse(deleteResult.getResponse().getContentAsString()).read("$.code", String.class));
                assertEquals(1, references, "scope replacement committed before delete checked references");
            } else {
                assertEquals(200, deleteStatus, deleteResult.getResponse().getContentAsString());
                assertEquals(400, replaceStatus, replaceResult.getResponse().getContentAsString());
                assertEquals("SCOPE_TARGET_NOT_FOUND", com.jayway.jsonpath.JsonPath.parse(replaceResult.getResponse().getContentAsString()).read("$.code", String.class));
                assertEquals(0, references, "scope replacement must not leave a grant to a deleted class");
                assertEquals(0, db.queryForObject(
                        "SELECT COUNT(*) FROM staff_class_scope s LEFT JOIN academic_class c ON c.id=s.class_id WHERE c.id IS NULL",
                        Integer.class));
            }
            assertEquals(classExists ? 1 : 0, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE id=?", Integer.class, emptyClass));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='SCOPE_REPLACE' AND target_id=?",
                    Integer.class, adminId, Long.toString(counselorId)));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='DOMAIN_DELETE' AND outcome=?",
                    Integer.class, adminId, deleteStatus == 200 ? "SUCCESS" : "FAILURE"));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS trg_test_class_delete_pause");
        }
    }

    @Test void referencedCatalogDeleteReturnsConflictAndLeavesEveryRow() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        db.update("INSERT INTO grade_record(student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) VALUES(?,?,?,3,'EXAM',90,4,?)",
                student, course, term, adminId);
        mvc.perform(delete("/api/v1/admin/departments/{id}", dept).header("Authorization", admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEPARTMENT_IN_USE"));
        mvc.perform(delete("/api/v1/admin/classes/{id}", clazz).header("Authorization", admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CLASS_IN_USE"));
        mvc.perform(delete("/api/v1/admin/courses/{id}", course).header("Authorization", admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("COURSE_IN_USE"));
        mvc.perform(delete("/api/v1/admin/terms/{id}", term).header("Authorization", admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TERM_IN_USE"));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_department WHERE id=?", Integer.class, dept));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE id=?", Integer.class, clazz));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE id=?", Integer.class, course));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_term WHERE id=?", Integer.class, term));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM grade_record WHERE student_id=? AND course_id=? AND term_id=?", Integer.class, student, course, term));
        assertEquals(4, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_DELETE' AND outcome='FAILURE'", Integer.class));
    }

    @Test void unreferencedCatalogRowsCanBeDeleted() throws Exception {
        String admin = auth(token(adminId, "catalog-admin", "ADMIN"));
        mvc.perform(delete("/api/v1/admin/classes/{id}", emptyClass).header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.deleted").value(true));
        mvc.perform(delete("/api/v1/admin/courses/{id}", emptyCourse).header("Authorization", admin))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/admin/terms/{id}", emptyTerm).header("Authorization", admin))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/admin/departments/{id}", dept2).header("Authorization", admin))
                .andExpect(status().isOk());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM academic_department WHERE id=?", Integer.class, dept2));
        assertEquals(4, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_DELETE' AND outcome='SUCCESS'", Integer.class));
        assertEquals(4, db.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='DOMAIN_DELETE' AND actor_id=? AND outcome='SUCCESS'", Integer.class, adminId));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE id=?", Integer.class, emptyClass));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM course_catalog WHERE id=?", Integer.class, emptyCourse));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM academic_term WHERE id=?", Integer.class, emptyTerm));

        mvc.perform(delete("/api/v1/admin/classes/{id}", clazz)
                        .header("Authorization", auth(token(teacherId, "catalog-teacher", "TEACHER"))))
                .andExpect(status().isForbidden());
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM academic_class WHERE id=?", Integer.class, clazz));
    }
}
