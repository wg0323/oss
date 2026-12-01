package com.osplatform.client.internal;

import com.fasterxml.jackson.core.type.TypeReference;
import com.osplatform.client.model.AppConfig;

/**
 * 应用约束缓存：TTL 5 分钟，41304 时强制刷新。
 *
 * @author os-platform
 */
public final class AppConfigCache {

    private static final long TTL_MILLIS = 5L * 60 * 1000;

    private static final TypeReference<AppConfig> APP_CONFIG_TYPE = new TypeReference<AppConfig>() {
    };

    private final HttpExecutor http;

    private AppConfig cached;

    private long expireAtMillis;

    public AppConfigCache(HttpExecutor http) {
        this.http = http;
    }

    public synchronized AppConfig get() {
        long now = System.currentTimeMillis();
        if (cached == null || now >= expireAtMillis) {
            cached = fetch();
            expireAtMillis = now + TTL_MILLIS;
        }
        return cached;
    }

    public synchronized AppConfig refresh() {
        cached = fetch();
        expireAtMillis = System.currentTimeMillis() + TTL_MILLIS;
        return cached;
    }

    private AppConfig fetch() {
        return http.call("GET", ApiPaths.APP_CONFIG, null, null, null, APP_CONFIG_TYPE);
    }
}
