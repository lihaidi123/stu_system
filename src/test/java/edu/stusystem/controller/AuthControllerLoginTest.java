package edu.stusystem.controller;

import edu.stusystem.common.ApiErrors;
import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.JwtService;
import edu.stusystem.service.common.identity.IdentityService;
import edu.stusystem.service.common.identity.LoginRequestRateLimitService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerLoginTest {
    private static final String PEER = "198.51.100.42";

    @Test
    void loginAcceptsOnlyIdentifierAndPasswordAndChecksPeerLimitBeforeAuthentication() throws Exception {
        IdentityService identity = mock(IdentityService.class);
        LoginRequestRateLimitService limits = mock(LoginRequestRateLimitService.class);
        JwtService jwt = mock(JwtService.class);
        CurrentUser user = new CurrentUser(7, "tester", "Test User", "ADMIN", 1, null);
        when(identity.authenticate("tester", "password")).thenReturn(user);
        when(identity.mustChangePassword(7)).thenReturn(false);
        when(identity.profile(user)).thenReturn(java.util.Map.of("role", "ADMIN"));
        when(jwt.issue(user)).thenReturn("issued-token");
        when(jwt.expirationSeconds()).thenReturn(60L);
        MockMvc mvc = mvc(identity, jwt, limits);

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .with(request -> { request.setRemoteAddr(PEER); return request; })
                        .content("{\"identifier\":\"tester\",\"password\":\"password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").value("issued-token"))
                .andExpect(jsonPath("$.data.user.role").value("ADMIN"));

        var order = inOrder(limits, identity);
        order.verify(limits).check(PEER);
        order.verify(identity).authenticate("tester", "password");
    }

    @Test
    void peerRateLimitDeniesBeforeAccountAuthentication() throws Exception {
        IdentityService identity = mock(IdentityService.class);
        LoginRequestRateLimitService limits = mock(LoginRequestRateLimitService.class);
        doThrow(new ApiException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,
                "LOGIN_RATE_LIMITED", "登录请求过于频繁，请稍后重试")).when(limits).check(PEER);
        MockMvc mvc = mvc(identity, mock(JwtService.class), limits);

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .with(request -> { request.setRemoteAddr(PEER); return request; })
                        .content("{\"identifier\":\"tester\",\"password\":\"password\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("LOGIN_RATE_LIMITED"));

        verifyNoInteractions(identity);
    }

    @Test
    void captchaEndpointIsNotRegistered() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new AuthController(
                mock(IdentityService.class), mock(JwtService.class), mock(LoginRequestRateLimitService.class))).build();

        mvc.perform(get("/api/v1/auth/captcha"))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidLoginFieldsAreRejectedBeforePeerLimitOrAuthentication() throws Exception {
        IdentityService identity = mock(IdentityService.class);
        LoginRequestRateLimitService limits = mock(LoginRequestRateLimitService.class);
        MockMvc mvc = mvc(identity, mock(JwtService.class), limits);

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\" \",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(identity, limits);
    }

    private static MockMvc mvc(IdentityService identity, JwtService jwt, LoginRequestRateLimitService limits) {
        return MockMvcBuilders.standaloneSetup(new AuthController(identity, jwt, limits))
                .setControllerAdvice(new ApiErrors())
                .build();
    }
}
