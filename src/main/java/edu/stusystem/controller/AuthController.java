package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
import edu.stusystem.dto.LoginRequest;
import edu.stusystem.service.common.identity.IdentityService;
import edu.stusystem.service.common.identity.CaptchaService;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class AuthController {
    private final IdentityService identity;
    private final JwtService jwt;
    private final CaptchaService captcha;
    public AuthController(IdentityService identity, JwtService jwt, CaptchaService captcha) { this.identity = identity; this.jwt = jwt; this.captcha = captcha; }
    @PostMapping("/auth/login") Map<String,Object> login(@Valid @RequestBody LoginRequest request) {
        captcha.verify(request.challengeId(), request.captchaAnswer());
        CurrentUser user = identity.authenticate(request.identifier(), request.password());
        return Map.of("success", true, "data", Map.of("token", jwt.issue(user), "expiresIn", 3600, "user", identity.profile(user)));
    }
    @GetMapping("/auth/captcha") Map<String,Object> captcha(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        CaptchaService.Challenge challenge = captcha.issue(request.getRemoteAddr());
        return Map.of("success", true, "data", Map.of("challengeId", challenge.challengeId(), "image", challenge.image(), "expiresAt", challenge.expiresAt().toString()));
    }
    @GetMapping("/me") Map<String,Object> me(@AuthenticationPrincipal CurrentUser user) { return Map.of("success", true, "data", identity.profile(user)); }
    @PostMapping("/auth/logout") Map<String,Object> logout(@RequestHeader("Authorization") String header, @AuthenticationPrincipal CurrentUser user) {
        identity.revoke(user.id(), jwt.parse(header.substring(7)));
        return Map.of("success", true, "data", Map.of("revoked", true));
    }
}
