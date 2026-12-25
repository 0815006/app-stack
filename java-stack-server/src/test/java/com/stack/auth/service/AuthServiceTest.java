package com.stack.auth.service;

import com.stack.auth.dto.AuthPayloads.ChangePasswordPayload;
import com.stack.auth.dto.AuthPayloads.LoginPayload;
import com.stack.auth.dto.AuthPayloads.RegisterPayload;
import com.stack.auth.entity.StackUserEntity;
import com.stack.auth.mapper.StackUserMapper;
import com.stack.auth.password.PasswordPolicy;
import com.stack.common.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private StackUserMapper userMapper;
    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userMapper = mock(StackUserMapper.class);
        passwordEncoder = mock(PasswordEncoder.class);
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-password");
        authService = new AuthService(userMapper, new PasswordPolicy(), passwordEncoder);
    }

    @Test
    void shouldRegisterActiveUserAndPreserveLeadingZeroEmployeeNumber() {
        when(userMapper.insert(any(StackUserEntity.class))).thenReturn(1);

        StackUserEntity user = authService.register(new RegisterPayload(
                "0123456", "测试用户", "ValidPass1!", "ValidPass1!"));

        assertThat(user.getEmpNo()).isEqualTo("0123456");
        assertThat(user.getName()).isEqualTo("测试用户");
        assertThat(user.getStatus()).isEqualTo("ACTIVE");
        assertThat(user.getPasswordHash()).isEqualTo("encoded-password");
        assertThat(user.getPasswordVersion()).isEqualTo(1);
        verify(passwordEncoder).encode("ValidPass1!");
    }

    @Test
    void shouldRejectDuplicateEmployeeNumberAndInvalidRegistration() {
        when(userMapper.insert(any(StackUserEntity.class))).thenThrow(new DuplicateKeyException("duplicate"));

        assertThatThrownBy(() -> authService.register(new RegisterPayload(
                "2036377", "重复用户", "ValidPass1!", "ValidPass1!")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("该员工号已注册");
        assertThatThrownBy(() -> authService.register(new RegisterPayload(
                "203637", "测试用户", "ValidPass1!", "ValidPass1!")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("员工号必须为 7 位数字");
        assertThatThrownBy(() -> authService.register(new RegisterPayload(
                "7654321", "测试用户", "ValidPass1!", "ValidPass2!")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("两次输入的密码不一致");
    }

    @Test
    void shouldUseUniformFailureAndLockAfterFiveFailures() {
        StackUserEntity user = user("1", "2036377", "encoded");
        user.setFailedLoginCount(4);
        when(userMapper.selectByEmpNo("2036377")).thenReturn(user);
        when(passwordEncoder.matches("WrongPass1!", "encoded")).thenReturn(false);

        assertThatThrownBy(() -> authService.verifyLogin(new LoginPayload("2036377", "WrongPass1!")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("员工号或密码错误")
                .extracting("code")
                .isEqualTo(40101);
        verify(userMapper).updateLoginFailure(eq("1"), eq(5), any(LocalDateTime.class));

        when(userMapper.selectByEmpNo("7654321")).thenReturn(null);
        assertThatThrownBy(() -> authService.verifyLogin(new LoginPayload("7654321", "WrongPass1!")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("员工号或密码错误");
    }

    @Test
    void shouldRejectLockedAccountAndAcceptValidLogin() {
        StackUserEntity locked = user("1", "2036377", "encoded");
        locked.setLockedUntil(LocalDateTime.now().plusMinutes(5));
        when(userMapper.selectByEmpNo("2036377")).thenReturn(locked);

        assertThatThrownBy(() -> authService.verifyLogin(new LoginPayload("2036377", "ValidPass1!")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("账户已锁定，请稍后重试");

        StackUserEntity active = user("2", "0123456", "encoded");
        when(userMapper.selectByEmpNo("0123456")).thenReturn(active);
        when(passwordEncoder.matches("ValidPass1!", "encoded")).thenReturn(true);

        assertThat(authService.verifyLogin(new LoginPayload("0123456", "ValidPass1!"))).isSameAs(active);
        verify(userMapper).updateLoginSuccess(eq("2"), any(LocalDateTime.class));
    }

    @Test
    void shouldValidateCurrentPasswordBeforeChangingAndInvalidateOldSessions() {
        StackUserEntity user = user("1", "2036377", "old-hash");
        when(userMapper.selectById("1")).thenReturn(user);
        when(passwordEncoder.matches("WrongPass1!", "old-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.changePassword("1", new ChangePasswordPayload(
                "WrongPass1!", "NewValid2!", "NewValid2!")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("原密码错误");
        verify(userMapper, never()).updatePassword(anyString(), anyString(), any());

        when(passwordEncoder.matches("OldPass1!", "old-hash")).thenReturn(true);
        when(passwordEncoder.matches("OldPass1!", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewValid2!")).thenReturn("new-hash");
        when(userMapper.updatePassword(eq("1"), eq("new-hash"), any(LocalDateTime.class))).thenReturn(1);

        authService.changePassword("1", new ChangePasswordPayload(
                "OldPass1!", "NewValid2!", "NewValid2!"));

        verify(userMapper).updatePassword(eq("1"), eq("new-hash"), any(LocalDateTime.class));
    }

    private StackUserEntity user(String id, String empNo, String hash) {
        StackUserEntity user = new StackUserEntity();
        user.setId(id);
        user.setEmpNo(empNo);
        user.setName("测试用户");
        user.setPasswordHash(hash);
        user.setStatus("ACTIVE");
        user.setFailedLoginCount(0);
        user.setPasswordVersion(1);
        return user;
    }
}
