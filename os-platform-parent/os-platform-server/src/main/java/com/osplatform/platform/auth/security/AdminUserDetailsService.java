package com.osplatform.platform.auth.security;

import com.osplatform.platform.auth.entity.SysUser;
import com.osplatform.platform.auth.service.SysUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * 管理端账号加载，供 DaoAuthenticationProvider 使用。
 *
 * @author os-platform
 */
@Service
@RequiredArgsConstructor
public class AdminUserDetailsService implements UserDetailsService {

    private final SysUserService sysUserService;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        SysUser user = sysUserService.lambdaQuery().eq(SysUser::getUsername, username).one();
        if (user == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return User.withUsername(user.getUsername())
                .password(user.getPasswordBcrypt())
                .roles(user.getRole())
                .disabled(!Integer.valueOf(1).equals(user.getStatus()))
                .build();
    }
}
