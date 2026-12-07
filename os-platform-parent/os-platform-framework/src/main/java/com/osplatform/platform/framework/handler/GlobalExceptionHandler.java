package com.osplatform.platform.framework.handler;

import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.common.Result;
import com.osplatform.platform.framework.idempotent.IdempotencyException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * 全局异常处理：业务异常按错误码映射 HTTP 状态，未知异常统一 50000。
 *
 * @author os-platform
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public ResponseEntity<Result<Object>> handleBizException(BizException ex) {
        ErrorCode errorCode = ex.getErrorCode();
        log.warn("业务异常 code={} message={}", errorCode.getCode(), ex.getMessage());
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(Result.fail(errorCode, ex.getMessage(), ex.getData()));
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<Result<Void>> handleBindException(BindException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return badRequest(message);
    }

    @ExceptionHandler({ConstraintViolationException.class, HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Result<Void>> handleParamException(Exception ex) {
        return badRequest(ex.getMessage());
    }

    @ExceptionHandler(IdempotencyException.class)
    public ResponseEntity<Result<Void>> handleIdempotencyException(IdempotencyException ex) {
        HttpStatus status = ex.getStatus();
        if (status == HttpStatus.BAD_REQUEST) {
            return ResponseEntity.status(status)
                    .body(Result.fail(ErrorCode.PARAM_INVALID, ex.getMessage(), null));
        }
        if (status == HttpStatus.CONFLICT) {
            return ResponseEntity.status(status)
                    .body(Result.fail(ErrorCode.IDEMPOTENCY_PROCESSING, ex.getMessage(), null));
        }
        if (status == HttpStatus.UNPROCESSABLE_ENTITY) {
            return ResponseEntity.status(status)
                    .body(Result.fail(ErrorCode.IDEMPOTENCY_CONFLICT, ex.getMessage(), null));
        }
        return ResponseEntity.status(status).body(Result.fail(status.value(), ex.getMessage()));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<Void>> handleNoResourceFound(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Result.fail(404, "接口不存在"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleUnknownException(Exception ex) {
        log.error("未处理异常", ex);
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.getHttpStatus()).body(Result.fail(ErrorCode.INTERNAL_ERROR));
    }

    private ResponseEntity<Result<Void>> badRequest(String message) {
        String detail = message == null || message.isEmpty() ? ErrorCode.PARAM_INVALID.getMessage() : message;
        return ResponseEntity.status(ErrorCode.PARAM_INVALID.getHttpStatus())
                .body(Result.fail(ErrorCode.PARAM_INVALID, detail, null));
    }
}
