package com.osplatform.platform.framework.security;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

import java.io.Serializable;

/**
 * OpenAPI 调用方身份。
 *
 * @author os-platform
 */
@Getter
@ToString(exclude = "secret")
@RequiredArgsConstructor
public class AppPrincipal implements Serializable {

    private final Long appId;

    private final String appKey;

    private final String secret;
}
