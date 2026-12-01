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
import com.osplatform.client.model.PresignUpload;
import com.osplatform.example.support.SdkModels;
import com.osplatform.example.upload.dto.CompleteRequest;
import com.osplatform.example.upload.dto.DownloadUrlRequest;
import com.osplatform.example.upload.dto.PartETagRequest;
import com.osplatform.example.upload.dto.PartsPresignRequest;
import com.osplatform.example.upload.dto.UploadRequest;
import com.osplatform.example.upload.vo.UploadView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 示例上传编排：通道选择、秒传、complete 映射与下载参数默认值。
 *
 * @author os-platform
 */
@ExtendWith(MockitoExtension.class)
class ExampleUploadServiceImplTest {

    private static final long MIB = 1024L * 1024;

    @Mock
    private OsClient osClient;

    @InjectMocks
    private ExampleUploadServiceImpl uploadService;

    @Test
    void createUsesSimpleChannelWithinThreshold() {
        when(osClient.getAppConfig()).thenReturn(appConfig(8 * MIB));
        when(osClient.presignUpload(any(PresignRequest.class))).thenReturn(presignUpload(false));

        UploadView view = uploadService.create(uploadRequest(1024L));

        assertEquals(UploadView.CHANNEL_SIMPLE, view.getChannel());
        assertEquals("file-simple", view.getFileId());
        assertFalse(view.isInstant());
        assertEquals("http://minio/put", view.getUploadUrl());
        verify(osClient, never()).initMultipart(any(InitRequest.class));
    }

    @Test
    void createUsesMultipartChannelAboveThreshold() {
        when(osClient.getAppConfig()).thenReturn(appConfig(MIB));
        when(osClient.initMultipart(any(InitRequest.class))).thenReturn(initResult());

        UploadView view = uploadService.create(uploadRequest(3 * MIB));

        assertEquals(UploadView.CHANNEL_MULTIPART, view.getChannel());
        assertEquals("file-multipart", view.getFileId());
        assertEquals(Integer.valueOf(2), view.getPartSize());
        assertEquals(Integer.valueOf(3), view.getPartCount());
        assertEquals(1, view.getUploadedParts().size());
        verify(osClient, never()).presignUpload(any(PresignRequest.class));
    }

    @Test
    void createReturnsInstantWhenPresignHasNoUrl() {
        when(osClient.getAppConfig()).thenReturn(appConfig(8 * MIB));
        when(osClient.presignUpload(any(PresignRequest.class))).thenReturn(presignUpload(true));

        UploadView view = uploadService.create(uploadRequest(1024L));

        assertTrue(view.isInstant());
        assertNull(view.getUploadUrl());
    }

    @Test
    void createTreatsMissingUploadUrlAsNoUpload() {
        when(osClient.getAppConfig()).thenReturn(appConfig(8 * MIB));
        when(osClient.presignUpload(any(PresignRequest.class))).thenReturn(presignReuseWithoutUrl());

        UploadView view = uploadService.create(uploadRequest(1024L));

        assertTrue(view.isInstant());
        assertNull(view.getUploadUrl());
    }

    @Test
    void createTreatsMissingUploadIdAsNoUpload() {
        when(osClient.getAppConfig()).thenReturn(appConfig(MIB));
        when(osClient.initMultipart(any(InitRequest.class))).thenReturn(initReuseWithoutUploadId());

        UploadView view = uploadService.create(uploadRequest(3 * MIB));

        assertTrue(view.isInstant());
        assertNull(view.getUploadId());
    }

    @Test
    void completeMapsAllPartsInRequestOrder() {
        List<PartETag> captured = new ArrayList<>();
        when(osClient.completeMultipart(eq("file-1"), anyList())).thenAnswer(invocation -> {
            captured.addAll(invocation.getArgument(1));
            return fileMeta();
        });

        FileMeta result = uploadService.complete("file-1", completeRequest());

        assertEquals("file-1", result.getFileId());
        assertEquals(2, captured.size());
        assertEquals(Integer.valueOf(1), captured.get(0).getPartNumber());
        assertEquals("etag-1", captured.get(0).getEtag());
        assertEquals(Integer.valueOf(2), captured.get(1).getPartNumber());
        assertEquals("etag-2", captured.get(1).getEtag());
    }

