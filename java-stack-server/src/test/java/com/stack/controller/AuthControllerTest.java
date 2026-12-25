package com.stack.controller;

import com.stack.auth.challenge.AuthChallengeService;
import com.stack.auth.challenge.AuthPurpose;
import com.stack.auth.dto.AuthPayloads.ChangePasswordPayload;
import com.stack.auth.dto.AuthPayloads.LoginPayload;
import com.stack.auth.dto.AuthPayloads.RegisterPayload;
import com.stack.auth.dto.TransitEnvelope;
import com.stack.auth.entity.StackUserEntity;
import com.stack.auth.mapper.StackUserMapper;
import com.stack.auth.service.AuthService;
import com.stack.auth.transit.AuthEnvelopeService;
import com.stack.auth.transit.TransitKeyProvider;
import com.stack.auth.throttle.ClientAddressResolver;
import com.stack.auth.throttle.LoginThrottleService;
import com.stack.common.BusinessException;
import com.stack.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = {AuthController.class, AuthCryptoController.class},
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    private static final String ENVELOPE_JSON = """
            {
              "kid": "stack-auth-v1",
              "challengeToken": "challenge-token",
              "wrappedKey": "wrapped",
              "iv": "iv",
              "ciphertext": "cipher"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private AuthEnvelopeService envelopeService;
    @MockitoBean
    private AuthChallengeService challengeService;
    @MockitoBean
    private TransitKeyProvider transitKeyProvider;
    @MockitoBean
    private StackUserMapper userMapper;
    @MockitoBean
    private LoginThrottleService loginThrottleService;
    @MockitoBean
    private ClientAddressResolver clientAddressResolver;
    private StackUserEntity activeUser;

    @BeforeEach
    void setUp() {
        activeUser = new StackUserEntity();
        activeUser.setId("u1");
        activeUser.setEmpNo("2036377");
        activeUser.setName("默认用户");
        activeUser.setPasswordHash("hash");
        activeUser.setStatus("ACTIVE");
        activeUser.setPasswordVersion(1);
        when(userMapper.selectById("u1")).thenReturn(activeUser);
        when(transitKeyProvider.getKeyId()).thenReturn("stack-auth-v1");
        when(transitKeyProvider.getPublicKeySpkiBase64()).thenReturn("public-key");
    }

    @Test
    void shouldReturnGuestAndExposeCryptoConfiguration() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authenticated").value(false))
                .andExpect(jsonPath("$.data.user").doesNotExist());

        mockMvc.perform(get("/api/auth/transit-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kid").value("stack-auth-v1"))
                .andExpect(jsonPath("$.data.algorithm").value("RSA-OAEP-SHA-256/AES-256-GCM"));

        when(challengeService.issue(AuthPurpose.LOGIN))
                .thenReturn(new AuthChallengeService.IssuedChallenge("challenge-token",
                        java.time.LocalDateTime.now().plusMinutes(2)));
        mockMvc.perform(post("/api/auth/challenge")
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"purpose\":\"LOGIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.challengeToken").value("challenge-token"));
    }

    @Test
    void shouldLoginCreateSessionAndReturnCurrentUserWithoutPassword() throws Exception {
        LoginPayload payload = new LoginPayload("challenge-token", "LOGIN", "2036377", "ValidPass1!");
        when(envelopeService.decrypt(any(TransitEnvelope.class), eq(LoginPayload.class))).thenReturn(payload);
        when(authService.verifyLogin(payload)).thenReturn(activeUser);

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType("application/json")
                        .content(ENVELOPE_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.empNo").value("2036377"))
                .andExpect(jsonPath("$.data.name").value("默认用户"))
                .andReturn();

        assertThat(login.getResponse().getContentAsString()).doesNotContain("ValidPass1!");
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session).isNotNull();
        verify(challengeService).consume("challenge-token", AuthPurpose.LOGIN);

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authenticated").value(true))
                .andExpect(jsonPath("$.data.user.empNo").value("2036377"));
    }

    @Test
    void shouldRegisterAutoLoginAndRejectDuplicateOrReplay() throws Exception {
        RegisterPayload payload = new RegisterPayload(
                "challenge-token", "REGISTER", "0123456", "测试用户", "ValidPass1!", "ValidPass1!");
        StackUserEntity registered = new StackUserEntity();
        registered.setId("u2");
        registered.setEmpNo("0123456");
        registered.setName("测试用户");
        registered.setPasswordHash("hash");
        registered.setStatus("ACTIVE");
        registered.setPasswordVersion(1);
        when(envelopeService.decrypt(any(TransitEnvelope.class), eq(RegisterPayload.class))).thenReturn(payload);
        when(authService.register(payload)).thenReturn(registered);

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType("application/json")
                        .content(ENVELOPE_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.empNo").value("0123456"));

        when(authService.register(any(RegisterPayload.class)))
                .thenThrow(new BusinessException(40901, "该员工号已注册"));
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType("application/json")
                        .content(ENVELOPE_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40901));

        doThrow(new BusinessException(40102, "挑战值无效或已过期"))
                .when(challengeService).consume("challenge-token", AuthPurpose.REGISTER);
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType("application/json")
                        .content(ENVELOPE_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40102));
    }

    @Test
    void shouldChangePasswordAndInvalidateCurrentSession() throws Exception {
        MockHttpSession session = loginForSession();
        ChangePasswordPayload payload = new ChangePasswordPayload(
                "challenge-token", "CHANGE_PASSWORD", "ValidPass1!", "NewValid2!", "NewValid2!");
        when(envelopeService.decrypt(any(TransitEnvelope.class), eq(ChangePasswordPayload.class)))
                .thenReturn(payload);

        mockMvc.perform(post("/api/auth/password")
                        .session(session)
                        .with(csrf())
                        .contentType("application/json")
                        .content(ENVELOPE_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(authService).changePassword("u1", payload);
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void shouldRequireCsrfAndLogoutInvalidateSession() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(ENVELOPE_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        MockHttpSession session = loginForSession();
        mockMvc.perform(post("/api/auth/logout").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        assertThat(session.isInvalid()).isTrue();
    }

    private MockHttpSession loginForSession() throws Exception {
        LoginPayload payload = new LoginPayload("challenge-token", "LOGIN", "2036377", "ValidPass1!");
        when(envelopeService.decrypt(any(TransitEnvelope.class), eq(LoginPayload.class))).thenReturn(payload);
        when(authService.verifyLogin(payload)).thenReturn(activeUser);
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType("application/json")
                        .content(ENVELOPE_JSON))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
