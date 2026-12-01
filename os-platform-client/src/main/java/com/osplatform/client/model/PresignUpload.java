package com.osplatform.client.model;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Map;

/**
 * 普通上传预签名结果；uploadUrl 为空表示无需上传。
 *
 * @author os-platform
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        isGetterVisibility = JsonAutoDetect.Visibility.NONE,
        setterVisibility = JsonAutoDetect.Visibility.NONE)
public class PresignUpload {

    private String fileId;

    private Boolean instant;

    private String uploadUrl;

    private Map<String, String> headers;

    private String expiresAt;

    public PresignUpload() {
    }

    public String getFileId() {
        return fileId;
    }

    public boolean isInstant() {
        return Boolean.TRUE.equals(instant);
    }

    public String getUploadUrl() {
        return uploadUrl;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public String getExpiresAt() {
        return expiresAt;
    }

    @Override
    public String toString() {
        return "PresignUpload{fileId='" + fileId + '\''
                + ", instant=" + instant
                + ", uploadUrl='" + uploadUrl + '\''
                + ", headers=" + headers
                + ", expiresAt='" + expiresAt + '\''
                + '}';
    }
}
