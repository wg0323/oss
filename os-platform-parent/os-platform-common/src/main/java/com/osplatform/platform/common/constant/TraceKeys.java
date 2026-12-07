package com.osplatform.platform.common.constant;

/**
 * 请求链路追踪键，响应头与日志 MDC 必须保持一致。
 *
 * @author os-platform
 */
public final class TraceKeys {

    /**
     * 请求 ID 响应头名。
     */
    public static final String HEADER = "X-Request-Id";

    /**
     * 请求 ID 的日志 MDC 键。
     */
    public static final String MDC_KEY = "requestId";

    private TraceKeys() {
    }
}
