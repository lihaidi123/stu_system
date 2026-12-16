package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
import edu.stusystem.dto.LoginRequest;
import edu.stusystem.service.common.identity.IdentityService;
import edu.stusystem.service.common.identity.LoginRequestRateLimitService;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class AuthController {
    private final IdentityService identity;
    private final JwtService jwt;
    private final LoginRequestRateLimitService loginRateLimit;

    public AuthController(IdentityService identity, JwtService jwt, LoginRequestRateLimitService loginRateLimit) {
        this.identity = identity;
        this.jwt = jwt;
        this.loginRateLimit = loginRateLimit;
    }

    @PostMapping("/auth/login") Map<String,Object> login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        loginRateLimit.check(servletRequest.getRemoteAddr());
        CurrentUser user = identity.authenticate(request.identifier(), request.password());
        boolean mustChangePassword = identity.mustChangePassword(user.id());
        return Map.of("success", true, "data", Map.of("token", jwt.issue(user), "expiresIn", jwt.expirationSeconds(),
                "mustChangePassword", mustChangePassword, "user", identity.profile(user)));
    }

    @GetMapping("/me") Map<String,Object> me(@AuthenticationPrincipal CurrentUser user) { return Map.of("success", true, "data", identity.profile(user)); }
    @PostMapping("/auth/logout") Map<String,Object> logout(@RequestHeader("Authorization") String header, @AuthenticationPrincipal CurrentUser user) {
        identity.revoke(user, jwt.parse(header.substring(7)));
        return Map.of("success", true, "data", Map.of("revoked", true));
    }
}
