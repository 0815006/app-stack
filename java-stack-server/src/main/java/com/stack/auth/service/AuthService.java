package com.stack.auth.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.stack.auth.dto.AuthPayloads.ChangePasswordPayload;
import com.stack.auth.dto.AuthPayloads.LoginPayload;
import com.stack.auth.dto.AuthPayloads.RegisterPayload;
import com.stack.auth.entity.StackUserEntity;
import com.stack.auth.mapper.StackUserMapper;
import com.stack.auth.password.PasswordPolicy;
import com.stack.common.BusinessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 用户注册、登录校验和修改密码领域服务。
 */
@Service
public class AuthService {

    private static final String EMP_NO_REGEX = "^\\d{7}$";
    private static final int MAX_LOGIN_FAILURES = 5;
    private static final int LOCK_MINUTES = 15;

    private final StackUserMapper userMapper;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final String dummyPasswordHash;

    public AuthService(StackUserMapper userMapper,
                       PasswordPolicy passwordPolicy,
                       PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public StackUserEntity register(RegisterPayload payload) {
        validateEmpNo(payload.empNo());
        String name = validateName(payload.name());
        validateConfirmation(payload.password(), payload.confirmPassword());
        passwordPolicy.validate(payload.password(), payload.empNo(), name);

        StackUserEntity user = new StackUserEntity();
        user.setId(IdWorker.getIdStr());
        user.setEmpNo(payload.empNo());
        user.setName(name);
        user.setPasswordHash(passwordEncoder.encode(payload.password()));
        user.setStatus("ACTIVE");
        user.setFailedLoginCount(0);
        user.setPasswordVersion(1);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(40901, "该员工号已注册");
        }
        return user;
    }

    @Transactional
    public StackUserEntity verifyLogin(LoginPayload payload) {
        validateEmpNo(payload.empNo());
        String password = payload.password() == null ? "" : payload.password();
        StackUserEntity user = userMapper.selectByEmpNo(payload.empNo());
        if (user == null) {
            passwordEncoder.matches(password, dummyPasswordHash);
            throw loginFailed();
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(LocalDateTime.now())) {
            throw new BusinessException(42301, "账户已锁定，请稍后重试");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw loginFailed();
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            recordLoginFailure(user);
            throw loginFailed();
        }
        userMapper.updateLoginSuccess(user.getId(), LocalDateTime.now());
        return user;
    }

    @Transactional
    public void changePassword(String userId, ChangePasswordPayload payload) {
        StackUserEntity user = userMapper.selectById(userId);
        if (user == null || !"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(40100, "登录已过期，请重新登录");
        }
        if (!passwordEncoder.matches(payload.currentPassword(), user.getPasswordHash())) {
            throw new BusinessException(40103, "原密码错误");
        }
        validateConfirmation(payload.newPassword(), payload.confirmPassword());
        passwordPolicy.validate(payload.newPassword(), user.getEmpNo(), user.getName());
        if (passwordEncoder.matches(payload.newPassword(), user.getPasswordHash())) {
            throw new BusinessException(40002, "新密码不能与原密码相同");
        }
        String passwordHash = passwordEncoder.encode(payload.newPassword());
        int affected = userMapper.updatePassword(user.getId(), passwordHash, LocalDateTime.now());
        if (affected != 1) {
            throw new BusinessException(50001, "修改密码失败，请稍后重试");
        }
    }

    private void recordLoginFailure(StackUserEntity user) {
        int failures = (user.getFailedLoginCount() == null ? 0 : user.getFailedLoginCount()) + 1;
        LocalDateTime lockedUntil = failures >= MAX_LOGIN_FAILURES
                ? LocalDateTime.now().plusMinutes(LOCK_MINUTES)
                : null;
        userMapper.updateLoginFailure(user.getId(), failures, lockedUntil);
    }

    private void validateEmpNo(String empNo) {
        if (empNo == null || !empNo.matches(EMP_NO_REGEX)) {
            throw new BusinessException(40011, "员工号必须为 7 位数字");
        }
    }

    private String validateName(String name) {
        String normalized = name == null ? "" : name.trim();
        int length = normalized.codePointCount(0, normalized.length());
        if (length < 1 || length > 50) {
            throw new BusinessException(40012, "姓名长度必须为 1 到 50 个字符");
        }
        return normalized;
    }

    private void validateConfirmation(String password, String confirmation) {
        if (password == null || !password.equals(confirmation)) {
            throw new BusinessException(40013, "两次输入的密码不一致");
        }
    }

    private BusinessException loginFailed() {
        return new BusinessException(40101, "员工号或密码错误");
    }
}
