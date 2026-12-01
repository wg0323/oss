package com.osplatform.example.upload.service;

import com.osplatform.client.model.AppConfig;
import com.osplatform.client.model.DownloadUrl;
import com.osplatform.client.model.FileMeta;
import com.osplatform.client.model.PartUrl;
import com.osplatform.client.model.PartsView;
import com.osplatform.example.upload.dto.CompleteRequest;
import com.osplatform.example.upload.dto.DownloadUrlRequest;
import com.osplatform.example.upload.dto.PartsPresignRequest;
import com.osplatform.example.upload.dto.UploadRequest;
import com.osplatform.example.upload.vo.UploadView;

import java.util.List;

/**
 * 示例上传编排：只做通道选择与 SDK 低层方法包装，不持有 appSecret 之外的敏感信息。
 *
 * @author os-platform
 */
public interface ExampleUploadService {

    AppConfig config();

    UploadView create(UploadRequest request);

    /**
     * 查询文件元数据；公开文件的响应带 publicUrl。
     *
     * @param fileId 文件ID
     * @return 文件元数据
     */
    FileMeta fileMeta(String fileId);

    List<PartUrl> presignParts(String fileId, PartsPresignRequest request);

    PartsView listParts(String fileId);

    FileMeta complete(String fileId, CompleteRequest request);

    FileMeta confirm(String fileId);

    void abort(String fileId);

    DownloadUrl downloadUrl(DownloadUrlRequest request);
}
