package com.osplatform.client.internal;

/**
 * 平台业务码与 SDK 本地错误码；负数为 SDK 本地码，正数与平台 ErrorCode 一致。
 *
 * @author os-platform
 */
public final class ErrorCodes {

    public static final int SUCCESS = 0;

    public static final int TIMESTAMP_EXPIRED = 40002;

    public static final int IDEMPOTENCY_PROCESSING = 40903;

    public static final int PART_MISMATCH = 40905;

    public static final int FILE_TOO_LARGE = 41301;

    public static final int SIZE_CHANNEL_MISMATCH = 41304;

    public static final int NETWORK_ERROR = -1;

    public static final int LOCAL_IO_ERROR = -2;

    public static final int DATA_PLANE_ERROR = -3;

    public static final int PROTOCOL_ERROR = -4;

    private ErrorCodes() {
    }
}
