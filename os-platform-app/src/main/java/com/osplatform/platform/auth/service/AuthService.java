package com.osplatform.platform.auth.service;

import com.osplatform.platform.auth.dto.LoginDTO;
import com.osplatform.platform.auth.vo.AdminUserVO;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;

/**
 * 管理端认证 Service。
 *
 * @author os-platform
 */
public interface AuthService {

    AdminUserVO login(LoginDTO dto, HttpServletRequest request);

    AdminUserVO currentUser(Authentication authentication);

    void logout(HttpServletRequest request);
}
