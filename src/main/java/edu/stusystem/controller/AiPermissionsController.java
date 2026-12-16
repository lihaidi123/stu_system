package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.common.ai.AiPermissionExplanationService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/ai/assistant")
public class AiPermissionsController {
    private final AiPermissionExplanationService permissions;

    public AiPermissionsController(AiPermissionExplanationService permissions) { this.permissions = permissions; }

    @GetMapping("/permissions")
    ResponseEntity<?> permissions(@AuthenticationPrincipal CurrentUser user) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("success", true, "data", permissions.explain(user)));
    }
}
