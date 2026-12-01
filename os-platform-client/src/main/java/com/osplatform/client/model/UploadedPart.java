package com.osplatform.client.model;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 已上传分片摘要，etag 用于续传后 complete 上报。
 *
 * @author os-platform
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        isGetterVisibility = JsonAutoDetect.Visibility.NONE,
        setterVisibility = JsonAutoDetect.Visibility.NONE)
public class UploadedPart {

    private Integer partNumber;

    private Long size;

    private String etag;

    public UploadedPart() {
    }

    public UploadedPart(Integer partNumber, Long size, String etag) {
        this.partNumber = partNumber;
        this.size = size;
        this.etag = etag;
    }

    public Integer getPartNumber() {
        return partNumber;
    }

    public Long getSize() {
        return size;
    }

    public String getEtag() {
        return etag;
    }

    @Override
    public String toString() {
        return "UploadedPart{partNumber=" + partNumber + ", size=" + size + ", etag='" + etag + "'}";
    }
}
