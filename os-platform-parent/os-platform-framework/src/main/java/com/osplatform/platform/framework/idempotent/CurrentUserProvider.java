package com.osplatform.platform.framework.idempotent;

/**
 * 当前登录用户标识，供幂等键隔离使用。
 *
 * @author os-platform
 */
public interface CurrentUserProvider {

    /**
     * 返回稳定的用户 ID；未登录返回 null。
     */
    String getUserId();
}
