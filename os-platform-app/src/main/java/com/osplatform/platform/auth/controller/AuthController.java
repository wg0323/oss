package com.osplatform.platform.auth.controller;

import com.osplatform.platform.auth.dto.LoginDTO;
import com.osplatform.platform.auth.service.AuthService;
import com.osplatform.platform.auth.vo.AdminUserVO;
import com.osplatform.platform.auth.vo.CsrfVO;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端认证接口：CSRF、登录、登出、当前用户。
 *
 * @author os-platform
 */
@Tag(name = "管理端-认证", description = "会话登录、CSRF 与当前用户")
@RestController
@RequestMapping("/admin/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "获取 CSRF Token", description = "匿名可访问；返回 token 与回传请求头名")
    @ApiResponse(responseCode = "200", description = "返回 CSRF Token")
    @GetMapping("/csrf")
    public Result<CsrfVO> csrf(HttpServletRequest request) {
        CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (token == null) {
            token = (CsrfToken) request.getAttribute("_csrf");
        }
        if (token == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "CSRF Token 未初始化");
        }
        return Result.success(new CsrfVO(token.getHeaderName(), token.getToken()));
    }

    @Operation(summary = "登录", description = "失败 5 次锁定 10 分钟；成功后写入 HttpSession")
    @ApiResponse(responseCode = "200", description = "登录成功，返回当前用户")
    @PostMapping("/login")
    public Result<AdminUserVO> login(@Valid @RequestBody LoginDTO dto, HttpServletRequest request) {
        return Result.success(authService.login(dto, request));
    }

    @Operation(summary = "登出", description = "失效当前会话")
    @ApiResponse(responseCode = "200", description = "登出成功")
    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        authService.logout(request);
        return Result.success();
    }

    @Operation(summary = "当前用户", description = "需要有效会话")
    @ApiResponse(responseCode = "200", description = "返回当前登录用户")
    @GetMapping("/me")
    public Result<AdminUserVO> me(Authentication authentication) {
        return Result.success(authService.currentUser(authentication));
    }
}
