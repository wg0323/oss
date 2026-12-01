package com.osplatform.client.model;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * 分片上传初始化结果；uploadId 为空表示秒传或命中已有可用文件。
 *
 * @author os-platform
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        isGetterVisibility = JsonAutoDetect.Visibility.NONE,
        setterVisibility = JsonAutoDetect.Visibility.NONE)
public class InitResult {

    private String fileId;

    private Boolean instant;

    private String uploadId;

    private Integer partSize;

    private Integer partCount;

    private String expireAt;

    private List<UploadedPart> uploadedParts;

    public InitResult() {
    }

    public String getFileId() {
        return fileId;
    }

    public boolean isInstant() {
        return Boolean.TRUE.equals(instant);
    }

    public String getUploadId() {
        return uploadId;
    }

    public Integer getPartSize() {
        return partSize;
    }

    public Integer getPartCount() {
        return partCount;
    }

    public String getExpireAt() {
        return expireAt;
    }

    public List<UploadedPart> getUploadedParts() {
        return uploadedParts;
    }

    @Override
    public String toString() {
        return "InitResult{fileId='" + fileId + '\''
                + ", instant=" + instant
                + ", uploadId='" + uploadId + '\''
                + ", partSize=" + partSize
                + ", partCount=" + partCount
                + ", expireAt='" + expireAt + '\''
                + ", uploadedParts=" + uploadedParts
                + '}';
    }
}
