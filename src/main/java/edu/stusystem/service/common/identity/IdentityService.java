package edu.stusystem.service.common.identity;
import edu.stusystem.aop.Audited;
import edu.stusystem.service.common.audit.AuditService;
import edu.stusystem.common.ApiException;
import edu.stusystem.entity.identity.AccountLogin;
import edu.stusystem.entity.identity.AccountLoginState;
import edu.stusystem.entity.identity.LockedAccount;
import edu.stusystem.mapper.identity.IdentityRepository;
import edu.stusystem.common.CurrentUser;
import io.jsonwebtoken.Claims;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class IdentityService {
    private static final Logger log = LoggerFactory.getLogger(IdentityService.class);
    private final IdentityRepository identities;
    private final PasswordEncoder passwords;
    private final AtomicRateLimitService rateLimits;
    private final SensitivePasswordVerificationService sensitivePasswords;
    private final AuditService audit;
    public IdentityService(IdentityRepository identities, PasswordEncoder passwords, AtomicRateLimitService rateLimits,
            SensitivePasswordVerificationService sensitivePasswords) {
        this(identities, passwords, rateLimits, sensitivePasswords, null);
    }
    @Autowired public IdentityService(IdentityRepository identities, PasswordEncoder passwords, AtomicRateLimitService rateLimits,
            SensitivePasswordVerificationService sensitivePasswords, AuditService audit) {
        this.identities=identities;this.passwords=passwords;this.rateLimits=rateLimits;this.sensitivePasswords=sensitivePasswords;this.audit=audit;
    }

    public CurrentUser authenticate(String identifier, String password) {
        String key = identifier.trim().toLowerCase(Locale.ROOT);
        CurrentUser actor = null;
        try {
            var rows = identities.findLoginCandidates(key);
            if (rows.size() == 1) actor = currentUser(rows.getFirst());
            CurrentUser authenticated = authenticateCandidate(key, password, rows, actor);
            recordLoginAudit(actor, "SUCCESS", null);
            return authenticated;
        } catch (RuntimeException failure) {
            String code = failure instanceof ApiException api ? api.code() : "OPERATION_FAILED";
            recordLoginAudit(actor, "FAILURE", code);
            throw failure;
        }
    }

    private CurrentUser authenticateCandidate(String key, String password, List<AccountLogin> rows, CurrentUser actor) {
        if (rows.size() != 1) {
            String failureKey = AtomicRateLimitService.opaqueKey(key);
            String lockKey = failureKey + ":locked";
            if (rateLimits.isLimited(lockKey)) throw unauthorized();
            rateLimits.recordFailure(failureKey, lockKey, 5, Duration.ofMinutes(15), Duration.ofMinutes(15));
            throw unauthorized();
        }
        AccountLogin login = rows.getFirst();
        CurrentUser user = actor;
        String failureKey = "auth:login:account:" + user.id() + ":failures";
        String lockKey = "auth:login:account:" + user.id() + ":locked";
        if (rateLimits.isLimited(lockKey)) throw unauthorized();
        AccountLoginState state = identities.findLoginState(user.id());
        if (state == null || !"ACTIVE".equals(state.status())) throw unauthorized();
        if (!passwords.matches(password, state.passwordHash())) {
            rateLimits.recordFailure(failureKey, lockKey, 5, Duration.ofMinutes(15), Duration.ofMinutes(15));
            throw unauthorized();
        }
        rateLimits.clear(failureKey, lockKey);
        return user;
    }

    private void recordLoginAudit(CurrentUser actor, String outcome, String errorCode) {
        if (audit == null) return;
        try {
            audit.record(actor, "AUTH_LOGIN", "account", null, outcome, errorCode, UUID.randomUUID().toString());
        } catch (RuntimeException failure) {
            log.error("Audit persistence failed for AUTH_LOGIN outcome {} ({})", outcome, failure.getClass().getSimpleName());
        }
    }
    private static CurrentUser currentUser(AccountLogin account) {
        return new CurrentUser(account.id(), account.username(), account.realName(), account.role(), account.authVersion(), account.studentId());
    }
    public CurrentUser currentUser(long id) {
        return identities.findActiveUser(id).orElseThrow(IdentityService::unauthorized);
    }
    public boolean isCredentialCurrent(long id, long version, String jti) {
        return identities.isCredentialCurrent(id, version, jti);
    }
    public CurrentUser currentCredential(long id, long version, String role, String jti) {
        return identities.findCurrentCredential(id, version, role, jti).orElse(null);
    }
    public CurrentUser currentRevokedCredentialForLogout(long id, String jti) {
        return identities.findRevokedCredentialForLogout(id, jti).orElse(null);
    }
    public Map<String,Object> profile(CurrentUser user) {
        Map<String,Object> row=identities.findProfile(user.id()).orElseThrow(IdentityService::unauthorized);var result=new java.util.LinkedHashMap<String,Object>();
        result.put("id",String.valueOf(row.get("id")));result.put("businessNo",row.get("business_no"));result.put("username",row.get("username"));
        result.put("realName",row.get("real_name"));result.put("email",row.get("email"));result.put("phone",row.get("phone"));result.put("role",row.get("role"));
        result.put("mustChangePassword", Boolean.TRUE.equals(row.get("must_change_password")));
        result.put("studentId",row.get("student_id")==null?null:String.valueOf(row.get("student_id")));result.put("createdAt",String.valueOf(row.get("created_at")));
        result.put("avatarUrl",row.get("avatar_id")==null?null:"/api/v1/me/avatar");
        return result;
    }
    @Transactional
    @Audited(action="PROFILE_USERNAME_CHANGE",targetType="account")
    public Map<String,Object> changeUsername(CurrentUser actor,String input){
        LockedAccount account=lockAccount(actor.id());
        String username=normalizeUsername(input);
        if(identities.usernameTaken(actor.id(),username))throw new ApiException(HttpStatus.CONFLICT,"USERNAME_TAKEN","用户名已被使用");
        if(username.equalsIgnoreCase(account.username()))return Map.of("changed",false);
        try{identities.updateUsername(actor.id(),username);}
        catch(org.springframework.dao.DuplicateKeyException conflict){throw new ApiException(HttpStatus.CONFLICT,"USERNAME_TAKEN","用户名已被使用");}
        return Map.of("changed",true,"requiresLogin",true);
    }
    @Transactional
    @Audited(action="PROFILE_CONTACT_CHANGE",targetType="account")
    public Map<String,Object> changeContact(CurrentUser actor,Map<String,Object> body){
        LockedAccount account=lockAccount(actor.id());
        String email=body.containsKey("email")?normalizeEmail(body.get("email")):account.email();
        String phone=body.containsKey("phone")?normalizePhone(body.get("phone")):account.phone();
        if(email!=null&&identities.emailTaken(actor.id(),email))throw new ApiException(HttpStatus.CONFLICT,"EMAIL_TAKEN","邮箱已被使用");
        if(phone!=null&&identities.phoneTaken(actor.id(),phone))throw new ApiException(HttpStatus.CONFLICT,"PHONE_TAKEN","手机号已被使用");
        try{identities.updateContact(actor.id(),email,phone);}
        catch(edu.stusystem.common.AccountContactConflictException conflict){throw contactConflict(conflict);}
        catch(org.springframework.dao.DuplicateKeyException conflict){throw new ApiException(HttpStatus.CONFLICT,"CONTACT_TAKEN","联系方式已被使用");}
        return Map.of("updated",true);
    }
    @Transactional
    @Audited(action="PROFILE_PASSWORD_CHANGE",targetType="account")
    public Map<String,Object> changePassword(CurrentUser actor,String currentPassword,String newPassword){
        LockedAccount account=lockAccount(actor.id());
        sensitivePasswords.verify(actor,currentPassword);
        PasswordPolicy.validate(newPassword,account.username());
        String oldHash=identities.findPasswordHash(actor.id());
        if(passwords.matches(newPassword,oldHash))throw new ApiException(HttpStatus.BAD_REQUEST,"PASSWORD_REUSE","新密码不能与当前密码相同");
        identities.updatePassword(actor.id(),passwords.encode(newPassword),false);
        return Map.of("changed",true,"requiresLogin",true);
    }
    public Map<String,Object> verifySensitivePassword(CurrentUser actor,String currentPassword){return sensitivePasswords.verify(actor,currentPassword);}
    public boolean mustChangePassword(long accountId) { return identities.mustChangePassword(accountId); }
    public Map<String,Object> availability(CurrentUser actor,String field,String rawValue){
        String value=switch(field){case "username"->normalizeUsername(rawValue);case "email"->normalizeEmail(rawValue);case "phone"->normalizePhone(rawValue);default->throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_FIELD","可用性字段无效");};
        boolean taken=switch(field){case "username"->identities.usernameTaken(actor.id(),value);case "email"->identities.emailTaken(actor.id(),value);default->identities.phoneTaken(actor.id(),value);};
        return Map.of("field",field,"available",!taken);
    }
    @Audited(action="AUTH_LOGOUT",targetType="account",targetIdArgument=0)
    public void revoke(CurrentUser actor, Claims claims) {
        identities.revokeToken(claims.getId(), actor.id(), new java.sql.Timestamp(claims.getExpiration().getTime()));
    }
    @Transactional
    @Audited(action="ADMIN_BOOTSTRAP",targetType="account")
    public void initializeAdmin(String businessNo, String username, String realName, String password) {
        String normalizedBusinessNo = businessNo.trim();
        String normalizedUsername = username.trim().toLowerCase(Locale.ROOT);
        PasswordPolicy.validate(password, normalizedUsername);
        if (identities.identityExists(normalizedBusinessNo, normalizedUsername)) throw loginIdentifierTaken();
        if (identities.countAdministrators() > 0) throw new IllegalStateException("An administrator already exists");
        try {
            identities.insertAdministrator(normalizedBusinessNo, normalizedUsername, passwords.encode(password), realName);
        } catch (org.springframework.dao.DuplicateKeyException conflict) {
            if (identities.loginIdentifierExistsCurrent(normalizedBusinessNo, normalizedUsername)) throw loginIdentifierTaken();
            throw conflict;
        }
    }

    public long singleActiveAdministratorId() {
        List<Long> ids = identities.findActiveAdministratorIds();
        if (ids.size() != 1) {
            throw new IllegalStateException("Local recovery requires exactly one active administrator; found " + ids.size());
        }
        return ids.getFirst();
    }

    @Transactional
    @Audited(action="ADMIN_PASSWORD_RECOVERY",targetType="account",targetIdArgument=0)
    public String recoverAdminPassword(long accountId, String newPassword) {
        LockedAccount account = lockAccount(accountId);
        if (!"ADMIN".equals(account.role()) || !"ACTIVE".equals(account.status())) {
            throw new IllegalStateException("Local recovery target is not an active administrator");
        }
        String username = account.username();
        PasswordPolicy.validate(newPassword, username);
        String oldHash = identities.findPasswordHash(accountId);
        if (passwords.matches(newPassword, oldHash)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_REUSE", "新密码不能与当前密码相同");
        }
        identities.updatePassword(accountId, passwords.encode(newPassword), true);
        return username;
    }

    @Transactional
    @Audited(action="ACCOUNT_ROLE_CHANGE",targetType="account",targetIdArgument=1)
    public Map<String,Object> changeRole(CurrentUser actor, long accountId, String role) {
        requireAdmin(actor);
        if (!List.of("ADMIN", "TEACHER", "COUNSELOR", "STUDENT").contains(role)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ROLE", "账户角色无效");
        }
        List<Long> activeAdminIds = identities.lockActiveAdministratorIds();
        LockedAccount account = lockAccount(accountId);
        String oldRole = account.role();
        if (oldRole.equals(role)) return Map.of("changed", false);
        if ("STUDENT".equals(oldRole) && account.studentId() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_ACCOUNT_BOUND", "请先显式解除学生档案绑定");
        }
        if ("STUDENT".equals(role)) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_PROFILE_REQUIRED", "学生角色必须通过学生档案绑定流程设置");
        }
        if ("ADMIN".equals(oldRole)) ensureAnotherActiveAdmin(accountId, activeAdminIds);
        identities.deleteTeacherCourseGrants(accountId);
        identities.deleteStaffClassGrants(accountId);
        identities.updateRole(accountId,role);
        return Map.of("changed", true, "role", role);
    }

    @Transactional
    @Audited(action="ACCOUNT_STATUS_CHANGE",targetType="account",targetIdArgument=1)
    public Map<String,Object> changeStatus(CurrentUser actor, long accountId, String status) {
        requireAdmin(actor);
        if (!List.of("ACTIVE", "DISABLED").contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "账户状态无效");
        }
        List<Long> activeAdminIds = identities.lockActiveAdministratorIds();
        LockedAccount account = lockAccount(accountId);
        String oldStatus = account.status();
        if (oldStatus.equals(status)) return Map.of("changed", false);
        if ("ADMIN".equals(account.role()) && "ACTIVE".equals(oldStatus)) ensureAnotherActiveAdmin(accountId, activeAdminIds);
        identities.updateStatus(accountId,status);
        return Map.of("changed", true, "status", status);
    }

    @Transactional
    @Audited(action="ACCOUNT_PASSWORD_RESET",targetType="account",targetIdArgument=1)
    public Map<String,Object> resetPassword(CurrentUser actor, long accountId, String newPassword) {
        requireAdmin(actor);
        LockedAccount account = lockAccount(accountId);
        String username = account.username();
        PasswordPolicy.validate(newPassword, username);
        String oldHash = identities.findPasswordHash(accountId);
        if (passwords.matches(newPassword, oldHash)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_REUSE", "新密码不能与当前密码相同");
        }
        identities.updatePassword(accountId, passwords.encode(newPassword), true);
        return Map.of("changed", true, "requiresLogin", true);
    }

    public Map<String,Object> adminAccount(CurrentUser actor, long accountId) {
        requireAdmin(actor);
        return identities.findAdminAccount(accountId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "账户不存在"));
    }

    /** Lock an AI administrative draft's account target before its final revalidation. */
    public void lockAiDraftTarget(CurrentUser actor, long accountId, boolean lockActiveAdministratorSet) {
        requireAdmin(actor);
        // Status/delete mutations lock the active-admin set first; ordinary profile/grant changes
        // need only the target row and should not serialize unrelated account drafts.
        if (lockActiveAdministratorSet) identities.lockActiveAdministratorIds();
        lockAccount(accountId);
    }

    @Transactional
    @Audited(action="ACCOUNT_PROFILE_UPDATE",targetType="account",targetIdArgument=1)
    public Map<String,Object> updateAdminAccountProfile(CurrentUser actor, long accountId, Map<String,Object> body) {
        requireAdmin(actor);
        if (body == null || body.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "至少提供一个可修改字段");
        }
        if (!List.of("realName", "email", "phone").containsAll(body.keySet())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ACCOUNT_FIELD", "账户资料包含不可修改字段");
        }
        lockAccount(accountId);
        Map<String,Object> current = identities.findAdminAccount(accountId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "账户不存在"));

        String realName = current.get("realName").toString();
        if (body.containsKey("realName")) {
            Object value = body.get("realName");
            if (!(value instanceof String text) || text.isBlank() || text.trim().length() > 80) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REAL_NAME", "姓名不能为空且不能超过80个字符");
            }
            realName = text.trim();
        }

        String email = body.containsKey("email") ? normalizeEmail(body.get("email"))
                : (String) current.get("email");
        String phone = body.containsKey("phone") ? normalizePhone(body.get("phone"))
                : (String) current.get("phone");
        if (email != null && !email.equals(current.get("email")) && identities.emailTaken(accountId, email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "邮箱已被其他账户使用");
        }
        if (phone != null && !phone.equals(current.get("phone")) && identities.phoneTaken(accountId, phone)) {
            throw new ApiException(HttpStatus.CONFLICT, "PHONE_TAKEN", "手机号已被其他账户使用");
        }
        try {
            identities.updateAdminProfile(accountId, realName, email, phone);
        } catch (edu.stusystem.common.AccountContactConflictException conflict) {
            throw contactConflict(conflict);
        }
        return Map.of("updated", true);
    }

    @Transactional
    @Audited(action="ACCOUNT_DELETE",targetType="account",targetIdArgument=1)
    public Map<String,Object> deleteAdminAccount(CurrentUser actor, long accountId) {
        requireAdmin(actor);
        List<Long> activeAdminIds = identities.lockActiveAdministratorIds();
        LockedAccount account = lockAccount(accountId);
        if ("STUDENT".equals(account.role()) && account.studentId() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_ACCOUNT_BOUND", "请先显式解除学生档案绑定");
        }
        if ("ADMIN".equals(account.role()) && "ACTIVE".equals(account.status())) {
            ensureAnotherActiveAdmin(accountId, activeAdminIds);
        }
        identities.deleteTeacherCourseGrants(accountId);
        identities.deleteStaffClassGrants(accountId);
        if (identities.markDeleted(accountId) != 1) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "账户不存在");
        }
        return Map.of("deleted", true);
    }

    private LockedAccount lockAccount(long accountId) {
        return identities.lockAccount(accountId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "账户不存在"));
    }

    private void ensureAnotherActiveAdmin(long accountId, List<Long> admins) {
        if (admins.stream().filter(id -> id != accountId).count() == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "LAST_ACTIVE_ADMIN", "不能停用或降级最后一个可用管理员");
        }
    }

    private static void requireAdmin(CurrentUser actor) {
        if (!"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "无权执行此操作");
    }
    private static ApiException loginIdentifierTaken() {
        return new ApiException(HttpStatus.CONFLICT, "LOGIN_IDENTIFIER_TAKEN", "用户名或学号/工号已被其他账户使用");
    }
    private static ApiException contactConflict(edu.stusystem.common.AccountContactConflictException conflict) {
        return conflict.field() == edu.stusystem.common.AccountContactConflictException.Field.EMAIL
                ? new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "邮箱已被其他账户使用")
                : new ApiException(HttpStatus.CONFLICT, "PHONE_TAKEN", "手机号已被其他账户使用");
    }
    private static ApiException unauthorized() { return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "登录信息无效或账户暂不可用"); }

    private static String normalizeUsername(String input){
        if(input==null)throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_USERNAME","用户名须为3至30个字符");
        String value=input.trim().toLowerCase(Locale.ROOT);
        if(value.length()<3||value.length()>30)throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_USERNAME","用户名须为3至30个字符");
        return value;
    }
    private static String normalizeEmail(Object input){
        if(input==null)return null;
        if(!(input instanceof String text))throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_EMAIL","邮箱格式无效");
        String value=text.trim().toLowerCase(Locale.ROOT);if(value.isEmpty())return null;
        if(value.length()>254||!value.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_EMAIL","邮箱格式无效");
        return value;
    }
    private static String normalizePhone(Object input){
        if(input==null)return null;
        if(!(input instanceof String text))throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_PHONE","手机号格式无效");
        String value=text.trim();if(value.isEmpty())return null;
        if(!value.matches("^1[3-9]\\d{9}$"))throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_PHONE","手机号格式无效");
        return value;
    }
}
