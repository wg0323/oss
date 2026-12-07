package com.osplatform.platform.framework.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;

import java.util.Collections;

/**
 * OpenAPI HMAC 认证令牌。
 *
 * @author os-platform
 */
public class AppAuthenticationToken extends AbstractAuthenticationToken {

    private final AppPrincipal principal;

    public AppAuthenticationToken(AppPrincipal principal) {
        super(Collections.emptyList());
        this.principal = principal;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return principal.getSecret();
    }

    @Override
    public Object getPrincipal() {
        return principal;
    }

    @Override
    public String getName() {
        return String.valueOf(principal.getAppId());
    }
}
