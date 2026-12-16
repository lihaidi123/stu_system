package edu.stusystem.service.common.identity;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import edu.stusystem.service.common.identity.AtomicRateLimitService;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".*stu_stage4_test.*")
class AuthLoginMySqlTest {
    private static final String URL = System.getenv("MYSQL_TEST_URL");
    private static final String GUARD = "jdbc:mysql://[^/]+/stu_stage4_test(?:_[A-Za-z0-9]+)*(?:\\?.*)?";
    private static final String REDIS_HOST = System.getenv().getOrDefault("REDIS_TEST_HOST", "127.0.0.1");
    private static final String REDIS_PORT = System.getenv().getOrDefault("REDIS_TEST_PORT", "6379");

    @org.springframework.test.context.DynamicPropertySource
    static void configure(org.springframework.test.context.DynamicPropertyRegistry registry) {
        if (URL == null || !URL.matches(GUARD)) throw new IllegalStateException("Dedicated Stage 4 schema required");
        registry.add("spring.datasource.url", () -> URL);
        registry.add("spring.datasource.username", () -> System.getenv("MYSQL_TEST_USERNAME"));
        registry.add("spring.datasource.password", () -> System.getenv("MYSQL_TEST_PASSWORD"));
        registry.add("spring.data.redis.host", () -> REDIS_HOST);
        registry.add("spring.data.redis.port", () -> REDIS_PORT);
        registry.add("security.jwt.secret", () -> "password-login-integration-secret-at-least-32-bytes");
    }

    @Autowired JdbcTemplate db;
    @Autowired PasswordEncoder passwords;
    @Autowired StringRedisTemplate redis;
    @Autowired AtomicRateLimitService rateLimits;
    @Autowired MockMvc mvc;
    private final ObjectMapper json = new ObjectMapper();
    private long accountId;
    private String username;
    private String password;
    private final List<String> loginPeerKeys = new ArrayList<>();
    private final List<Long> supplementalAccountIds = new ArrayList<>();
    private final List<Long> supplementalProfileIds = new ArrayList<>();
    private final List<Long> supplementalClassIds = new ArrayList<>();
    private final List<Long> supplementalDepartmentIds = new ArrayList<>();
    private String peerAddress;

