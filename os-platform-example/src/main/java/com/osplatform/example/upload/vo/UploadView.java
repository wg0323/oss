package com.osplatform.example.upload.vo;

import com.osplatform.client.model.InitResult;
import com.osplatform.client.model.PresignUpload;
import com.osplatform.client.model.UploadedPart;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 建立上传会话的返回：普通通道返回 uploadUrl，分片通道返回 uploadId/partSize/partCount。
 *
 * <p>instant 为 true 表示无需上传，包含秒传与 bizKey 命中已有可用文件两种情况。</p>
 *
 * @author os-platform
 */
@Data
public class UploadView {

    public static final String CHANNEL_SIMPLE = "SIMPLE";

    public static final String CHANNEL_MULTIPART = "MULTIPART";

    private String channel;

    private String fileId;

    private boolean instant;

    private String uploadUrl;

    private Map<String, String> headers;

    private String uploadId;

    private Integer partSize;

    private Integer partCount;

    private List<UploadedPart> uploadedParts;

    public static UploadView simple(PresignUpload presign) {
        UploadView view = new UploadView();
        view.setChannel(CHANNEL_SIMPLE);
        view.setFileId(presign.getFileId());
        view.setInstant(presign.isInstant() || presign.getUploadUrl() == null);
        view.setUploadUrl(presign.getUploadUrl());
        view.setHeaders(presign.getHeaders());
        return view;
    }

    public static UploadView multipart(InitResult init) {
        UploadView view = new UploadView();
        view.setChannel(CHANNEL_MULTIPART);
        view.setFileId(init.getFileId());
        view.setInstant(init.isInstant() || init.getUploadId() == null);
        view.setUploadId(init.getUploadId());
        view.setPartSize(init.getPartSize());
        view.setPartCount(init.getPartCount());
        view.setUploadedParts(init.getUploadedParts());
        return view;
    }
}
