package com.osplatform.example.support;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;

/**
 * 测试用 SDK 模型构造：按平台 JSON 契约反序列化，避免为测试扩展生产模型构造器。
 *
 * @author os-platform
 */
public final class SdkModels {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SdkModels() {
    }

    public static <T> T fromJson(String json, Class<T> type) {
        try {
            return MAPPER.readValue(json, type);
        } catch (IOException ex) {
            throw new IllegalStateException("测试 JSON 反序列化失败：" + json, ex);
        }
    }
}
