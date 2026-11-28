package edu.stusystem.mapper.identity;

import edu.stusystem.entity.identity.AccountLogin;
import edu.stusystem.entity.identity.AccountLoginState;
import edu.stusystem.entity.identity.LockedAccount;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.mapper.identity.IdentityRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class JdbcIdentityRepository implements IdentityRepository {
    private final JdbcTemplate jdbc;

    public JdbcIdentityRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AccountLogin> findLoginCandidates(String identifier) {
        return jdbc.query("SELECT id,username,password_hash,real_name,role,status,auth_version,student_id FROM iam_account WHERE LOWER(username)=? OR LOWER(business_no)=?",
                (rs, row) -> login(rs), identifier, identifier);
    }

    @Override
    public Optional<CurrentUser> findActiveUser(long accountId) {
        return jdbc.query("SELECT id,username,real_name,role,auth_version,student_id FROM iam_account WHERE id=? AND status='ACTIVE'",
                (rs, row) -> currentUser(rs), accountId).stream().findFirst();
    }

    @Override
    public boolean isCredentialCurrent(long accountId, long authVersion, String jti) {
        Integer valid = jdbc.queryForObject("SELECT COUNT(*) FROM iam_account a WHERE a.id=? AND a.status='ACTIVE' AND a.auth_version=? AND NOT EXISTS (SELECT 1 FROM token_revocation r WHERE r.jti=?)",
                Integer.class, accountId, authVersion, jti);
        return valid != null && valid == 1;
    }

    @Override
    public Optional<CurrentUser> findCurrentCredential(long accountId, long authVersion, String role, String jti) {
        return jdbc.query("SELECT a.id,a.username,a.real_name,a.role,a.auth_version,a.student_id FROM iam_account a " +
                        "WHERE a.id=? AND a.status='ACTIVE' AND a.auth_version=? AND a.role=? " +
                        "AND NOT EXISTS (SELECT 1 FROM token_revocation r WHERE r.jti=?)",
                (rs, row) -> currentUser(rs), accountId, authVersion, role, jti).stream().findFirst();
    }

    @Override
    public AccountLoginState findLoginState(long accountId) {
        return jdbc.query("SELECT password_hash,status FROM iam_account WHERE id=?", (rs, row) ->
                new AccountLoginState(rs.getString("password_hash"), rs.getString("status")), accountId).stream()
                .findFirst().orElse(null);
    }
    @Override public String findActivePasswordHash(long accountId) {
        return jdbc.queryForObject("SELECT password_hash FROM iam_account WHERE id=? AND status='ACTIVE'", String.class, accountId);
    }
    @Override public String findPasswordHash(long accountId) {
        return jdbc.queryForObject("SELECT password_hash FROM iam_account WHERE id=?", String.class, accountId);
    }

    @Override
    public Optional<Map<String, Object>> findProfile(long accountId) {
        return jdbc.query("SELECT a.id,a.business_no,a.username,a.real_name,a.email,a.phone,a.role,a.status,a.student_id,a.created_at,v.id avatar_id FROM iam_account a LEFT JOIN avatar_asset v ON v.owner_account_id=a.id WHERE a.id=?",
                (rs, row) -> {
                    Map<String, Object> result = new LinkedHashMap<>();
                    result.put("id", rs.getLong("id"));
                    result.put("business_no", rs.getString("business_no"));
                    result.put("username", rs.getString("username"));
                    result.put("real_name", rs.getString("real_name"));
                    result.put("email", rs.getString("email"));
                    result.put("phone", rs.getString("phone"));
                    result.put("role", rs.getString("role"));
                    result.put("status", rs.getString("status"));
                    result.put("student_id", nullSafeLong(rs, "student_id"));
                    result.put("created_at", rs.getTimestamp("created_at"));
                    result.put("avatar_id", nullSafeLong(rs, "avatar_id"));
                    return result;
                }, accountId).stream().filter(row -> "ACTIVE".equals(row.get("status"))).findFirst();
    }

    @Override
    public Optional<LockedAccount> lockAccount(long accountId) {
        return jdbc.query("SELECT id,role,status,username,student_id,email,phone FROM iam_account WHERE id=? FOR UPDATE",
                (rs, row) -> new LockedAccount(rs.getLong("id"), rs.getString("role"), rs.getString("status"),
                        rs.getString("username"), nullSafeLong(rs, "student_id"), rs.getString("email"), rs.getString("phone")), accountId)
                .stream().findFirst();
    }

    @Override public boolean usernameTaken(long id, String username) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM iam_account WHERE id<>? AND (LOWER(username)=? OR LOWER(business_no)=?)", Integer.class, id, username, username);
        return count != null && count > 0;
    }
    @Override public boolean emailTaken(long id, String email) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM iam_account WHERE id<>? AND email=?", Integer.class, id, email);
        return count != null && count > 0;
    }
    @Override public boolean phoneTaken(long id, String phone) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM iam_account WHERE id<>? AND phone=?", Integer.class, id, phone);
        return count != null && count > 0;
    }
    @Override public void updateUsername(long id, String username) {
        jdbc.update("UPDATE iam_account SET username=?,auth_version=auth_version+1 WHERE id=?", username, id);
    }
    @Override public void updateContact(long id, String email, String phone) {
        jdbc.update("UPDATE iam_account SET email=?,phone=? WHERE id=?", email, phone, id);
    }
    @Override public void updatePassword(long id, String passwordHash) {
        jdbc.update("UPDATE iam_account SET password_hash=?,auth_version=auth_version+1 WHERE id=?", passwordHash, id);
    }
    @Override public void revokeToken(String jti, long accountId, Timestamp expiresAt) {
        jdbc.update("INSERT IGNORE INTO token_revocation(jti,account_id,expires_at) VALUES(?,?,?)", jti, accountId, expiresAt);
    }
    @Override public long countAdministrators() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM iam_account WHERE role='ADMIN'", Long.class);
        return count == null ? 0 : count;
    }
    @Override public void insertAdministrator(String businessNo, String username, String passwordHash, String realName) {
        jdbc.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES(?,?,?,?,'ADMIN')", businessNo, username, passwordHash, realName);
    }
    @Override public List<Long> findActiveAdministratorIds() {
        return jdbc.queryForList("SELECT id FROM iam_account WHERE role='ADMIN' AND status='ACTIVE' ORDER BY id", Long.class);
    }
    @Override public List<Long> lockActiveAdministratorIds() {
        return jdbc.queryForList("SELECT id FROM iam_account WHERE role='ADMIN' AND status='ACTIVE' ORDER BY id FOR UPDATE", Long.class);
    }
    @Override public void deleteTeacherCourseGrants(long id) { jdbc.update("DELETE FROM teacher_course_scope WHERE teacher_account_id=?", id); }
    @Override public void deleteStaffClassGrants(long id) { jdbc.update("DELETE FROM staff_class_scope WHERE staff_account_id=?", id); }
    @Override public void updateRole(long id, String role) { jdbc.update("UPDATE iam_account SET role=?,auth_version=auth_version+1 WHERE id=?", role, id); }
    @Override public void updateStatus(long id, String status) { jdbc.update("UPDATE iam_account SET status=?,auth_version=auth_version+1 WHERE id=?", status, id); }

    @Override public boolean identityExists(String businessNo, String username) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM iam_account WHERE LOWER(business_no) IN (LOWER(?),LOWER(?)) OR LOWER(username) IN (LOWER(?),LOWER(?))",
                Integer.class, businessNo, username, businessNo, username);
        return count != null && count > 0;
    }

    @Override public String findRole(long accountId) {
        return jdbc.queryForObject("SELECT role FROM iam_account WHERE id=?", String.class, accountId);
    }

    @Override public long insertAccount(NewAccount account) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO iam_account(business_no,username,password_hash,real_name,role,status,email,phone,student_id) VALUES(?,?,?,?,?,?,?,?,?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, account.businessNo());
            statement.setString(2, account.username());
            statement.setString(3, account.passwordHash());
            statement.setString(4, account.realName());
            statement.setString(5, account.role());
            statement.setString(6, account.status());
            statement.setString(7, account.email());
            statement.setString(8, account.phone());
            if (account.studentId() == null) statement.setNull(9, java.sql.Types.BIGINT); else statement.setLong(9, account.studentId());
            return statement;
        }, keys);
        Number key = keys.getKey();
        if (key == null) throw new IllegalStateException("账户插入未返回生成ID");
        return key.longValue();
    }

    private static AccountLogin login(ResultSet rs) throws SQLException {
        return new AccountLogin(rs.getLong("id"), rs.getString("username"), rs.getString("password_hash"),
                rs.getString("real_name"), rs.getString("role"), rs.getString("status"), rs.getLong("auth_version"), nullSafeLong(rs, "student_id"));
    }
    private static CurrentUser currentUser(ResultSet rs) throws SQLException {
        return new CurrentUser(rs.getLong("id"), rs.getString("username"), rs.getString("real_name"),
                rs.getString("role"), rs.getLong("auth_version"), nullSafeLong(rs, "student_id"));
    }
    private static Long nullSafeLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }
}
