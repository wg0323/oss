package com.osplatform.platform.framework.security;

/**
 * 应用凭据快照，由业务模块实现来源查询后交给框架缓存与解密。
 *
 * @param appId        应用ID
 * @param appSecretEnc 加密后的应用密钥
 * @param status       状态：1-启用，0-禁用
 * @author os-platform
 */
public record AppCredential(Long appId, String appSecretEnc, Integer status) {
}
