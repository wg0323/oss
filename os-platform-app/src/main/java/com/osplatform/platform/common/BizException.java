package com.osplatform.platform.common;

import lombok.Getter;

/**
 * 业务异常，携带错误码与可选明细数据（如分片差异）。
 *
 * @author os-platform
 */
@Getter
public class BizException extends RuntimeException {

    private final ErrorCode errorCode;

    private final transient Object data;

    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
        this.data = null;
    }

    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.data = null;
    }

    public BizException(ErrorCode errorCode, String message, Object data) {
        super(message);
        this.errorCode = errorCode;
        this.data = data;
    }
}
