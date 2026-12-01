package com.osplatform.client.model;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * 应用约束：上传通道阈值、单文件上限、秒传开关与 MIME 白名单。
 *
 * @author os-platform
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        isGetterVisibility = JsonAutoDetect.Visibility.NONE,
        setterVisibility = JsonAutoDetect.Visibility.NONE)
public class AppConfig {

    private Long multipartThreshold;

    private Long maxFileSize;

    private Boolean instantUploadEnabled;

    private List<String> allowedTypes;

    public AppConfig() {
    }

    public AppConfig(Long multipartThreshold, Long maxFileSize, Boolean instantUploadEnabled,
                     List<String> allowedTypes) {
        this.multipartThreshold = multipartThreshold;
        this.maxFileSize = maxFileSize;
        this.instantUploadEnabled = instantUploadEnabled;
        this.allowedTypes = allowedTypes;
    }

    public long getMultipartThreshold() {
        return multipartThreshold == null ? 0L : multipartThreshold;
    }

    public long getMaxFileSize() {
        return maxFileSize == null ? 0L : maxFileSize;
    }

    public boolean isInstantUploadEnabled() {
        return Boolean.TRUE.equals(instantUploadEnabled);
    }

    public List<String> getAllowedTypes() {
        return allowedTypes;
    }

    @Override
    public String toString() {
        return "AppConfig{multipartThreshold=" + multipartThreshold
                + ", maxFileSize=" + maxFileSize
                + ", instantUploadEnabled=" + instantUploadEnabled
                + ", allowedTypes=" + allowedTypes
                + '}';
    }
}
