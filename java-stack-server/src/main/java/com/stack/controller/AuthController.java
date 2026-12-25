package com.stack.controller;

import com.stack.auth.challenge.AuthChallengeService;
import com.stack.auth.challenge.AuthPurpose;
import com.stack.auth.dto.AuthPayloads.ChangePasswordPayload;
import com.stack.auth.dto.AuthPayloads.LoginPayload;
import com.stack.auth.dto.AuthPayloads.RegisterPayload;
import com.stack.auth.dto.AuthResponse;
import com.stack.auth.dto.TransitEnvelope;
import com.stack.auth.entity.StackUserEntity;
import com.stack.auth.security.CurrentUserContext;
import com.stack.auth.security.SessionValidityFilter;
import com.stack.auth.security.StackUserDetails;
import com.stack.auth.service.AuthService;
import com.stack.auth.throttle.ClientAddressResolver;
import com.stack.auth.throttle.LoginThrottleService;
import com.stack.auth.transit.AuthEnvelopeService;
import com.stack.common.BusinessException;
import com.stack.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * 登录、注册、当前用户、修改密码和退出接口。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthEnvelopeService envelopeService;
    private final AuthChallengeService challengeService;
    private final AuthService authService;
    private final SecurityContextRepository securityContextRepository;
    private final LoginThrottleService loginThrottleService;
    private final ClientAddressResolver clientAddressResolver;

    public AuthController(AuthEnvelopeService envelopeService,
                          AuthChallengeService challengeService,
                          AuthService authService,
                          SecurityContextRepository securityContextRepository,
                          LoginThrottleService loginThrottleService,
                          ClientAddressResolver clientAddressResolver) {
        this.envelopeService = envelopeService;
        this.challengeService = challengeService;
        this.authService = authService;
        this.securityContextRepository = securityContextRepository;
        this.loginThrottleService = loginThrottleService;
        this.clientAddressResolver = clientAddressResolver;
    }

    @GetMapping("/me")
    public Result<AuthResponse.CurrentUser> currentUser() {
        return Result.success(CurrentUserContext.optionalUser()
                .map(user -> AuthResponse.CurrentUser.authenticated(user.getEmpNo(), user.getName()))
                .orElseGet(AuthResponse.CurrentUser::guest));
    }

    @PostMapping("/login")
    public Result<AuthResponse.User> login(@RequestBody TransitEnvelope envelope,
                                           HttpServletRequest request,
                                           HttpServletResponse response) {
        LoginPayload payload = envelopeService.decrypt(envelope, LoginPayload.class);
        String clientAddress = clientAddressResolver.resolve(request);
        loginThrottleService.checkAllowed(payload.empNo(), clientAddress);
        verifyChallenge(envelope, payload.challengeToken(), payload.purpose(), AuthPurpose.LOGIN);
        StackUserEntity user;
        try {
            user = authService.verifyLogin(payload);
        } catch (BusinessException exception) {
            if (exception.getCode() == 40101) {
                loginThrottleService.recordFailure(payload.empNo(), clientAddress);
            }
            throw exception;
        }
        loginThrottleService.recordSuccess(payload.empNo(), clientAddress);
        createSession(user, request, response);
        return Result.success(new AuthResponse.User(user.getEmpNo(), user.getName()));
    }

    @PostMapping("/register")
    public Result<AuthResponse.User> register(@RequestBody TransitEnvelope envelope,
                                              HttpServletRequest request,
                                              HttpServletResponse response) {
        RegisterPayload payload = envelopeService.decrypt(envelope, RegisterPayload.class);
        verifyChallenge(envelope, payload.challengeToken(), payload.purpose(), AuthPurpose.REGISTER);
        StackUserEntity user = authService.register(payload);
        createSession(user, request, response);
        return Result.success(new AuthResponse.User(user.getEmpNo(), user.getName()));
    }

    @PostMapping("/password")
    public Result<Void> changePassword(@RequestBody TransitEnvelope envelope,
                                       HttpServletRequest request) {
        StackUserDetails currentUser = CurrentUserContext.requireUser();
        ChangePasswordPayload payload = envelopeService.decrypt(envelope, ChangePasswordPayload.class);
        verifyChallenge(envelope, payload.challengeToken(), payload.purpose(), AuthPurpose.CHANGE_PASSWORD);
        authService.changePassword(currentUser.getUserId(), payload);
        invalidateSession(request);
        return Result.success();
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        invalidateSession(request);
        return Result.success();
    }

    private void verifyChallenge(TransitEnvelope envelope,
                                 String payloadToken,
                                 String payloadPurpose,
                                 AuthPurpose expectedPurpose) {
        if (envelope.challengeToken() == null || !envelope.challengeToken().equals(payloadToken)
                || !expectedPurpose.name().equals(payloadPurpose)) {
            throw new BusinessException(40102, "挑战值无效或已过期");
        }
        challengeService.consume(payloadToken, expectedPurpose);
    }

    private void createSession(StackUserEntity user,
                               HttpServletRequest request,
                               HttpServletResponse response) {
        HttpSession existingSession = request.getSession(false);
        if (existingSession != null) {
            existingSession.invalidate();
        }
        HttpSession session = request.getSession(true);
        session.setAttribute(SessionValidityFilter.LOGIN_TIME_ATTRIBUTE, Instant.now());

        StackUserDetails principal = new StackUserDetails(user);
        UsernamePasswordAuthenticationToken authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }

    private void invalidateSession(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
    }
}
