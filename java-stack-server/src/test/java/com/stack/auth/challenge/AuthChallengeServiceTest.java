package com.stack.auth.challenge;

import com.stack.auth.entity.AuthChallengeEntity;
import com.stack.auth.mapper.AuthChallengeMapper;
import com.stack.common.BusinessException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthChallengeServiceTest {

    @Test
    void shouldStoreOnlyHashAndExpireInTwoMinutes() throws Exception {
        AuthChallengeMapper mapper = mock(AuthChallengeMapper.class);
        AuthChallengeService service = new AuthChallengeService(mapper);

        AuthChallengeService.IssuedChallenge issued = service.issue(AuthPurpose.LOGIN);

        ArgumentCaptor<AuthChallengeEntity> captor = ArgumentCaptor.forClass(AuthChallengeEntity.class);
        verify(mapper).insert(captor.capture());
        AuthChallengeEntity saved = captor.getValue();
        String expectedHash = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(issued.token().getBytes(StandardCharsets.UTF_8)));

        assertThat(issued.token()).hasSizeGreaterThanOrEqualTo(43);
        assertThat(saved.getTokenHash()).isEqualTo(expectedHash);
        assertThat(saved.getTokenHash()).isNotEqualTo(issued.token());
        assertThat(saved.getPurpose()).isEqualTo(AuthPurpose.LOGIN.name());
        assertThat(saved.getExpiresAt()).isAfter(saved.getCreateTime().plusSeconds(119));
        assertThat(saved.getExpiresAt()).isBefore(saved.getCreateTime().plusSeconds(121));
    }

    @Test
    void shouldConsumeOnlyOnceUnderConcurrency() throws Exception {
        AuthChallengeMapper mapper = mock(AuthChallengeMapper.class);
        AtomicInteger remaining = new AtomicInteger(1);
        when(mapper.consume(any(), eq(AuthPurpose.LOGIN.name()), any(LocalDateTime.class)))
                .thenAnswer(invocation -> remaining.getAndUpdate(value -> 0) > 0 ? 1 : 0);
        AuthChallengeService service = new AuthChallengeService(mapper);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);

        var first = executor.submit(() -> {
            start.await();
            return consumes(service);
        });
        var second = executor.submit(() -> {
            start.await();
            return consumes(service);
        });
        start.countDown();

        int successCount = (first.get(3, TimeUnit.SECONDS) ? 1 : 0)
                + (second.get(3, TimeUnit.SECONDS) ? 1 : 0);
        executor.shutdownNow();

        assertThat(successCount).isEqualTo(1);
        verify(mapper, times(2)).consume(any(), eq(AuthPurpose.LOGIN.name()), any(LocalDateTime.class));
    }

    @Test
    void shouldRejectAlreadyUsedOrExpiredChallenge() {
        AuthChallengeMapper mapper = mock(AuthChallengeMapper.class);
        when(mapper.consume(any(), eq(AuthPurpose.REGISTER.name()), any(LocalDateTime.class))).thenReturn(0);
        AuthChallengeService service = new AuthChallengeService(mapper);

        assertThatThrownBy(() -> service.consume("token", AuthPurpose.REGISTER))
                .isInstanceOf(BusinessException.class)
                .hasMessage("挑战值无效或已过期");
    }

    private boolean consumes(AuthChallengeService service) {
        try {
            service.consume("same-token", AuthPurpose.LOGIN);
            return true;
        } catch (BusinessException exception) {
            return false;
        }
    }
}
