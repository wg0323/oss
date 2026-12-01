package com.osplatform.client.model;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Collections;
import java.util.List;

/**
 * 分片进度：以平台 ListParts 实时结果为准，uploaded 含续传所需 etag。
 *
 * @author os-platform
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        isGetterVisibility = JsonAutoDetect.Visibility.NONE,
        setterVisibility = JsonAutoDetect.Visibility.NONE)
public class PartsView {

    private String uploadId;

    private Integer partSize;

    private Integer partCount;

    private List<UploadedPart> uploaded;

    private List<Integer> missing;

    public PartsView() {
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

    public List<UploadedPart> getUploaded() {
        return uploaded == null ? Collections.<UploadedPart>emptyList() : uploaded;
    }

    public List<Integer> getMissing() {
        return missing == null ? Collections.<Integer>emptyList() : missing;
    }

    @Override
    public String toString() {
        return "PartsView{uploadId='" + uploadId + '\''
                + ", partSize=" + partSize
                + ", partCount=" + partCount
                + ", uploaded=" + uploaded
                + ", missing=" + missing
                + '}';
    }
}
