package com.osplatform.platform.framework.idempotent;

/**
 * 幂等键状态读写，Redis Lua 原子完成/释放。
 *
 * @author os-platform
 */
public interface IdempotencyKeyService {

    IdempotencyResult acquire(String scope, String userId, String key, String fingerprint);

    void complete(String scope, String userId, String key,
                  String fingerprint, String executionId, String resultJson);

    void release(String scope, String userId, String key, String fingerprint, String executionId);
}
