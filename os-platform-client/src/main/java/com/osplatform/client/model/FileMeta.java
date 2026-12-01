package com.osplatform.client.model;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 文件元数据，字段与平台 FileVO 一致；时间为 ISO-8601 字符串。
 *
 * @author os-platform
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        isGetterVisibility = JsonAutoDetect.Visibility.NONE,
        setterVisibility = JsonAutoDetect.Visibility.NONE)
public class FileMeta {

    private String fileId;

    private String fileName;

    private String contentType;

    private Long size;

    private String sha256;

    private String bizKey;

    private String visibility;

    private String publicUrl;

    private String status;

    private String createTime;

    private String updateTime;

    public FileMeta() {
    }

    public String getFileId() {
        return fileId;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public Long getSize() {
        return size;
    }

    public String getSha256() {
        return sha256;
    }

    public String getBizKey() {
        return bizKey;
    }

    /**
     * 可见性：private 或 public。
     */
    public String getVisibility() {
        return visibility;
    }

    /**
     * 公开文件的永久直链，仅 visibility=public 时非空；不参与签名、不设过期时间。
     */
    public String getPublicUrl() {
        return publicUrl;
    }

    public String getStatus() {
        return status;
    }

    public String getCreateTime() {
        return createTime;
    }

    public String getUpdateTime() {
        return updateTime;
    }

    @Override
    public String toString() {
        return "FileMeta{fileId='" + fileId + '\''
                + ", fileName='" + fileName + '\''
                + ", contentType='" + contentType + '\''
                + ", size=" + size
                + ", sha256='" + sha256 + '\''
                + ", bizKey='" + bizKey + '\''
                + ", visibility='" + visibility + '\''
                + ", publicUrl='" + publicUrl + '\''
                + ", status='" + status + '\''
                + ", createTime='" + createTime + '\''
                + ", updateTime='" + updateTime + '\''
                + '}';
    }
}