    @org.junit.jupiter.api.BeforeEach
    void createUniqueSyntheticAccount() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        username = "login" + suffix;
        password = "Login!Pass234";
        peerAddress = "198.51.100." + (1 + Integer.parseInt(suffix.substring(0, 2), 16) % 254);
        loginPeerKeys.add(loginPeerKey(peerAddress));
        redis.delete(loginPeerKeys);
        String businessNo = "C" + suffix;
        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES(?,?,?,?, 'TEACHER')",
                businessNo, username, passwords.encode(password), "Synthetic Login Account");
        accountId = db.queryForObject("SELECT id FROM iam_account WHERE username=?", Long.class, username);
    }

    @AfterEach
    void removeFixture() {
        for (long supplementalId : supplementalAccountIds) {
            db.update("UPDATE student_profile SET account_id=NULL WHERE account_id=?", supplementalId);
            db.update("UPDATE iam_account SET student_id=NULL WHERE id=?", supplementalId);
            db.update("DELETE FROM audit_event WHERE actor_id=?", supplementalId);
            db.update("DELETE FROM token_revocation WHERE account_id=?", supplementalId);
            db.update("DELETE FROM iam_account WHERE id=?", supplementalId);
        }
        for (long profileId : supplementalProfileIds) db.update("DELETE FROM student_profile WHERE id=?", profileId);
        for (long classId : supplementalClassIds) db.update("DELETE FROM academic_class WHERE id=?", classId);
        for (long departmentId : supplementalDepartmentIds) db.update("DELETE FROM academic_department WHERE id=?", departmentId);
        if (accountId > 0) {
            db.update("DELETE FROM audit_event WHERE actor_id=?", accountId);
            db.update("DELETE FROM iam_account WHERE id=?", accountId);
            String prefix = "auth:login:account:" + accountId + ":";
            redis.delete(List.of(prefix + "failures", prefix + "locked"));
        }
        if (!loginPeerKeys.isEmpty()) redis.delete(loginPeerKeys);
    }

    @Test
    void passwordLoginAndAccountFailureLockoutRemainActiveWithoutCaptcha() {
        Map<?, ?> success = login(password);
        assertEquals(200, success.get("status"));
        Map<?, ?> data = (Map<?, ?>) success.get("data");
        assertNotNull(data.get("token"));
        assertEquals(false, data.get("mustChangePassword"));
        assertEquals(1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AUTH_LOGIN' AND outcome='SUCCESS' AND error_code IS NULL",
                Integer.class, accountId));
        var successAudit = db.queryForMap(
                "SELECT actor_name, role, target_type, target_id, error_code FROM audit_event WHERE actor_id=? AND action='AUTH_LOGIN' ORDER BY id DESC LIMIT 1",
                accountId);
        assertEquals("Synthetic Login Account", successAudit.get("actor_name"));
        assertEquals("TEACHER", successAudit.get("role"));
        assertEquals("account", successAudit.get("target_type"));
        assertNull(successAudit.get("target_id"));
        assertNull(successAudit.get("error_code"));
        String persistedAudit = db.queryForObject(
                "SELECT CONCAT_WS('|', actor_name, role, action, target_type, COALESCE(target_id,''), outcome, COALESCE(error_code,''), trace_id) FROM audit_event WHERE actor_id=? AND action='AUTH_LOGIN' ORDER BY id DESC LIMIT 1",
                String.class, accountId);
        assertFalse(persistedAudit.contains(password));
        assertFalse(persistedAudit.contains(data.get("token").toString()));

        long unknownIdentifierAudits = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id IS NULL AND action='AUTH_LOGIN' AND outcome='FAILURE' AND error_code='INVALID_CREDENTIALS'",
                Long.class);
        assertEquals(401, login(password, "unknown-" + username).get("status"));
        assertEquals(unknownIdentifierAudits + 1, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id IS NULL AND action='AUTH_LOGIN' AND outcome='FAILURE' AND error_code='INVALID_CREDENTIALS'",
                Long.class));

        long initialFailureEvents = db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AUTH_LOGIN' AND outcome='FAILURE'",
                Long.class, accountId);
        for (int i = 0; i < 4; i++) {
            assertEquals(401, login("Wrong!Pass234").get("status"));
        }
        assertEquals(initialFailureEvents + 4, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AUTH_LOGIN' AND outcome='FAILURE'",
                Long.class, accountId));
        assertEquals("INVALID_CREDENTIALS", db.queryForObject(
                "SELECT error_code FROM audit_event WHERE actor_id=? AND action='AUTH_LOGIN' AND outcome='FAILURE' ORDER BY id DESC LIMIT 1",
                String.class, accountId));
        assertEquals(401, login("Wrong!Pass234").get("status"));
        assertTrue(rateLimits.isLimited(loginLockKey()));
        assertEquals(initialFailureEvents + 5, db.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AUTH_LOGIN' AND outcome='FAILURE'",
                Long.class, accountId));
        assertEquals(401, login(password).get("status"));
        assertTrue(rateLimits.isLimited(loginLockKey()));
    }

    @Test
    void passwordLoginAuthenticatesEveryRoleAndReturnsCurrentIdentity() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Map<String, Long> accountIds = new java.util.LinkedHashMap<>();
        Map<String, String> usernames = new java.util.LinkedHashMap<>();
        Map<String, String> credentials = new java.util.LinkedHashMap<>();
        List<Long> createdAccountIds = new ArrayList<>();
        Long departmentId = null;
        Long classId = null;
        Long studentProfileId = null;
        Long studentAccountId = null;
        accountIds.put("TEACHER", accountId);
        usernames.put("TEACHER", username);
        credentials.put("TEACHER", password);
        String generatedPassword = "Role!LoginPass234";

        try {
            db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES(?,?,?,?, 'ADMIN')",
                    "ROLE-ADMIN-" + suffix, "role-admin-" + suffix, passwords.encode(generatedPassword), "Role Matrix Admin");
            long adminId = db.queryForObject("SELECT id FROM iam_account WHERE username=?", Long.class, "role-admin-" + suffix);
            createdAccountIds.add(adminId);
            accountIds.put("ADMIN", adminId);
            supplementalAccountIds.add(adminId);
            usernames.put("ADMIN", "role-admin-" + suffix);
            credentials.put("ADMIN", generatedPassword);

            db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES(?,?,?,?, 'COUNSELOR')",
                    "ROLE-COUN-" + suffix, "role-coun-" + suffix, passwords.encode(generatedPassword), "Role Matrix Counselor");
            long counselorId = db.queryForObject("SELECT id FROM iam_account WHERE username=?", Long.class, "role-coun-" + suffix);
            createdAccountIds.add(counselorId);
            accountIds.put("COUNSELOR", counselorId);
            supplementalAccountIds.add(counselorId);
            usernames.put("COUNSELOR", "role-coun-" + suffix);
            credentials.put("COUNSELOR", generatedPassword);

            db.update("INSERT INTO academic_department(name) VALUES(?)", "Role Matrix Department " + suffix);
            departmentId = db.queryForObject("SELECT id FROM academic_department WHERE name=?", Long.class,
                    "Role Matrix Department " + suffix);
            supplementalDepartmentIds.add(departmentId);
            db.update("INSERT INTO academic_class(name,entry_year,department_id) VALUES(?,?,?)",
                    "Role Matrix Class " + suffix, 2099, departmentId);
            classId = db.queryForObject("SELECT id FROM academic_class WHERE name=?", Long.class,
                    "Role Matrix Class " + suffix);
            supplementalClassIds.add(classId);
            db.update("INSERT INTO student_profile(student_no,full_name,department_id,class_id,major) VALUES(?,?,?,?,?)",
                    "ROLE-STU-" + suffix, "Role Matrix Student", departmentId, classId, "Testing");
            studentProfileId = db.queryForObject("SELECT id FROM student_profile WHERE student_no=?", Long.class,
                    "ROLE-STU-" + suffix);
            supplementalProfileIds.add(studentProfileId);
            db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role,student_id) VALUES(?,?,?,?, 'STUDENT',?)",
                    "ROLE-STU-" + suffix, "role-stu-" + suffix, passwords.encode(generatedPassword), "Role Matrix Student", studentProfileId);
            studentAccountId = db.queryForObject("SELECT id FROM iam_account WHERE username=?", Long.class,
                    "role-stu-" + suffix);
            createdAccountIds.add(studentAccountId);
            supplementalAccountIds.add(studentAccountId);
            accountIds.put("STUDENT", studentAccountId);
            db.update("UPDATE student_profile SET account_id=? WHERE id=?", studentAccountId, studentProfileId);
            usernames.put("STUDENT", "role-stu-" + suffix);
            credentials.put("STUDENT", generatedPassword);

            int successAuditsBefore = db.queryForObject(
                    "SELECT COUNT(*) FROM audit_event WHERE action='AUTH_LOGIN' AND outcome='SUCCESS'", Integer.class);
            for (String role : List.of("ADMIN", "TEACHER", "COUNSELOR", "STUDENT")) {
                Map<?, ?> response = login(credentials.get(role), usernames.get(role));
                assertEquals(200, response.get("status"), role);
                Map<?, ?> data = (Map<?, ?>) response.get("data");
                assertNotNull(data.get("token"), role);
                assertEquals(false, data.get("mustChangePassword"), role);
                Map<?, ?> user = (Map<?, ?>) data.get("user");
                assertEquals(role, user.get("role"), role);
                assertEquals(Long.toString(accountIds.get(role)), user.get("id"), role);
                assertFalse(data.toString().contains(credentials.get(role)), role);
                assertEquals(1, db.queryForObject(
                        "SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='AUTH_LOGIN' AND outcome='SUCCESS' AND error_code IS NULL",
                        Integer.class, accountIds.get(role)));
                String auditText = db.queryForObject(
                        "SELECT CONCAT_WS('|',actor_name,role,action,target_type,COALESCE(target_id,''),outcome,COALESCE(error_code,''),trace_id) FROM audit_event WHERE actor_id=? AND action='AUTH_LOGIN' ORDER BY id DESC LIMIT 1",
                        String.class, accountIds.get(role));
                assertFalse(auditText.contains(credentials.get(role)), role);
                assertFalse(auditText.contains(data.get("token").toString()), role);
            }
            assertEquals(successAuditsBefore + 4, db.queryForObject(
                    "SELECT COUNT(*) FROM audit_event WHERE action='AUTH_LOGIN' AND outcome='SUCCESS'", Integer.class));
            loginPeerKeys.add(loginPeerKey(peerAddress));
        } finally {
            if (studentProfileId != null) {
                db.update("UPDATE iam_account SET student_id=NULL WHERE id=?", studentAccountId);
                db.update("UPDATE student_profile SET account_id=NULL WHERE id=?", studentProfileId);
            }
            for (long id : createdAccountIds) db.update("DELETE FROM iam_account WHERE id=?", id);
            if (studentProfileId != null) db.update("DELETE FROM student_profile WHERE id=?", studentProfileId);
            if (classId != null) db.update("DELETE FROM academic_class WHERE id=?", classId);
            if (departmentId != null) db.update("DELETE FROM academic_department WHERE id=?", departmentId);
        }
    }

    @Test
    void loginResponseIdentifiesTemporaryCredentialAndRequiresFirstPasswordChange() {
        db.update("UPDATE iam_account SET must_change_password=TRUE WHERE id=?", accountId);
        Map<?, ?> response = login(password);
        assertEquals(200, response.get("status"));
        Map<?, ?> data = (Map<?, ?>) response.get("data");
        assertEquals(true, data.get("mustChangePassword"));
        assertEquals(true, ((Map<?, ?>) data.get("user")).get("mustChangePassword"));
    }

    @Test
    void loginRequestLimitUsesPeerAddressAndIgnoresForwardedAddressHeaders() throws Exception {
        String peerAddress = "198.51.100.41";
        String secondPeerAddress = "198.51.100.42";
        String peerRateKey = loginPeerKey(peerAddress);
        String secondPeerRateKey = loginPeerKey(secondPeerAddress);
        loginPeerKeys.add(peerRateKey);
        loginPeerKeys.add(secondPeerRateKey);
        redis.delete(List.of(peerRateKey, secondPeerRateKey));

        for (int request = 0; request < 60; request++) {
            Map<?, ?> response = login(password, username, peerAddress,
                    "203.0.113." + request, "for=203.0.113." + request);
            assertEquals(200, response.get("status"));
        }

        Map<?, ?> limited = login(password, username, peerAddress, "192.0.2.99", "for=192.0.2.99");
        assertEquals(429, limited.get("status"));
        assertEquals("LOGIN_RATE_LIMITED", limited.get("code"));

        Map<?, ?> otherPeer = login(password, username, secondPeerAddress, peerAddress, "for=" + peerAddress);
        assertEquals(200, otherPeer.get("status"));
        assertEquals("61", redis.opsForValue().get(peerRateKey));
        assertEquals("1", redis.opsForValue().get(secondPeerRateKey));
    }

    private String loginLockKey() {
        return "auth:login:account:" + accountId + ":locked";
    }

    private static String loginPeerKey(String address) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(address.getBytes(StandardCharsets.UTF_8));
        return "auth:login:peer:" + HexFormat.of().formatHex(digest);
    }

    private Map<?, ?> login(String suppliedPassword) {
        return login(suppliedPassword, username);
    }

    private Map<?, ?> login(String suppliedPassword, String identifier) {
        return login(suppliedPassword, identifier, peerAddress, "", "");
    }

    private Map<?, ?> login(String suppliedPassword, String identifier, String remoteAddress,
                            String forwardedAddress, String forwarded) {
        try {
            var request = post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .with(r -> { r.setRemoteAddr(remoteAddress); return r; })
                    .content(json.writeValueAsBytes(Map.of("identifier", identifier, "password", suppliedPassword)));
            if (!forwardedAddress.isBlank()) request.header("X-Forwarded-For", forwardedAddress);
            if (!forwarded.isBlank()) request.header("Forwarded", forwarded);
            var result = mvc.perform(request)
                    .andReturn();
            Map<?, ?> body = result.getResponse().getContentAsString().isBlank() ? Map.of()
                    : json.readValue(result.getResponse().getContentAsString(), Map.class);
            Object data = body.get("data");
            Object code = body.get("code");
            return Map.of("status", result.getResponse().getStatus(), "data", data == null ? Map.of() : data,
                    "code", code == null ? "" : code);
        } catch (Exception failure) {
            throw new AssertionError("Login request failed", failure);
        }
    }
}
