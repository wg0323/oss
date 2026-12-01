package com.osplatform.client.internal;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.osplatform.client.exception.OsClientException;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.util.Timeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 控制面与服务端交互：签名、幂等头、统一响应解析与有限重试。
 *
 * @author os-platform
 */
public final class HttpExecutor implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(HttpExecutor.class);

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BASE_DELAY_MILLIS = 200L;

    private static final long RETRY_MAX_DELAY_MILLIS = 2000L;

    private static final int CONNECT_TIMEOUT_SECONDS = 10;

    private static final int CONTROL_RESPONSE_TIMEOUT_SECONDS = 30;

    private static final int TRANSFER_RESPONSE_TIMEOUT_MINUTES = 30;

    private static final int MAX_CONNECTIONS = 16;

    private static final int ERROR_MESSAGE_MAX_LENGTH = 512;

    private static final String USER_AGENT = "os-platform-client/1.0.0";

    private static final String HEADER_APP_KEY = "X-App-Key";

    private static final String HEADER_TIMESTAMP = "X-Timestamp";

    private static final String HEADER_NONCE = "X-Nonce";

    private static final String HEADER_SIGN = "X-Sign";

    private static final String HEADER_IDEMPOTENCY_KEY = "Idempotency-Key";

    private static final String HEADER_CONTENT_DIGEST = "Content-Digest";

    private static final String HEADER_REQUEST_ID = "X-Request-Id";

    private final String baseUrl;

    private final String basePath;

    private final String appKey;

    private final String appSecret;

    private final ObjectMapper mapper;

    private final CloseableHttpClient controlClient;

    private final CloseableHttpClient transferClient;

    public HttpExecutor(String endpoint, String appKey, String appSecret) {
        if (endpoint == null || endpoint.trim().isEmpty()) {
            throw new IllegalArgumentException("endpoint 不能为空");
        }
        if (appKey == null || appKey.trim().isEmpty()) {
            throw new IllegalArgumentException("appKey 不能为空");
        }
        if (appSecret == null || appSecret.isEmpty()) {
            throw new IllegalArgumentException("appSecret 不能为空");
        }
        URI uri = URI.create(endpoint.trim());
        if (uri.getScheme() == null || uri.getHost() == null) {
            throw new IllegalArgumentException("endpoint 必须是 http(s) 绝对地址");
        }
        String path = uri.getPath();
        this.basePath = normalizeBasePath(path);
        this.baseUrl = uri.getScheme() + "://" + uri.getHost()
                + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
        this.appKey = appKey;
        this.appSecret = appSecret;
        this.mapper = new ObjectMapper();
        this.mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        this.mapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);
        this.controlClient = buildClient(CONTROL_RESPONSE_TIMEOUT_SECONDS);
        this.transferClient = buildClient(TRANSFER_RESPONSE_TIMEOUT_MINUTES * 60);
    }

    /**
     * 调用控制面接口；body 为 null 表示无请求体。
     */
    public <T> T call(String method, String path, List<QueryParam> query, Object body,
                      String idempotencyKey, TypeReference<T> dataType) {
        byte[] bodyBytes = body == null ? new byte[0] : serialize(body);
        String canonicalQuery = Signer.canonicalQuery(query);
        String url = baseUrl + basePath + path + (canonicalQuery.isEmpty() ? "" : "?" + canonicalQuery);
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            HttpUriRequestBase request = new HttpUriRequestBase(method, URI.create(url));
            sign(request, method, basePath + path, canonicalQuery, bodyBytes, idempotencyKey);
            if (body != null) {
                request.setEntity(new ByteArrayEntity(bodyBytes, ContentType.APPLICATION_JSON));
            }
            try {
                return controlClient.execute(request, response -> {
                    int status = response.getCode();
                    byte[] payload = response.getEntity() == null
                            ? new byte[0] : EntityUtils.toByteArray(response.getEntity());
                    Envelope envelope = parse(payload);
                    if (status >= 200 && status < 300 && envelope.code == ErrorCodes.SUCCESS) {
                        return convert(envelope.data, dataType);
                    }
                    throw toException(status, envelope, payload);
                });
            } catch (OsClientException ex) {
                if (attempt < MAX_ATTEMPTS && isRetryable(ex.getHttpStatus(), ex.getCode())) {
                    sleepBeforeRetry(attempt, method, path, ex.getHttpStatus());
                    continue;
                }
                throw ex;
            } catch (IOException ex) {
                if (attempt < MAX_ATTEMPTS) {
                    sleepBeforeRetry(attempt, method, path, 0);
                    continue;
                }
                throw new OsClientException(ErrorCodes.NETWORK_ERROR, 0, null,
                        "调用平台失败：" + method + " " + path + "（" + ex.getMessage() + "）", null, ex);
            }
        }
        throw new OsClientException(ErrorCodes.NETWORK_ERROR, 0, null, "调用平台失败：" + method + " " + path, null);
    }

    /**
     * 执行数据面请求（预签名 PUT/GET），由调用方负责关闭响应。
     */
    public HttpResponseData executeTransfer(HttpUriRequestBase request) throws IOException {
        URI uri;
        try {
            uri = request.getUri();
        } catch (URISyntaxException ex) {
            throw new IOException("非法数据面 URL", ex);
        }
        HttpHost target = new HttpHost(uri.getScheme(), uri.getHost(), uri.getPort());
        ClassicHttpResponse response = transferClient.executeOpen(target, request, null);
        return new HttpResponseData((CloseableHttpResponse) response);
    }

    @Override
    public void close() {
        closeQuietly(controlClient);
        closeQuietly(transferClient);
    }

    private void sign(HttpUriRequestBase request, String method, String path, String canonicalQuery,
                      byte[] bodyBytes, String idempotencyKey) {
        String timestamp = String.valueOf(System.currentTimeMillis());
        String nonce = Signer.randomNonce();
        String bodyHash = Signer.sha256Hex(bodyBytes);
        String stringToSign = Signer.stringToSign(method, path, canonicalQuery, timestamp, nonce, bodyHash);
        request.addHeader(HEADER_APP_KEY, appKey);
        request.addHeader(HEADER_TIMESTAMP, timestamp);
        request.addHeader(HEADER_NONCE, nonce);
        request.addHeader(HEADER_SIGN, Signer.sign(appSecret, stringToSign));
        if (idempotencyKey != null) {
            request.addHeader(HEADER_IDEMPOTENCY_KEY, idempotencyKey);
            request.addHeader(HEADER_CONTENT_DIGEST,
                    "sha-256=:" + Hashing.base64(Hashing.sha256(bodyBytes)) + ":");
        }
    }

    private byte[] serialize(Object body) {
        try {
            return mapper.writeValueAsBytes(body);
        } catch (IOException ex) {
            throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, 0, null, "请求体序列化失败", null, ex);
        }
    }

    private <T> T convert(JsonNode data, TypeReference<T> dataType) {
        if (data == null || data.isNull()) {
            return null;
        }
        return mapper.convertValue(data, dataType);
    }

    private Envelope parse(byte[] payload) {
        if (payload.length == 0) {
            return new Envelope();
        }
        try {
            JsonNode root = mapper.readTree(payload);
            if (root == null || !root.has("code")) {
                return new Envelope();
            }
            Envelope envelope = new Envelope();
            envelope.code = root.path("code").asInt();
            envelope.message = root.path("message").asText("");
            envelope.requestId = root.path("requestId").asText(null);
            envelope.data = root.get("data");
            return envelope;
        } catch (IOException ex) {
            return new Envelope();
        }
    }

    private OsClientException toException(int status, Envelope envelope, byte[] payload) {
        int code = envelope.code > 0 ? envelope.code : (status >= 400 ? status : ErrorCodes.PROTOCOL_ERROR);
        String message = envelope.message;
        if (message == null || message.isEmpty()) {
            message = "HTTP " + status + (payload.length == 0 ? "" : "：" + truncate(payload));
        }
        if (code == ErrorCodes.TIMESTAMP_EXPIRED) {
            message = message + "（本机时钟与服务器偏差超过 300 秒，请检查 NTP）";
        }
        Map<String, Object> data = null;
        if (envelope.data != null && !envelope.data.isNull()) {
            data = mapper.convertValue(envelope.data, new TypeReference<Map<String, Object>>() {
            });
        }
        return new OsClientException(code, status, envelope.requestId, message, data);
    }

    private boolean isRetryable(int status, int code) {
        return status >= 500 || code == ErrorCodes.IDEMPOTENCY_PROCESSING;
    }

    private void sleepBeforeRetry(int attempt, String method, String path, int status) {
        long delay = Math.min(RETRY_MAX_DELAY_MILLIS, RETRY_BASE_DELAY_MILLIS << (attempt - 1));
        delay += ThreadLocalRandom.current().nextLong(RETRY_BASE_DELAY_MILLIS);
        LOG.warn("控制面请求重试 method={} path={} status={} attempt={} delayMs={}",
                method, path, status, attempt, delay);
        try {
            Thread.sleep(delay);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new OsClientException(ErrorCodes.NETWORK_ERROR, 0, null, "重试等待被中断", null, ex);
        }
    }

    private String truncate(byte[] payload) {
        String text = new String(payload, StandardCharsets.UTF_8);
        return text.length() <= ERROR_MESSAGE_MAX_LENGTH ? text : text.substring(0, ERROR_MESSAGE_MAX_LENGTH);
    }

    private static String normalizeBasePath(String path) {
        if (path == null || path.isEmpty() || "/".equals(path)) {
            return "";
        }
        if (path.length() > 1 && path.endsWith("/")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }

    private static CloseableHttpClient buildClient(int responseTimeoutSeconds) {
        ConnectionConfig connectionConfig = ConnectionConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(CONNECT_TIMEOUT_SECONDS))
                .setSocketTimeout(Timeout.ofSeconds(responseTimeoutSeconds))
                .build();
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.ofSeconds(CONNECT_TIMEOUT_SECONDS))
                .setResponseTimeout(Timeout.ofSeconds(responseTimeoutSeconds))
                .build();
        PoolingHttpClientConnectionManager connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDefaultConnectionConfig(connectionConfig)
                .setMaxConnTotal(MAX_CONNECTIONS)
                .setMaxConnPerRoute(MAX_CONNECTIONS)
                .build();
        return HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .disableAutomaticRetries()
                .setUserAgent(USER_AGENT)
                .build();
    }

    private static void closeQuietly(CloseableHttpClient client) {
        try {
            client.close();
        } catch (IOException ex) {
            LOG.warn("关闭 HttpClient 失败", ex);
        }
    }

    /**
     * 统一响应体。
     */
    private static final class Envelope {

        private int code;

        private String message;

        private String requestId;

        private JsonNode data;
    }
}
