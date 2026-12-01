package com.osplatform.example.upload.service.impl;

import com.osplatform.client.Disposition;
import com.osplatform.client.InitRequest;
import com.osplatform.client.OsClient;
import com.osplatform.client.PartETag;
import com.osplatform.client.PresignRequest;
import com.osplatform.client.model.AppConfig;
import com.osplatform.client.model.DownloadUrl;
import com.osplatform.client.model.FileMeta;
import com.osplatform.client.model.InitResult;
import com.osplatform.client.model.PartUrl;
import com.osplatform.client.model.PartsView;
import com.osplatform.client.model.PresignUpload;
import com.osplatform.example.upload.dto.CompleteRequest;
import com.osplatform.example.upload.dto.DownloadUrlRequest;
import com.osplatform.example.upload.dto.PartETagRequest;
import com.osplatform.example.upload.dto.PartsPresignRequest;
import com.osplatform.example.upload.dto.UploadRequest;
import com.osplatform.example.upload.service.ExampleUploadService;
import com.osplatform.example.upload.vo.UploadView;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 示例上传编排实现：按应用阈值选择普通/分片通道，其余动作直接委托 SDK。
 *
 * @author os-platform
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExampleUploadServiceImpl implements ExampleUploadService {

    private static final int DEFAULT_EXPIRES_SECONDS = 300;

    private final OsClient osClient;

    @Override
    public AppConfig config() {
        return osClient.getAppConfig();
    }

    @Override
    public FileMeta fileMeta(String fileId) {
        return osClient.getFile(fileId);
    }

    @Override
    public UploadView create(UploadRequest request) {
        AppConfig config = osClient.getAppConfig();
        if (request.getSize().longValue() <= config.getMultipartThreshold()) {
            PresignUpload presign = osClient.presignUpload(PresignRequest.builder()
                    .fileName(request.getFileName())
                    .size(request.getSize())
                    .contentType(request.getContentType())
                    .sha256(request.getSha256())
                    .bizKey(request.getBizKey())
                    .visibility(request.getVisibility())
                    .build());
            log.info("示例创建普通上传 fileId={} instant={}", presign.getFileId(), presign.isInstant());
            return UploadView.simple(presign);
        }
        InitResult init = osClient.initMultipart(InitRequest.builder()
                .fileName(request.getFileName())
                .size(request.getSize())
                .contentType(request.getContentType())
                .sha256(request.getSha256())
                .bizKey(request.getBizKey())
                .visibility(request.getVisibility())
                .build());
        log.info("示例创建分片上传 fileId={} instant={} partCount={}",
                init.getFileId(), init.isInstant(), init.getPartCount());
        return UploadView.multipart(init);
    }

    @Override
    public List<PartUrl> presignParts(String fileId, PartsPresignRequest request) {
        return osClient.presignParts(fileId, request.getPartNumbers());
    }

    @Override
    public PartsView listParts(String fileId) {
        return osClient.listParts(fileId);
    }

    @Override
    public FileMeta complete(String fileId, CompleteRequest request) {
        List<PartETag> parts = new ArrayList<>(request.getParts().size());
        for (PartETagRequest part : request.getParts()) {
            parts.add(new PartETag(part.getPartNumber(), part.getEtag()));
        }
        return osClient.completeMultipart(fileId, parts);
    }

    @Override
    public FileMeta confirm(String fileId) {
        return osClient.confirm(fileId);
    }

    @Override
    public void abort(String fileId) {
        osClient.abortMultipart(fileId);
        log.info("示例放弃分片上传 fileId={}", fileId);
    }

    @Override
    public DownloadUrl downloadUrl(DownloadUrlRequest request) {
        Disposition disposition = Disposition.ATTACHMENT.getValue().equalsIgnoreCase(request.getDisposition())
                ? Disposition.ATTACHMENT : Disposition.INLINE;
        int expires = request.getExpires() == null ? DEFAULT_EXPIRES_SECONDS : request.getExpires().intValue();
        return osClient.downloadUrl(request.getFileId(), expires, disposition);
    }
}
