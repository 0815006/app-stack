package com.stack.config;

import com.stack.auth.entity.StackUserEntity;
import com.stack.auth.mapper.StackUserMapper;
import com.stack.auth.security.SessionValidityFilter;
import com.stack.auth.security.StackUserDetails;
import com.stack.common.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = SecurityConfigTest.SecurityTestController.class,
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import({SecurityConfig.class, SecurityConfigTest.SecurityTestController.class})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StackUserMapper userMapper;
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
    }

    @Test
    void shouldAllowPublicEndpointAndRejectPrivateEndpointByDefault() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("公开"));

        mockMvc.perform(get("/api/private").header("X-Emp-No", "2036377"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));
    }

    @Test
    void shouldAcceptSessionIdentityAndRequireCsrfForWrites() throws Exception {
        MockHttpSession session = authenticatedSession();

        mockMvc.perform(get("/api/private")
                        .session(session)
                        .with(authentication(currentAuthentication())))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/private-write")
                        .session(session)
                        .with(authentication(currentAuthentication())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        mockMvc.perform(post("/api/private-write")
                        .session(session)
                        .with(authentication(currentAuthentication()))
                        .with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void shouldInvalidateExpiredOrPasswordChangedSession() throws Exception {
        MockHttpSession expired = authenticatedSession();
        expired.setAttribute(SessionValidityFilter.LOGIN_TIME_ATTRIBUTE, Instant.now().minusSeconds(13 * 3600));
        mockMvc.perform(get("/api/private")
                        .session(expired)
                        .with(authentication(currentAuthentication())))
                .andExpect(status().isUnauthorized());

        Authentication originalAuthentication = currentAuthentication();
        activeUser.setPasswordVersion(2);
        MockHttpSession changed = authenticatedSession();
        mockMvc.perform(get("/api/private")
                        .session(changed)
                        .with(authentication(originalAuthentication)))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpSession authenticatedSession() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionValidityFilter.LOGIN_TIME_ATTRIBUTE, Instant.now());
        return session;
    }

    private Authentication currentAuthentication() {
        StackUserDetails principal = new StackUserDetails(activeUser);
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }

    @RestController
    static class SecurityTestController {

        @GetMapping("/api/health")
        Result<String> health() {
            return Result.success("公开");
        }

        @GetMapping("/api/private")
        Result<String> privateData() {
            return Result.success("私有");
        }

        @PostMapping("/api/private-write")
        Result<String> write() {
            return Result.success("写入");
        }
    }
}
