package edu.stusystem.service;

import edu.stusystem.security.CurrentUser;
import io.jsonwebtoken.Claims;
import org.springframework.stereotype.Service;

import java.util.Map;

/** Compatibility facade for the older API package; persistence and policy live in common identity services. */
@Service
public class IdentityService {
    private final edu.stusystem.service.common.identity.IdentityService delegate;
    public IdentityService(edu.stusystem.service.common.identity.IdentityService delegate) { this.delegate = delegate; }

    public CurrentUser authenticate(String identifier,String password) { return old(delegate.authenticate(identifier,password)); }
    public CurrentUser currentUser(long id) { return old(delegate.currentUser(id)); }
    public CurrentUser currentCredential(long id,long version,String role,String jti) { return old(delegate.currentCredential(id,version,role,jti)); }
    public boolean isCredentialCurrent(long id,long version,String jti) { return delegate.isCredentialCurrent(id,version,jti); }
    public boolean mustChangePassword(long id) { return delegate.mustChangePassword(id); }
    public Map<String,Object> profile(CurrentUser user) { return delegate.profile(common(user)); }
    public Map<String,Object> changeUsername(CurrentUser user,String username) { return delegate.changeUsername(common(user),username); }
    public Map<String,Object> changeContact(CurrentUser user,Map<String,Object> body) { return delegate.changeContact(common(user),body); }
    public Map<String,Object> availability(CurrentUser user,String field,String value) { return delegate.availability(common(user),field,value); }
    public Map<String,Object> verifySensitivePassword(CurrentUser user,String password) { return delegate.verifySensitivePassword(common(user),password); }
    public Map<String,Object> changePassword(CurrentUser user,String oldPassword,String newPassword) { return delegate.changePassword(common(user),oldPassword,newPassword); }
    public void revoke(long accountId,Claims claims) { delegate.revoke(delegate.currentUser(accountId),claims); }
    public void initializeAdmin(String businessNo,String username,String realName,String password) { delegate.initializeAdmin(businessNo,username,realName,password); }
    public Map<String,Object> changeRole(CurrentUser user,long id,String role) { return delegate.changeRole(common(user),id,role); }
    public Map<String,Object> changeStatus(CurrentUser user,long id,String status) { return delegate.changeStatus(common(user),id,status); }
    public Map<String,Object> resetPassword(CurrentUser user,long id,String password) { return delegate.resetPassword(common(user),id,password); }

    private static edu.stusystem.common.CurrentUser common(CurrentUser user) {
        return user == null ? null : new edu.stusystem.common.CurrentUser(user.id(),user.username(),user.realName(),user.role(),user.authVersion(),user.studentId());
    }
    private static CurrentUser old(edu.stusystem.common.CurrentUser user) {
        return user == null ? null : new CurrentUser(user.id(),user.username(),user.realName(),user.role(),user.authVersion(),user.studentId());
    }
}
