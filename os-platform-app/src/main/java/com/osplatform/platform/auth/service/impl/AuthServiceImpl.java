package com.osplatform.platform.auth.service.impl;

import com.osplatform.platform.auth.dto.LoginDTO;
import com.osplatform.platform.auth.entity.SysUser;
import com.osplatform.platform.auth.service.AuthService;
import com.osplatform.platform.auth.service.SysUserService;
import com.osplatform.platform.auth.vo.AdminUserVO;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 管理端认证实现：登录失败 5 次锁定 10 分钟，会话写入 HttpSession。
 *
 * @author os-platform
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final int MAX_FAILURES = 5;

    private static final Duration LOCK_TTL = Duration.ofMinutes(10);

    private static final String FAIL_KEY_PREFIX = "os:admin:login:fail:";

    private final AuthenticationManager authenticationManager;

    private final SysUserService sysUserService;

    private final StringRedisTemplate redisTemplate;

    @Override
    public AdminUserVO login(LoginDTO dto, HttpServletRequest request) {
        String username = dto.getUsername().trim();
        ensureNotLocked(username);
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, dto.getPassword()));
        } catch (AuthenticationException ex) {
            recordFailure(username);
            log.warn("管理端登录失败 username={}", username);
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        redisTemplate.delete(FAIL_KEY_PREFIX + username);
        saveSession(request, authentication);
        sysUserService.lambdaUpdate()
                .eq(SysUser::getUsername, username)
                .set(SysUser::getLastLoginTime, LocalDateTime.now())
                .update();
        return buildUserVo(username);
    }

    @Override
    public AdminUserVO currentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return buildUserVo(authentication.getName());
    }

    @Override
    public void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
    }

    private void ensureNotLocked(String username) {
        String value = redisTemplate.opsForValue().get(FAIL_KEY_PREFIX + username);
        if (value != null && parseFailures(value) >= MAX_FAILURES) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录失败次数过多，请 10 分钟后重试");
        }
    }

    private void recordFailure(String username) {
        Long count = redisTemplate.opsForValue().increment(FAIL_KEY_PREFIX + username);
        if (count != null && count == 1L) {
            redisTemplate.expire(FAIL_KEY_PREFIX + username, LOCK_TTL);
        }
    }

    private int parseFailures(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private void saveSession(HttpServletRequest request, Authentication authentication) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        request.getSession(true).setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
    }

    private AdminUserVO buildUserVo(String username) {
        SysUser user = sysUserService.lambdaQuery().eq(SysUser::getUsername, username).one();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        AdminUserVO vo = new AdminUserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRole(user.getRole());
        vo.setLastLoginTime(user.getLastLoginTime());
        return vo;
    }
}
