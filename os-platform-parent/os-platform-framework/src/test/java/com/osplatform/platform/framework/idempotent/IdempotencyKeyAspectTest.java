package com.osplatform.platform.framework.idempotent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.osplatform.platform.common.Result;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 幂等切面：首次、重放、冲突、指纹不符、缺头与业务异常释放。
 *
 * @author os-platform
 */
class IdempotencyKeyAspectTest {

    private static final String KEY = "idem-key-12345678";

    private static final String VALID_DIGEST =
            "sha-256=:" + Base64.getEncoder().encodeToString(new byte[32]) + ":";

    private final ObjectMapper objectMapper = new ObjectMapper();

    private IdempotencyKeyService keyService;

    private CurrentUserProvider currentUserProvider;

    private IdempotencyKeyAspect aspect;

    private ProceedingJoinPoint joinPoint;

    private Idempotent idempotent;

    @BeforeEach
    void setUp() throws Exception {
        keyService = mock(IdempotencyKeyService.class);
        currentUserProvider = mock(CurrentUserProvider.class);
        IdempotencyProperties properties = new IdempotencyProperties();
        aspect = new IdempotencyKeyAspect(keyService, currentUserProvider, properties, objectMapper);
        when(currentUserProvider.getUserId()).thenReturn("admin");

        joinPoint = mock(ProceedingJoinPoint.class);
        MethodSignature signature = mock(MethodSignature.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getMethod()).thenReturn(Target.class.getDeclaredMethod("create"));
        idempotent = Target.class.getDeclaredMethod("create").getAnnotation(Idempotent.class);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void firstTimeExecutesAndCompletes() throws Throwable {
        when(keyService.acquire(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(IdempotencyResult.firstTime("exec-1"));
        Result<String> expected = Result.success("ok");
        when(joinPoint.proceed()).thenReturn(expected);
        bindRequest(KEY, VALID_DIGEST, "{\"name\":\"a\"}");

        Object result = aspect.around(joinPoint, idempotent);

        assertThat(result).isSameAs(expected);
        verify(keyService).complete(eq("Target.create"), eq("admin"), eq(KEY), anyString(), eq("exec-1"),
                org.mockito.ArgumentMatchers.contains("\"ok\""));
    }

    @Test
    void duplicateReplaysCachedResult() throws Throwable {
        String cached = objectMapper.writeValueAsString(Result.success("cached"));
        when(keyService.acquire(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(IdempotencyResult.duplicate(cached));
        bindRequest(KEY, VALID_DIGEST, "{\"name\":\"a\"}");

        Object result = aspect.around(joinPoint, idempotent);

        assertThat(result).isInstanceOf(Result.class);
        assertThat(((Result<?>) result).getData()).isEqualTo("cached");
        verify(joinPoint, never()).proceed();
    }

    @Test
    void conflictReturns409() {
        when(keyService.acquire(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(IdempotencyResult.conflict());
        bindRequest(KEY, VALID_DIGEST, "{\"name\":\"a\"}");

        assertThatThrownBy(() -> aspect.around(joinPoint, idempotent))
                .isInstanceOf(IdempotencyException.class)
                .extracting(ex -> ((IdempotencyException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void fingerprintMismatchReturns422() {
        when(keyService.acquire(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(IdempotencyResult.payloadMismatch());
        bindRequest(KEY, VALID_DIGEST, "{\"name\":\"a\"}");

        assertThatThrownBy(() -> aspect.around(joinPoint, idempotent))
                .isInstanceOf(IdempotencyException.class)
                .extracting(ex -> ((IdempotencyException) ex).getStatus())
                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    void missingKeyReturns400() {
        bindRequest(null, VALID_DIGEST, "{\"name\":\"a\"}");

        assertThatThrownBy(() -> aspect.around(joinPoint, idempotent))
                .isInstanceOf(IdempotencyException.class)
                .extracting(ex -> ((IdempotencyException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(keyService, never()).acquire(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void missingDigestWithBodyReturns400() {
        bindRequest(KEY, null, "{\"name\":\"a\"}");

        assertThatThrownBy(() -> aspect.around(joinPoint, idempotent))
                .isInstanceOf(IdempotencyException.class)
                .extracting(ex -> ((IdempotencyException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void businessExceptionReleasesKey() throws Throwable {
        when(keyService.acquire(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(IdempotencyResult.firstTime("exec-1"));
        when(joinPoint.proceed()).thenAnswer(invocation -> {
            throw new IllegalStateException("boom");
        });
        bindRequest(KEY, VALID_DIGEST, "{\"name\":\"a\"}");

        assertThatThrownBy(() -> aspect.around(joinPoint, idempotent))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("boom");
        verify(keyService).release(eq("Target.create"), eq("admin"), eq(KEY), anyString(), eq("exec-1"));
    }

    private void bindRequest(String key, String digest, String body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/admin/v1/apps");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        if (key != null) {
            request.addHeader("Idempotency-Key", key);
        }
        if (digest != null) {
            request.addHeader("Content-Digest", digest);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    static class Target {

        @Idempotent
        public Result<String> create() {
            return Result.success("ok");
        }
    }
}
