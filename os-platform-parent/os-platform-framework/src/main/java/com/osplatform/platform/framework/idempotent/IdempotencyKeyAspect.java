package com.osplatform.platform.framework.idempotent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 幂等切面：校验 Idempotency-Key 与 Content-Digest，指纹抢占、重放与释放。
 *
 * @author os-platform
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class IdempotencyKeyAspect {

    private static final String HEADER_KEY = "Idempotency-Key";

    private static final String HEADER_CONTENT_DIGEST = "Content-Digest";

    private static final Pattern KEY_CHARSET = Pattern.compile("^[A-Za-z0-9_-]+$");

    private static final Pattern CONTENT_DIGEST = Pattern.compile("^sha-256=:([A-Za-z0-9+/]{43}=):$");

    private final IdempotencyKeyService idempotencyKeyService;

    private final CurrentUserProvider currentUserProvider;

    private final IdempotencyProperties properties;

    private final ObjectMapper objectMapper;

    @Around("@annotation(idempotent)")
    public Object around(ProceedingJoinPoint point, Idempotent idempotent) throws Throwable {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes) || !idempotent.enabled()) {
            return point.proceed();
        }

        HttpServletRequest request = ((ServletRequestAttributes) attributes).getRequest();
        String key = validateKey(resolveKey(request));
        String bodyDigest = resolveBodyDigest(request);
        String fingerprint = fingerprint(request, bodyDigest);

        Method method = ((MethodSignature) point.getSignature()).getMethod();
        String scope = idempotent.scope().isEmpty()
                ? method.getDeclaringClass().getSimpleName() + "." + method.getName()
                : idempotent.scope();
        String userId = currentUserProvider.getUserId();
        if (userId == null || userId.isEmpty()) {
            userId = "anonymous";
        }

        IdempotencyResult result = idempotencyKeyService.acquire(scope, userId, key, fingerprint);
        switch (result.getState()) {
            case CONFLICT:
                throw new IdempotencyException(HttpStatus.CONFLICT,
                        "相同请求正在处理中，请稍后用同一 Idempotency-Key 重试");
            case PAYLOAD_MISMATCH:
                throw new IdempotencyException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "该 Idempotency-Key 已被不同请求使用");
            case RESULT_TOO_LARGE:
                throw new IdempotencyException(HttpStatus.CONFLICT,
                        "首次结果未缓存，请通过查询接口确认业务状态");
            case DUPLICATE:
                return deserialize(result.getResultJson(), method);
            case FIRST_TIME:
            default:
                break;
        }

        String executionId = result.getExecutionId();
        Object value;
        try {
            value = point.proceed();
        } catch (Throwable ex) {
            releaseQuietly(scope, userId, key, fingerprint, executionId);
            throw ex;
        }
        completeQuietly(scope, userId, key, fingerprint, executionId, value);
        return value;
    }

    private String resolveKey(HttpServletRequest request) {
        String raw = request.getHeader(HEADER_KEY);
        if (raw == null || raw.trim().isEmpty()) {
            throw new IdempotencyException(HttpStatus.BAD_REQUEST, "缺少 Idempotency-Key 请求头");
        }
        String key = raw.trim();
        if (key.length() >= 2 && key.startsWith("\"") && key.endsWith("\"")) {
            key = key.substring(1, key.length() - 1);
        }
        return key;
    }

    private String validateKey(String key) {
        int min = properties.getMinKeyLength();
        int max = properties.getMaxKeyLength();
        if (key.length() < min || key.length() > max || !KEY_CHARSET.matcher(key).matches()) {
            throw new IdempotencyException(HttpStatus.BAD_REQUEST,
                    "Idempotency-Key 需为 " + min + "~" + max + " 位 [A-Za-z0-9_-]");
        }
        return key;
    }

    private String resolveBodyDigest(HttpServletRequest request) {
        String raw = request.getHeader(HEADER_CONTENT_DIGEST);
        if (raw == null || raw.trim().isEmpty()) {
            if (mayHaveBody(request)) {
                throw new IdempotencyException(HttpStatus.BAD_REQUEST,
                        "请求带有 body，必须提供 Content-Digest（sha-256=:<base64>:）");
            }
            return "";
        }
        Matcher matcher = CONTENT_DIGEST.matcher(raw.trim());
        if (!matcher.matches()) {
            throw new IdempotencyException(HttpStatus.BAD_REQUEST,
                    "Content-Digest 格式非法，要求 sha-256=:<base64>:");
        }
        return matcher.group(1);
    }

    private boolean mayHaveBody(HttpServletRequest request) {
        long length = request.getContentLengthLong();
        if (length > 0 || request.getHeader("Transfer-Encoding") != null) {
            return true;
        }
        String protocol = request.getProtocol();
        return length < 0 && protocol != null && protocol.startsWith("HTTP/2");
    }

    private String fingerprint(HttpServletRequest request, String bodyDigest) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            updateDigest(digest, request.getMethod());
            updateDigest(digest, request.getRequestURI());
            updateDigest(digest, request.getQueryString());
            updateDigest(digest, bodyDigest);
            return toHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 不支持 SHA-256", ex);
        }
    }

    private void updateDigest(MessageDigest digest, String value) {
        if (value != null) {
            digest.update(value.getBytes(StandardCharsets.UTF_8));
        }
        digest.update((byte) 0x00);
    }

    private String toHex(byte[] bytes) {
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            hex.append(Character.forDigit((value >> 4) & 0xF, 16))
                    .append(Character.forDigit(value & 0xF, 16));
        }
        return hex.toString();
    }

    private Object deserialize(String json, Method method) {
        if (method.getReturnType() == void.class || method.getReturnType() == Void.class) {
            return null;
        }
        try {
            JavaType type = objectMapper.getTypeFactory().constructType(method.getGenericReturnType());
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            log.error("幂等缓存反序列化失败，拒绝执行业务，type={}", method.getGenericReturnType(), ex);
            throw new IdempotencyException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "缓存结果无法还原，请通过查询接口确认业务状态");
        }
    }

    private void completeQuietly(String scope, String userId, String key,
                                 String fingerprint, String executionId, Object value) {
        String resultJson;
        try {
            resultJson = objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            log.warn("幂等结果序列化失败，按未缓存处理 scope={} key={}", scope, key, ex);
            resultJson = null;
        }
        try {
            idempotencyKeyService.complete(scope, userId, key, fingerprint, executionId, resultJson);
        } catch (Exception ex) {
            log.warn("幂等完成标记写入失败，键将在处理中 TTL 到期后失效 scope={} key={}", scope, key, ex);
        }
    }

    private void releaseQuietly(String scope, String userId, String key,
                                String fingerprint, String executionId) {
        try {
            idempotencyKeyService.release(scope, userId, key, fingerprint, executionId);
        } catch (Exception ex) {
            log.warn("幂等键释放失败，键将在处理中 TTL 到期后失效 scope={} key={}", scope, key, ex);
        }
    }
}
