package com.osplatform.platform.framework.security;

/**
 * 应用凭据来源，由业务模块实现，框架只依赖本接口。
 *
 * @author os-platform
 */
public interface AppCredentialSource {

    /**
     * 按 appKey 查询应用凭据。
     *
     * @param appKey 应用标识
     * @return 凭据快照，不存在返回 null
     */
    AppCredential findByAppKey(String appKey);
}
