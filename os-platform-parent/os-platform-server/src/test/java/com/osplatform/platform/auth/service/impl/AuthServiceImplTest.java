package com.osplatform.platform.auth.service.impl;

import com.osplatform.platform.auth.dto.LoginDTO;
import com.osplatform.platform.auth.service.SysUserService;
import com.osplatform.platform.common.BizException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 登录失败 5 次锁定与失败计数。
 *
 * @author os-platform
 */
class AuthServiceImplTest {

    private static final String FAIL_KEY = "os:admin:login:fail:admin";

    private AuthenticationManager authenticationManager;

    private ValueOperations<String, String> valueOperations;

    private StringRedisTemplate redisTemplate;

    private AuthServiceImpl authService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        authenticationManager = mock(AuthenticationManager.class);
        SysUserService sysUserService = mock(SysUserService.class);
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        this.redisTemplate = redisTemplate;
        authService = new AuthServiceImpl(authenticationManager, sysUserService, redisTemplate);
    }

    @Test
    void lockedUserIsRejectedBeforeAuthentication() {
        when(valueOperations.get(FAIL_KEY)).thenReturn("5");

        assertThatThrownBy(() -> authService.login(loginDTO(), new MockHttpServletRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("登录失败次数过多");
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void wrongPasswordRecordsFailureAndLocksForTenMinutes() {
        when(valueOperations.get(FAIL_KEY)).thenReturn("2");
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("bad credentials"));
        when(valueOperations.increment(FAIL_KEY)).thenReturn(3L);

        assertThatThrownBy(() -> authService.login(loginDTO(), new MockHttpServletRequest()))
                .isInstanceOf(BizException.class)
                .hasMessage("用户名或密码错误");
        verify(valueOperations).increment(FAIL_KEY);
        verify(redisTemplate, never()).expire(eq(FAIL_KEY), any(Duration.class));
    }

    @Test
    void firstFailureSetsLockTtl() {
        when(valueOperations.get(FAIL_KEY)).thenReturn(null);
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("bad credentials"));
        when(valueOperations.increment(FAIL_KEY)).thenReturn(1L);

        assertThatThrownBy(() -> authService.login(loginDTO(), new MockHttpServletRequest()))
                .isInstanceOf(BizException.class);
        verify(redisTemplate).expire(FAIL_KEY, Duration.ofMinutes(10));
    }

    private LoginDTO loginDTO() {
        LoginDTO dto = new LoginDTO();
        dto.setUsername("admin");
        dto.setPassword("wrong-password");
        return dto;
    }
}
