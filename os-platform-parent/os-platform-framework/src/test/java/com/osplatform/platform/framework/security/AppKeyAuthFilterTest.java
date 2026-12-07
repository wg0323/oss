package com.osplatform.platform.framework.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.framework.infra.crypto.HmacSigner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HMAC 过滤器：签名、时间戳、重放与应用禁用。
 *
 * @author os-platform
 */
class AppKeyAuthFilterTest {

    private static final String APP_KEY = "ak_test";

    private static final String SECRET = "test-secret";

    private static final String NONCE = "abcdef1234567890";

    private static final String PATH = "/openapi/v1/files/presign-upload";

    private static final String BODY = "{\"fileName\":\"a.txt\"}";

    private final ObjectMapper objectMapper = new ObjectMapper();

    private AppCredentialService credentialService;

    private NonceService nonceService;

    private AppKeyAuthFilter filter;

    @BeforeEach
    void setUp() {
        credentialService = mock(AppCredentialService.class);
        nonceService = mock(NonceService.class);
        filter = new AppKeyAuthFilter(credentialService, nonceService);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validSignaturePassesThrough() throws Exception {
        when(credentialService.load(APP_KEY)).thenReturn(new AppPrincipal(1L, APP_KEY, SECRET));
        when(nonceService.register(eq(APP_KEY), anyString())).thenReturn(true);
        MockHttpServletRequest request = signedRequest(SECRET, System.currentTimeMillis(), NONCE);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean(false);

        filter.doFilter(request, response, (req, res) -> invoked.set(true));

        assertThat(invoked).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .isInstanceOf(AppAuthenticationToken.class);
    }

    @Test
    void invalidSignatureReturns40001() throws Exception {
        when(credentialService.load(APP_KEY)).thenReturn(new AppPrincipal(1L, APP_KEY, SECRET));
        MockHttpServletRequest request = signedRequest("wrong-secret", System.currentTimeMillis(), NONCE);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
        });

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(errorCode(response)).isEqualTo(40001);
        verify(nonceService, never()).register(anyString(), anyString());
    }

    @Test
    void expiredTimestampReturns40002() throws Exception {
        when(credentialService.load(APP_KEY)).thenReturn(new AppPrincipal(1L, APP_KEY, SECRET));
        MockHttpServletRequest request = signedRequest(SECRET, System.currentTimeMillis() - 301_000L, NONCE);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
        });

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(errorCode(response)).isEqualTo(40002);
    }

    @Test
    void replayedNonceReturns40001() throws Exception {
        when(credentialService.load(APP_KEY)).thenReturn(new AppPrincipal(1L, APP_KEY, SECRET));
        when(nonceService.register(eq(APP_KEY), anyString())).thenReturn(false);
        MockHttpServletRequest request = signedRequest(SECRET, System.currentTimeMillis(), NONCE);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
        });

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(errorCode(response)).isEqualTo(40001);
    }

    @Test
    void disabledAppReturns40301() throws Exception {
        when(credentialService.load(APP_KEY)).thenThrow(new BizException(ErrorCode.APP_DISABLED));
        MockHttpServletRequest request = signedRequest(SECRET, System.currentTimeMillis(), NONCE);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
        });

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(errorCode(response)).isEqualTo(40301);
    }

    private MockHttpServletRequest signedRequest(String secret, long timestamp, String nonce) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", PATH);
        request.setContent(BODY.getBytes(StandardCharsets.UTF_8));
        request.addHeader(AppKeyAuthFilter.HEADER_APP_KEY, APP_KEY);
        request.addHeader(AppKeyAuthFilter.HEADER_TIMESTAMP, String.valueOf(timestamp));
        request.addHeader(AppKeyAuthFilter.HEADER_NONCE, nonce);
        String stringToSign = HmacSigner.stringToSign("POST", PATH, "", String.valueOf(timestamp), nonce,
                HmacSigner.sha256Hex(BODY.getBytes(StandardCharsets.UTF_8)));
        request.addHeader(AppKeyAuthFilter.HEADER_SIGN, HmacSigner.sign(secret, stringToSign));
        return request;
    }

    private int errorCode(MockHttpServletResponse response) throws Exception {
        JsonNode body = objectMapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
        return body.get("code").asInt();
    }
}
