package edu.stusystem.filter;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.audit.AuditService;
import edu.stusystem.service.common.identity.IdentityService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.springframework.dao.DataAccessException;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Component
public class BearerTokenFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(BearerTokenFilter.class);
    private final JwtService jwt;
    private final IdentityService identity;
    private final AuditService audit;
    public BearerTokenFilter(JwtService jwt, IdentityService identity) {
        this(jwt, identity, null);
    }
    @Autowired
    public BearerTokenFilter(JwtService jwt, IdentityService identity, AuditService audit) {
        this.jwt = jwt;
        this.identity = identity;
        this.audit = audit;
    }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                Claims claims = jwt.parse(header.substring(7));
                long id = Long.parseLong(claims.getSubject());
                long version = ((Number) claims.get("version")).longValue();
                String role = claims.get("role", String.class);
                CurrentUser user = identity.currentCredential(id, version, role, claims.getId());
                boolean logoutRetry = false;
                if (user == null && isLogoutRequest(request)) {
                    user = identity.currentRevokedCredentialForLogout(id, claims.getId());
                    logoutRetry = user != null;
                }
                if (user != null) {
                    if (identity.mustChangePassword(user.id()) && !isAllowedDuringForcedPasswordChange(request)) {
                        SecurityContextHolder.clearContext();
                        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                        response.setContentType("application/json;charset=UTF-8");
                        response.setHeader("Cache-Control", "no-store");
                        response.getWriter().write("{\"success\":false,\"code\":\"PASSWORD_CHANGE_REQUIRED\",\"message\":\"请先修改初始密码\"}");
                        return;
                    }
                    var auth = new UsernamePasswordAuthenticationToken(user, null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + user.role())));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                    if (!logoutRetry) {
                        request.setAttribute(AiCredentialReference.class.getName(), AiCredentialReference.fromAuthenticatedClaims(user, claims));
                    }
                }
            } catch (ExpiredJwtException expired) {
                SecurityContextHolder.clearContext();
                if (isLogoutRequest(request)) {
                    recordExpiredLogoutSafely();
                    response.setStatus(HttpServletResponse.SC_OK);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"success\":true,\"data\":{\"revoked\":true,\"alreadyExpired\":true}}");
                    return;
                }
            } catch (DataAccessException unavailable) {
                SecurityContextHolder.clearContext();
                response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"success\":false,\"code\":\"AUTH_STATE_UNAVAILABLE\",\"message\":\"认证状态暂不可用\"}");
                return;
            } catch (JwtException | IllegalArgumentException ignored) { SecurityContextHolder.clearContext(); }
        }
        chain.doFilter(request, response);
    }

    private static boolean isLogoutRequest(HttpServletRequest request) {
        return "POST".equals(request.getMethod())
                && (request.getContextPath() + "/api/v1/auth/logout").equals(request.getRequestURI());
    }

    private static boolean isAllowedDuringForcedPasswordChange(HttpServletRequest request) {
        String path = request.getContextPath() + request.getRequestURI().substring(request.getContextPath().length());
        String method = request.getMethod();
        return ("GET".equals(method) && (path.equals(request.getContextPath() + "/api/v1/me")
                || path.equals(request.getContextPath() + "/api/v1/me/profile")))
                || ("PUT".equals(method) && path.equals(request.getContextPath() + "/api/v1/me/password"))
                || isLogoutRequest(request);
    }

    private void recordExpiredLogoutSafely() {
        if (audit == null) return;
        try {
            audit.record(null, "AUTH_LOGOUT", "account", null, "SUCCESS", null, UUID.randomUUID().toString());
        } catch (RuntimeException failure) {
            log.error("Audit persistence failed for expired AUTH_LOGOUT ({})", failure.getClass().getSimpleName());
        }
    }
}
