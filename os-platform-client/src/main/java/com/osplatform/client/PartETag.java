package com.osplatform.client;

/**
 * 分片 ETag，complete 时按 partNumber 升序上报。
 *
 * @author os-platform
 */
public final class PartETag {

    private final Integer partNumber;

    private final String etag;

    public PartETag(Integer partNumber, String etag) {
        this.partNumber = partNumber;
        this.etag = etag;
    }

    public Integer getPartNumber() {
        return partNumber;
    }

    public String getEtag() {
        return etag;
    }

    @Override
    public String toString() {
        return "PartETag{partNumber=" + partNumber + ", etag='" + etag + "'}";
    }
}
