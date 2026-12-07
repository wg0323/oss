package com.osplatform.platform.framework.idempotent;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 幂等校验异常，携带真实 HTTP 状态码。
 *
 * @author os-platform
 */
@Getter
public class IdempotencyException extends RuntimeException {

    private final HttpStatus status;

    public IdempotencyException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
