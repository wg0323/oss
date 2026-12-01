package com.osplatform.client.model;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 单个分片的预签名 PUT URL。
 *
 * @author os-platform
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        isGetterVisibility = JsonAutoDetect.Visibility.NONE,
        setterVisibility = JsonAutoDetect.Visibility.NONE)
public class PartUrl {

    private Integer partNumber;

    private String url;

    private String expiresAt;

    public PartUrl() {
    }

    public Integer getPartNumber() {
        return partNumber;
    }

    public String getUrl() {
        return url;
    }

    public String getExpiresAt() {
        return expiresAt;
    }

    @Override
    public String toString() {
        return "PartUrl{partNumber=" + partNumber + ", url='" + url + "', expiresAt='" + expiresAt + "'}";
    }
}
