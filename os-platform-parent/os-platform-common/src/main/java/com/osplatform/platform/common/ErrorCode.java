package com.osplatform.platform.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 业务错误码与 HTTP 状态映射，定义见详细设计 §3.5。
 *
 * @author os-platform
 */
@Getter
public enum ErrorCode {

    SUCCESS(0, "success", HttpStatus.OK),

    INVALID_SIGN(40001, "签名无效", HttpStatus.BAD_REQUEST),
    TIMESTAMP_EXPIRED(40002, "时间戳超出允许偏差", HttpStatus.BAD_REQUEST),
    PARAM_INVALID(40005, "参数校验失败", HttpStatus.BAD_REQUEST),

    UNAUTHORIZED(40100, "未登录或会话已失效", HttpStatus.UNAUTHORIZED),

    APP_DISABLED(40301, "应用已禁用", HttpStatus.FORBIDDEN),

    FILE_NOT_FOUND(40401, "文件不存在或不属于该应用", HttpStatus.NOT_FOUND),
    UPLOAD_SESSION_NOT_FOUND(40402, "上传会话不存在或已失效", HttpStatus.NOT_FOUND),
    OBJECT_NOT_UPLOADED(40403, "对象尚未上传", HttpStatus.NOT_FOUND),
    APP_NOT_FOUND(40404, "应用不存在", HttpStatus.NOT_FOUND),
    RECONCILE_ITEM_NOT_FOUND(40405, "对账条目不存在", HttpStatus.NOT_FOUND),

    IDEMPOTENCY_CONFLICT(40901, "幂等键冲突：同键不同参数", HttpStatus.UNPROCESSABLE_ENTITY),
    STATUS_NOT_ALLOWED(40902, "当前状态不允许该操作", HttpStatus.CONFLICT),
    IDEMPOTENCY_PROCESSING(40903, "幂等请求处理中", HttpStatus.CONFLICT),
    PART_MISMATCH(40905, "分片核对不一致", HttpStatus.CONFLICT),

    FILE_TOO_LARGE(41301, "单文件超过上限", HttpStatus.PAYLOAD_TOO_LARGE),
    TYPE_NOT_ALLOWED(41302, "文件类型不在白名单", HttpStatus.PAYLOAD_TOO_LARGE),
    PART_RULE_VIOLATION(41303, "分片大小或数量不合规", HttpStatus.PAYLOAD_TOO_LARGE),
    SIZE_CHANNEL_MISMATCH(41304, "文件大小与上传通道不匹配", HttpStatus.PAYLOAD_TOO_LARGE),

    QUOTA_BYTES_EXCEEDED(42901, "容量配额不足", HttpStatus.TOO_MANY_REQUESTS),
    QUOTA_FILES_EXCEEDED(42902, "文件数配额不足", HttpStatus.TOO_MANY_REQUESTS),

    INTERNAL_ERROR(50000, "系统内部错误", HttpStatus.INTERNAL_SERVER_ERROR),
    MINIO_UNAVAILABLE(50001, "对象存储超时或不可用", HttpStatus.SERVICE_UNAVAILABLE),
    MINIO_ERROR(50002, "对象存储返回错误", HttpStatus.BAD_GATEWAY);

    private final int code;

    private final String message;

    private final HttpStatus httpStatus;

    ErrorCode(int code, String message, HttpStatus httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }
}
