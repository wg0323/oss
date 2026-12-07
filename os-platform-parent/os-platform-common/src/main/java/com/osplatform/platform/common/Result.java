package com.osplatform.platform.common;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.osplatform.platform.common.constant.TraceKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import org.slf4j.MDC;

/**
 * 统一响应体，成功与失败共用。
 *
 * @param <T> 业务数据类型
 * @author os-platform
 */
@Getter
@Schema(description = "统一响应体")
@JsonIgnoreProperties(ignoreUnknown = true)
public class Result<T> {

    @Schema(description = "业务码，0 表示成功", example = "0")
    private final int code;

    @Schema(description = "提示信息", example = "success")
    private final String message;

    @Schema(description = "业务数据")
    private final T data;

    @Schema(description = "请求ID（与响应头 X-Request-Id 一致）")
    private final String requestId;

    private Result(int code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.requestId = MDC.get(TraceKeys.MDC_KEY);
    }

    public static <T> Result<T> success(T data) {
        return new Result<>(ErrorCode.SUCCESS.getCode(), ErrorCode.SUCCESS.getMessage(), data);
    }

    /**
     * 幂等重放反序列化入口，requestId 使用当前请求的 MDC 值。
     */
    @JsonCreator
    public static <T> Result<T> of(@JsonProperty("code") int code,
                                   @JsonProperty("message") String message,
                                   @JsonProperty("data") T data) {
        return new Result<>(code, message, data);
    }

    public static Result<Void> success() {
        return success(null);
    }

    public static <T> Result<T> fail(ErrorCode errorCode) {
        return new Result<>(errorCode.getCode(), errorCode.getMessage(), null);
    }

    public static <T> Result<T> fail(ErrorCode errorCode, T data) {
        return new Result<>(errorCode.getCode(), errorCode.getMessage(), data);
    }

    public static <T> Result<T> fail(ErrorCode errorCode, String message, T data) {
        return new Result<>(errorCode.getCode(), message, data);
    }

    public static <T> Result<T> fail(int code, String message) {
        return new Result<>(code, message, null);
    }
}
