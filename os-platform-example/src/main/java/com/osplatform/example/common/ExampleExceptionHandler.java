package com.osplatform.example.common;

import com.osplatform.client.exception.OsClientException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * 示例全局异常处理：平台异常透出 code/httpStatus/requestId，未知异常不暴露细节。
 *
 * @author os-platform
 */
@Slf4j
@RestControllerAdvice
public class ExampleExceptionHandler {

    private static final int PARAM_INVALID_CODE = 40005;

    private static final int INTERNAL_ERROR_CODE = 50000;

    @ExceptionHandler(OsClientException.class)
    public ResponseEntity<ExampleError> handleOsClientException(OsClientException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getHttpStatus());
        if (status == null || !status.isError()) {
            status = HttpStatus.BAD_GATEWAY;
        }
        log.warn("示例平台调用失败 code={} status={} requestId={}",
                ex.getCode(), status.value(), ex.getRequestId());
        return ResponseEntity.status(status)
                .body(new ExampleError(ex.getCode(), ex.getMessage(), ex.getRequestId()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public ResponseEntity<ExampleError> handleBindException(BindException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return badRequest(message);
    }

    @ExceptionHandler({ConstraintViolationException.class, HttpMessageNotReadableException.class,
            IllegalArgumentException.class})
    public ResponseEntity<ExampleError> handleParamException(Exception ex) {
        return badRequest(ex.getMessage());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ExampleError> handleNoResourceFound(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ExampleError(HttpStatus.NOT_FOUND.value(), "资源不存在", null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ExampleError> handleUnknownException(Exception ex) {
        log.error("示例服务未处理异常", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ExampleError(INTERNAL_ERROR_CODE, "示例服务内部错误", null));
    }

    private ResponseEntity<ExampleError> badRequest(String message) {
        String detail = message == null || message.isEmpty() ? "参数校验失败" : message;
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ExampleError(PARAM_INVALID_CODE, detail, null));
    }
}
