package edu.stusystem.controller;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.common.avatar.AvatarService;
import edu.stusystem.service.common.identity.IdentityService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/me")
public class ProfileController {
    private final IdentityService identity;
    private final AvatarService avatars;

    public ProfileController(IdentityService identity, AvatarService avatars) {
        this.identity = identity;
        this.avatars = avatars;
    }

    @GetMapping("/profile") Object profile(@AuthenticationPrincipal CurrentUser user) { return envelope(identity.profile(user)); }
    @PatchMapping("/username") Object changeUsername(@AuthenticationPrincipal CurrentUser user, @RequestBody Map<String,Object> body) { return envelope(identity.changeUsername(user, stringField(body, "username"))); }
    @PatchMapping("/contact") Object changeContact(@AuthenticationPrincipal CurrentUser user, @RequestBody Map<String,Object> body) { return envelope(identity.changeContact(user, body)); }
    @GetMapping("/availability") Object availability(@AuthenticationPrincipal CurrentUser user, @RequestParam String field, @RequestParam String value) { return envelope(identity.availability(user, field, value)); }
    @PostMapping("/password-verifications") Object verifyPassword(@AuthenticationPrincipal CurrentUser user, @RequestBody Map<String,Object> body) { return envelope(identity.verifySensitivePassword(user, stringField(body, "password"))); }
    @PutMapping("/password") Object changePassword(@AuthenticationPrincipal CurrentUser user, @RequestBody Map<String,Object> body) { return envelope(identity.changePassword(user, stringField(body, "oldPassword"), stringField(body, "newPassword"))); }
    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Object replaceAvatar(@AuthenticationPrincipal CurrentUser user, @RequestPart("file") MultipartFile file) { return envelope(avatars.replace(user, file)); }
    @DeleteMapping("/avatar") Object removeAvatar(@AuthenticationPrincipal CurrentUser user) { return envelope(avatars.remove(user)); }
    @GetMapping("/avatar") ResponseEntity<byte[]> avatar(@AuthenticationPrincipal CurrentUser user) {
        var image = avatars.download(user);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.contentType()))
                .header(HttpHeaders.CACHE_CONTROL, "no-store").body(image.bytes());
    }

    private static Object envelope(Object data) { return Map.of("success", true, "data", data); }
    private static String stringField(Map<String,Object> body, String field) {
        Object value = body.get(field);
        if (!(value instanceof String text) || text.isBlank()) throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "FIELD_REQUIRED", field + "不能为空");
        return text;
    }
}
