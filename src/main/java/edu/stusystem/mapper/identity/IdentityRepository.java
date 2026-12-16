package edu.stusystem.mapper.identity;

import edu.stusystem.entity.identity.AccountLogin;
import edu.stusystem.entity.identity.AccountLoginState;
import edu.stusystem.entity.identity.LockedAccount;
import edu.stusystem.common.CurrentUser;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface IdentityRepository {
    List<AccountLogin> findLoginCandidates(String normalizedIdentifier);
    AccountLoginState findLoginState(long accountId);
    Optional<CurrentUser> findActiveUser(long accountId);
    boolean isCredentialCurrent(long accountId, long authVersion, String jti);
    Optional<CurrentUser> findCurrentCredential(long accountId, long authVersion, String role, String jti);
    Optional<CurrentUser> findRevokedCredentialForLogout(long accountId, String jti);
    String findActivePasswordHash(long accountId);
    boolean mustChangePassword(long accountId);
    Optional<Map<String, Object>> findProfile(long accountId);
    Optional<Map<String, Object>> findAdminAccount(long accountId);
    Optional<LockedAccount> lockAccount(long accountId);
    boolean usernameTaken(long excludingAccountId, String normalizedUsername);
    boolean emailTaken(long excludingAccountId, String email);
    boolean phoneTaken(long excludingAccountId, String phone);
    void updateUsername(long accountId, String username);
    void updateContact(long accountId, String email, String phone);
    void updateAdminProfile(long accountId, String realName, String email, String phone);
    int markDeleted(long accountId);
    String findPasswordHash(long accountId);
    void updatePassword(long accountId, String passwordHash, boolean mustChangePassword);
    void revokeToken(String jti, long accountId, Timestamp expiresAt);
    long countAdministrators();
    void insertAdministrator(String businessNo, String username, String passwordHash, String realName);
    List<Long> findActiveAdministratorIds();
    List<Long> lockActiveAdministratorIds();
    void deleteTeacherCourseGrants(long accountId);
    void deleteStaffClassGrants(long accountId);
    void updateRole(long accountId, String role);
    void updateStatus(long accountId, String status);
    boolean identityExists(String businessNo, String username);
    boolean loginIdentifierExistsCurrent(String businessNo, String username);
    String findRole(long accountId);
    long insertAccount(NewAccount account);

    record NewAccount(String businessNo, String username, String passwordHash, String realName,
                      String role, String status, String email, String phone, Long studentId,
                      boolean mustChangePassword) { }
}
