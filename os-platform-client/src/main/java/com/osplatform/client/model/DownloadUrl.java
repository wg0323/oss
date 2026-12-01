package com.osplatform.client.model;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 下载 URL；单文件签发时 fileId 可能为空。
 *
 * <p>私有文件为预签名地址，expiresAt 为实际过期时间；
 * 公开文件为永久直链（无签名、无过期参数），此时 expiresAt 为 null。</p>
 *
 * @author os-platform
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        isGetterVisibility = JsonAutoDetect.Visibility.NONE,
        setterVisibility = JsonAutoDetect.Visibility.NONE)
public class DownloadUrl {

    private String fileId;

    private String url;

    private String expiresAt;

    public DownloadUrl() {
    }

    public DownloadUrl(String fileId, String url, String expiresAt) {
        this.fileId = fileId;
        this.url = url;
        this.expiresAt = expiresAt;
    }

    public String getFileId() {
        return fileId;
    }

    /**
     * 访问地址：私有文件为预签名 URL，公开文件为永久直链。
     */
    public String getUrl() {
        return url;
    }

    /**
     * 过期时间，公开文件的永久直链返回 null。
     */
    public String getExpiresAt() {
        return expiresAt;
    }

    @Override
    public String toString() {
        return "DownloadUrl{fileId='" + fileId + "', url='" + url + "', expiresAt='" + expiresAt + "'}";
    }
}