    @Test
    void presignPartsDelegatesRequestedNumbers() {
        PartsPresignRequest request = new PartsPresignRequest();
        request.setPartNumbers(Arrays.asList(Integer.valueOf(1), Integer.valueOf(2)));
        when(osClient.presignParts("file-1", request.getPartNumbers())).thenReturn(new ArrayList<>());

        uploadService.presignParts("file-1", request);

        verify(osClient).presignParts("file-1", request.getPartNumbers());
    }

    @Test
    void downloadUrlDefaultsToInlineAndDefaultExpiry() {
        DownloadUrlRequest request = new DownloadUrlRequest();
        request.setFileId("file-1");
        DownloadUrl expected = new DownloadUrl("file-1", "http://minio/get", "2026-12-01T12:00:00+08:00");
        when(osClient.downloadUrl("file-1", 300, Disposition.INLINE)).thenReturn(expected);

        DownloadUrl actual = uploadService.downloadUrl(request);

        assertEquals(expected.getUrl(), actual.getUrl());
    }

    @Test
    void downloadUrlUsesAttachmentWhenRequested() {
        DownloadUrlRequest request = new DownloadUrlRequest();
        request.setFileId("file-1");
        request.setExpires(Integer.valueOf(60));
        request.setDisposition("attachment");
        DownloadUrl expected = new DownloadUrl("file-1", "http://minio/get", "2026-12-01T12:00:00+08:00");
        when(osClient.downloadUrl("file-1", 60, Disposition.ATTACHMENT)).thenReturn(expected);

        DownloadUrl actual = uploadService.downloadUrl(request);

        assertEquals(expected.getUrl(), actual.getUrl());
    }

    @Test
    void abortDelegatesToSdk() {
        uploadService.abort("file-1");

        verify(osClient).abortMultipart("file-1");
    }

    private AppConfig appConfig(long threshold) {
        return SdkModels.fromJson("{\"multipartThreshold\":" + threshold
                + ",\"maxFileSize\":\"1073741824\",\"instantUploadEnabled\":true,"
                + "\"allowedTypes\":[\"*/*\"]}", AppConfig.class);
    }

    private PresignUpload presignUpload(boolean instant) {
        String url = instant ? "null" : "\"http://minio/put\"";
        return SdkModels.fromJson("{\"fileId\":\"file-simple\",\"instant\":" + instant
                + ",\"uploadUrl\":" + url + ",\"headers\":{\"Content-Type\":\"text/plain\"}}",
                PresignUpload.class);
    }

    private PresignUpload presignReuseWithoutUrl() {
        return SdkModels.fromJson("{\"fileId\":\"file-reuse\",\"instant\":false,"
                + "\"uploadUrl\":null,\"headers\":{}}", PresignUpload.class);
    }

    private InitResult initResult() {
        return SdkModels.fromJson("{\"fileId\":\"file-multipart\",\"instant\":false,"
                + "\"uploadId\":\"up-1\",\"partSize\":2,\"partCount\":3,"
                + "\"uploadedParts\":[{\"partNumber\":1,\"size\":\"2\",\"etag\":\"etag-1\"}]}",
                InitResult.class);
    }

    private InitResult initReuseWithoutUploadId() {
        return SdkModels.fromJson("{\"fileId\":\"file-reuse\",\"instant\":false,\"uploadedParts\":[]}",
                InitResult.class);
    }

    private FileMeta fileMeta() {
        return SdkModels.fromJson("{\"fileId\":\"file-1\",\"fileName\":\"a.bin\","
                + "\"contentType\":\"text/plain\",\"size\":\"100\",\"sha256\":\"abc\","
                + "\"status\":\"AVAILABLE\"}", FileMeta.class);
    }

    private UploadRequest uploadRequest(long size) {
        UploadRequest request = new UploadRequest();
        request.setFileName("a.bin");
        request.setSize(Long.valueOf(size));
        request.setContentType("text/plain");
        request.setBizKey("bk-demo");
        return request;
    }

    private CompleteRequest completeRequest() {
        CompleteRequest request = new CompleteRequest();
        PartETagRequest first = new PartETagRequest();
        first.setPartNumber(Integer.valueOf(1));
        first.setEtag("etag-1");
        PartETagRequest second = new PartETagRequest();
        second.setPartNumber(Integer.valueOf(2));
        second.setEtag("etag-2");
        request.setParts(Arrays.asList(first, second));
        return request;
    }
}
