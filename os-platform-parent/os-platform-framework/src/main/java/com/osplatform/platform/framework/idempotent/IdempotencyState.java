package com.osplatform.platform.framework.idempotent;

/**
 * 幂等抢占结果状态。
 *
 * @author os-platform
 */
public enum IdempotencyState {

    FIRST_TIME,

    DUPLICATE,

    CONFLICT,

    PAYLOAD_MISMATCH,

    RESULT_TOO_LARGE
}
