package com.osplatform.platform.common.constant;

/**
 * 跨模块共享的缓存键，键格式变更必须同步读写双方。
 *
 * @author os-platform
 */
public final class CacheKeys {

    /**
     * 应用凭据缓存前缀，完整键为前缀 + appKey。
     */
    public static final String APP_CREDENTIAL_PREFIX = "os:app:cred:";

    private CacheKeys() {
    }
}
