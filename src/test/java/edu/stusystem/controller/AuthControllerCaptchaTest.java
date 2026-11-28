package edu.stusystem.controller;

import edu.stusystem.common.JwtService;
import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.dto.LoginRequest;
import edu.stusystem.service.common.identity.CaptchaService;
import edu.stusystem.service.common.identity.IdentityService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.ArgumentMatchers.anyString;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthControllerCaptchaTest {
    @Test
    void issuesPublicCaptchaChallenge() throws Exception {
        IdentityService identity = mock(IdentityService.class);
        CaptchaService captcha = mock(CaptchaService.class);
        when(captcha.issue(anyString())).thenReturn(new CaptchaService.Challenge("challenge-id", "data:image/png;base64,AA==", java.time.Instant.now().plusSeconds(120)));
        AuthController controller = new AuthController(identity, mock(JwtService.class), captcha);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

        mvc.perform(get("/api/v1/auth/captcha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.challengeId").isNotEmpty())
                .andExpect(jsonPath("$.data.image").value(org.hamcrest.Matchers.startsWith("data:image/png;base64,")))
                .andExpect(jsonPath("$.data.expiresAt").isNotEmpty())
                .andExpect(jsonPath("$.data.answer").doesNotExist());
    }

    @Test
    void rejectsLoginBeforePasswordAuthenticationWhenCaptchaIsInvalid() {
        IdentityService identity = mock(IdentityService.class);
        CaptchaService captcha = mock(CaptchaService.class);
        doThrow(new ApiException(HttpStatus.UNAUTHORIZED, "CAPTCHA_INVALID", "验证码无效，请重新获取"))
                .when(captcha).verify("challenge-id", "wrong");
        AuthController controller = new AuthController(identity, mock(JwtService.class), captcha);

        assertThrows(ApiException.class,
                () -> controller.login(new LoginRequest("user", "password", "challenge-id", "wrong")));

        verify(captcha).verify("challenge-id", "wrong");
        verifyNoInteractions(identity);
    }

    @Test
    void authenticatesOnlyAfterCaptchaHasBeenConsumed() {
        IdentityService identity = mock(IdentityService.class);
        CaptchaService captcha = mock(CaptchaService.class);
        JwtService jwt = mock(JwtService.class);
        CurrentUser user = new CurrentUser(7, "tester", "Test User", "ADMIN", 1, null);
        when(identity.authenticate("tester", "password")).thenReturn(user);
        when(identity.profile(user)).thenReturn(java.util.Map.of("role", "ADMIN"));
        when(jwt.issue(user)).thenReturn("issued-token");
        AuthController controller = new AuthController(identity, jwt, captcha);

        java.util.Map<String, Object> response = controller.login(
                new LoginRequest("tester", "password", "challenge-id", "ABCDE"));

        var order = inOrder(captcha, identity);
        order.verify(captcha).verify("challenge-id", "ABCDE");
        order.verify(identity).authenticate("tester", "password");
        assertTrue((Boolean) response.get("success"));
    }
}
