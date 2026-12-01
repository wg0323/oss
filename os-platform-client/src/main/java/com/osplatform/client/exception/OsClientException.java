package com.osplatform.client.exception;

/**
 * SDK 统一异常：平台业务码、HTTP 状态与 requestId 原样透出，便于排障。
 *
 * @author os-platform
 */
public class OsClientException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int code;

    private final int httpStatus;

    private final String requestId;

    private final Object data;

    public OsClientException(int code, int httpStatus, String requestId, String message, Object data) {
        this(code, httpStatus, requestId, message, data, null);
    }

    public OsClientException(int code, int httpStatus, String requestId, String message, Object data, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.httpStatus = httpStatus;
        this.requestId = requestId;
        this.data = data;
    }

    public int getCode() {
        return code;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getRequestId() {
        return requestId;
    }

    public Object getData() {
        return data;
    }

    public boolean isCode(int expected) {
        return code == expected;
    }

    @Override
    public String toString() {
        return "OsClientException{code=" + code
                + ", httpStatus=" + httpStatus
                + ", requestId='" + requestId + '\''
                + ", message='" + getMessage() + '\''
                + '}';
    }
}
