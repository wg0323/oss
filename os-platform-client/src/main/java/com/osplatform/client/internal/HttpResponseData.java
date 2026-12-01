package com.osplatform.client.internal;

import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.HttpEntity;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 数据面响应包装：状态、ETag 与流式响应体。
 *
 * @author os-platform
 */
public final class HttpResponseData implements AutoCloseable {

    private static final int ERROR_BODY_MAX_LENGTH = 512;

    private final CloseableHttpResponse response;

    HttpResponseData(CloseableHttpResponse response) {
        this.response = response;
    }

    public int getStatus() {
        return response.getCode();
    }

    public String getEtag() {
        return response.getFirstHeader("ETag") == null ? null : response.getFirstHeader("ETag").getValue();
    }

    public InputStream getBody() throws IOException {
        HttpEntity entity = response.getEntity();
        return entity == null ? null : entity.getContent();
    }

    public String getBodyText() throws IOException {
        HttpEntity entity = response.getEntity();
        if (entity == null) {
            return "";
        }
        InputStream input = entity.getContent();
        if (input == null) {
            return "";
        }
        try {
            byte[] buffer = new byte[ERROR_BODY_MAX_LENGTH];
            int total = 0;
            int read;
            while (total < buffer.length && (read = input.read(buffer, total, buffer.length - total)) != -1) {
                total += read;
            }
            return new String(buffer, 0, total, StandardCharsets.UTF_8);
        } finally {
            input.close();
        }
    }

    @Override
    public void close() {
        try {
            response.close();
        } catch (IOException ignored) {
            // 关闭失败不影响调用方结果
        }
    }
}
