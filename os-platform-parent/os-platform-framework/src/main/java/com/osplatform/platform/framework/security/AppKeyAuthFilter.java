package com.osplatform.platform.framework.security;

import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.framework.handler.ErrorResponseWriter;
import com.osplatform.platform.framework.infra.crypto.HmacSigner;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.regex.Pattern;

/**
 * OpenAPI HMAC 认证过滤器：校验时间戳、签名与应用状态，并对 nonce 去重。
 *
 * @author os-platform
 */
@Slf4j
@RequiredArgsConstructor
public class AppKeyAuthFilter extends OncePerRequestFilter {

    public static final String HEADER_APP_KEY = "X-App-Key";

    public static final String HEADER_TIMESTAMP = "X-Timestamp";

    public static final String HEADER_NONCE = "X-Nonce";

    public static final String HEADER_SIGN = "X-Sign";

    private static final long MAX_CLOCK_SKEW_MS = 300_000L;

    private static final Pattern NONCE_PATTERN = Pattern.compile("[A-Za-z0-9-]{16,64}");

    private final AppCredentialService credentialService;

    private final NonceService nonceService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String appKey = requiredHeader(request, HEADER_APP_KEY);
            String timestamp = requiredHeader(request, HEADER_TIMESTAMP);
            String nonce = requiredHeader(request, HEADER_NONCE);
            String signature = requiredHeader(request, HEADER_SIGN);
            long requestTime = parseTimestamp(timestamp);
            if (Math.abs(System.currentTimeMillis() - requestTime) > MAX_CLOCK_SKEW_MS) {
                throw new BizException(ErrorCode.TIMESTAMP_EXPIRED);
            }
            if (!NONCE_PATTERN.matcher(nonce).matches()) {
                throw new BizException(ErrorCode.INVALID_SIGN);
            }

            AppPrincipal principal = credentialService.load(appKey);
            byte[] body = request.getInputStream().readAllBytes();
            String canonicalQuery = HmacSigner.canonicalQuery(request.getQueryString());
            String stringToSign = HmacSigner.stringToSign(request.getMethod(), request.getRequestURI(),
                    canonicalQuery, timestamp, nonce, HmacSigner.sha256Hex(body));
            if (!HmacSigner.verify(principal.getSecret(), stringToSign, signature)) {
                throw new BizException(ErrorCode.INVALID_SIGN);
            }
            if (!nonceService.register(appKey, nonce)) {
                throw new BizException(ErrorCode.INVALID_SIGN);
            }

            SecurityContextHolder.getContext().setAuthentication(new AppAuthenticationToken(principal));
            filterChain.doFilter(new CachedBodyRequest(request, body), response);
        } catch (BizException ex) {
            ErrorResponseWriter.write(response, ex.getErrorCode());
        } catch (Exception ex) {
            log.error("OpenAPI 认证异常 path={}", request.getRequestURI(), ex);
            ErrorResponseWriter.write(response, ErrorCode.INTERNAL_ERROR);
        }
    }

    private String requiredHeader(HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        if (value == null || value.isBlank()) {
            throw new BizException(ErrorCode.INVALID_SIGN);
        }
        return value.trim();
    }

    private long parseTimestamp(String timestamp) {
        try {
            return Long.parseLong(timestamp);
        } catch (NumberFormatException ex) {
            throw new BizException(ErrorCode.INVALID_SIGN);
        }
    }
}
