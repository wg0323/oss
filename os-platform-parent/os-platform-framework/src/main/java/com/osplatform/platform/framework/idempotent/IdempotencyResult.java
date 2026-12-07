package com.osplatform.platform.framework.idempotent;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 幂等抢占结果。
 *
 * @author os-platform
 */
@Getter
@RequiredArgsConstructor
public class IdempotencyResult {

    private final IdempotencyState state;

    private final String resultJson;

    private final String executionId;

    public static IdempotencyResult firstTime(String executionId) {
        return new IdempotencyResult(IdempotencyState.FIRST_TIME, null, executionId);
    }

    public static IdempotencyResult duplicate(String resultJson) {
        return new IdempotencyResult(IdempotencyState.DUPLICATE, resultJson, null);
    }

    public static IdempotencyResult conflict() {
        return new IdempotencyResult(IdempotencyState.CONFLICT, null, null);
    }

    public static IdempotencyResult payloadMismatch() {
        return new IdempotencyResult(IdempotencyState.PAYLOAD_MISMATCH, null, null);
    }

    public static IdempotencyResult resultTooLarge() {
        return new IdempotencyResult(IdempotencyState.RESULT_TOO_LARGE, null, null);
    }
}
