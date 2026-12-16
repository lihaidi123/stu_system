package edu.stusystem.security;

import edu.stusystem.service.common.identity.IdentityService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.dao.DataAccessException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class BearerTokenFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final IdentityService identity;
    public BearerTokenFilter(JwtService jwt, IdentityService identity) { this.jwt = jwt; this.identity = identity; }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                Claims claims = jwt.parse(header.substring(7));
                long id = Long.parseLong(claims.getSubject());
                long version = ((Number) claims.get("version")).longValue();
                String role = claims.get("role", String.class);
                edu.stusystem.common.CurrentUser current = identity.currentCredential(id, version, role, claims.getId());
                CurrentUser user = current == null ? null : new CurrentUser(current.id(),current.username(),current.realName(),current.role(),current.authVersion(),current.studentId());
                if (user != null) {
                    var auth = new UsernamePasswordAuthenticationToken(user, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                    SecurityContextHolder.getContext().setAuthentication(auth);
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
}
