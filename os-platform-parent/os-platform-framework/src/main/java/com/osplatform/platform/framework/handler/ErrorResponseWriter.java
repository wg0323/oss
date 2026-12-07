package com.osplatform.platform.framework.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.common.Result;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 在过滤器与 Security 处理器中输出统一 JSON 错误体。
 *
 * @author os-platform
 */
public final class ErrorResponseWriter {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private ErrorResponseWriter() {
    }

    public static void write(HttpServletResponse response, ErrorCode errorCode) {
        write(response, errorCode.getHttpStatus().value(), errorCode, errorCode.getMessage());
    }

    public static void write(HttpServletResponse response, int status, ErrorCode errorCode, String message) {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        try {
            Result<Void> body = Result.fail(errorCode, message, null);
            response.getWriter().write(OBJECT_MAPPER.writeValueAsString(body));
        } catch (IOException ex) {
            throw new IllegalStateException("写出错误响应失败", ex);
        }
    }

    public static void write(HttpServletResponse response, int status, String message) {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        try {
            Result<Void> body = Result.fail(status, message);
            response.getWriter().write(OBJECT_MAPPER.writeValueAsString(body));
        } catch (IOException ex) {
            throw new IllegalStateException("写出错误响应失败", ex);
        }
    }
}
