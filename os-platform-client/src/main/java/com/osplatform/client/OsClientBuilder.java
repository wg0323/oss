package com.osplatform.client;

/**
 * OsClient 构建器：endpoint 为平台根地址（可带上下文路径），appKey/appSecret 由应用管理端下发。
 *
 * @author os-platform
 */
public final class OsClientBuilder {

    private String endpoint;

    private String appKey;

    private String appSecret;

    public OsClientBuilder endpoint(String endpoint) {
        this.endpoint = endpoint;
        return this;
    }

    public OsClientBuilder appKey(String appKey) {
        this.appKey = appKey;
        return this;
    }

    public OsClientBuilder appSecret(String appSecret) {
        this.appSecret = appSecret;
        return this;
    }

    public OsClient build() {
        return new OsClient(this);
    }

    String getEndpoint() {
        return endpoint;
    }

    String getAppKey() {
        return appKey;
    }

    String getAppSecret() {
        return appSecret;
    }
}
