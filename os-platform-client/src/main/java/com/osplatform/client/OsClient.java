package com.osplatform.client;

import com.fasterxml.jackson.core.type.TypeReference;
import com.osplatform.client.exception.OsClientException;
import com.osplatform.client.internal.AppConfigCache;
import com.osplatform.client.internal.ApiPaths;
import com.osplatform.client.internal.Downloader;
import com.osplatform.client.internal.ErrorCodes;
import com.osplatform.client.internal.HttpExecutor;
import com.osplatform.client.internal.MultipartUploader;
import com.osplatform.client.internal.Signer;
import com.osplatform.client.model.AppConfig;
import com.osplatform.client.model.DownloadUrl;
import com.osplatform.client.model.FileMeta;
import com.osplatform.client.model.InitResult;
import com.osplatform.client.model.PartUrl;
import com.osplatform.client.model.PartsView;
import com.osplatform.client.model.PresignUpload;

import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 对象存储平台 Java SDK 入口；实现 AutoCloseable，用完必须 close 释放连接与线程池。
 *
 * @author os-platform
 */
public final class OsClient implements AutoCloseable {

    private static final int MAX_PART_THREADS = 8;

    private static final String FIELD_PARTS = "parts";

    private static final String FIELD_PART_NUMBERS = "partNumbers";

    private static final TypeReference<FileMeta> FILE_META_TYPE = new TypeReference<FileMeta>() {
    };

    private static final TypeReference<PresignUpload> PRESIGN_UPLOAD_TYPE =
            new TypeReference<PresignUpload>() {
            };

    private static final TypeReference<InitResult> INIT_TYPE = new TypeReference<InitResult>() {
    };

    private static final TypeReference<PartsView> PARTS_VIEW_TYPE = new TypeReference<PartsView>() {
    };

    private static final TypeReference<List<PartUrl>> PART_URL_LIST_TYPE =
            new TypeReference<List<PartUrl>>() {
            };

    private static final TypeReference<Void> VOID_TYPE = new TypeReference<Void>() {
    };

    private final HttpExecutor http;

    private final AppConfigCache appConfigCache;

    private final MultipartUploader multipartUploader;

    private final Downloader downloader;

    private final ThreadPoolExecutor partExecutor;

    private volatile boolean closed;

    OsClient(OsClientBuilder builder) {
        this.http = new HttpExecutor(builder.getEndpoint(), builder.getAppKey(), builder.getAppSecret());
        this.partExecutor = newPartExecutor();
        this.appConfigCache = new AppConfigCache(http);
        this.multipartUploader = new MultipartUploader(http, appConfigCache, partExecutor);
        this.downloader = new Downloader(http);
    }

    public static OsClientBuilder builder() {
        return new OsClientBuilder();
    }

    /**
     * 自动选择普通或分片通道上传，失败时保留会话供 bizKey 续传。
     */
    public UploadResult upload(Path file, UploadOptions options) {
        ensureOpen();
        if (file == null) {
            throw new IllegalArgumentException("file 不能为空");
        }
        if (options == null) {
            throw new IllegalArgumentException("options 不能为空");
        }
        return multipartUploader.upload(file, options, appConfigCache.get());
    }

    public AppConfig getAppConfig() {
        ensureOpen();
        return appConfigCache.get();
    }

    public FileMeta getFile(String fileId) {
        ensureOpen();
        return http.call("GET", ApiPaths.file(requireText(fileId, "fileId")), null, null, null, FILE_META_TYPE);
    }

    public FileMeta getByBizKey(String bizKey) {
        ensureOpen();
        return http.call("GET", ApiPaths.byBizKey(requireText(bizKey, "bizKey")), null, null, null, FILE_META_TYPE);
    }

    public DownloadUrl downloadUrl(String fileId, int expires, Disposition disposition) {
        ensureOpen();
        return downloader.downloadUrl(requireText(fileId, "fileId"), expires, disposition);
    }

    public List<DownloadUrl> downloadUrls(List<String> fileIds, int expires, Disposition disposition) {
        ensureOpen();
        if (fileIds == null || fileIds.isEmpty()) {
            throw new IllegalArgumentException("fileIds 不能为空");
        }
        return downloader.downloadUrls(fileIds, expires, disposition);
    }

    public void download(String fileId, Path target, boolean resume) {
        ensureOpen();
        downloader.download(requireText(fileId, "fileId"), target, resume);
    }

    public boolean verify(String fileId, String expectedSha256) {
        ensureOpen();
        return downloader.verify(requireText(fileId, "fileId"), expectedSha256);
    }

    public void delete(String fileId) {
        ensureOpen();
        http.call("DELETE", ApiPaths.file(requireText(fileId, "fileId")), null, null, null, VOID_TYPE);
    }

    public FileMeta restore(String fileId) {
        ensureOpen();
        return http.call("POST", ApiPaths.restore(requireText(fileId, "fileId")), null, null,
                Signer.randomIdempotencyKey(), FILE_META_TYPE);
    }

    public PresignUpload presignUpload(PresignRequest request) {
        ensureOpen();
        if (request == null) {
            throw new IllegalArgumentException("request 不能为空");
        }
        return http.call("POST", ApiPaths.PRESIGN_UPLOAD, null, request,
                Signer.randomIdempotencyKey(), PRESIGN_UPLOAD_TYPE);
    }

    /**
     * 确认普通上传（低层方法，供浏览器直传的服务端在 PUT 完成后调用）。
     */
    public FileMeta confirm(String fileId) {
        ensureOpen();
        return http.call("POST", ApiPaths.confirm(requireText(fileId, "fileId")), null, null,
                Signer.randomIdempotencyKey(), FILE_META_TYPE);
    }

    public InitResult initMultipart(InitRequest request) {
        ensureOpen();
        if (request == null) {
            throw new IllegalArgumentException("request 不能为空");
        }
        InitRequest actual = request;
        if (request.getRequestId() == null || request.getRequestId().isEmpty()) {
            actual = InitRequest.builder()
                    .fileName(request.getFileName())
                    .size(request.getSize())
                    .contentType(request.getContentType())
                    .sha256(request.getSha256())
                    .bizKey(request.getBizKey())
                    .visibility(request.getVisibility())
                    .requestId(Signer.randomRequestId())
                    .build();
        }
        return http.call("POST", ApiPaths.MULTIPART_INIT, null, actual,
                Signer.randomIdempotencyKey(), INIT_TYPE);
    }

    public List<PartUrl> presignParts(String fileId, List<Integer> partNumbers) {
        ensureOpen();
        if (partNumbers == null || partNumbers.isEmpty()) {
            throw new IllegalArgumentException("partNumbers 不能为空");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(FIELD_PART_NUMBERS, partNumbers);
        List<PartUrl> result = http.call("POST", ApiPaths.multipartPartPresign(requireText(fileId, "fileId")),
                null, body, Signer.randomIdempotencyKey(), PART_URL_LIST_TYPE);
        return result == null ? Collections.<PartUrl>emptyList() : result;
    }

    public PartsView listParts(String fileId) {
        ensureOpen();
        PartsView view = http.call("GET", ApiPaths.multipartParts(requireText(fileId, "fileId")),
                null, null, null, PARTS_VIEW_TYPE);
        if (view == null) {
            throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, 0, null, "分片进度响应为空", null);
        }
        return view;
    }

    public FileMeta completeMultipart(String fileId, List<PartETag> parts) {
        ensureOpen();
        if (parts == null || parts.isEmpty()) {
            throw new IllegalArgumentException("parts 不能为空");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(FIELD_PARTS, parts);
        return http.call("POST", ApiPaths.multipartComplete(requireText(fileId, "fileId")), null, body,
                Signer.randomIdempotencyKey(), FILE_META_TYPE);
    }

    public void abortMultipart(String fileId) {
        ensureOpen();
        http.call("POST", ApiPaths.multipartAbort(requireText(fileId, "fileId")), null,
                Collections.<String, Object>emptyMap(), Signer.randomIdempotencyKey(), VOID_TYPE);
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        partExecutor.shutdownNow();
        http.close();
    }

    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("OsClient 已关闭");
        }
    }

    private String requireText(String value, String name) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }

    private static ThreadPoolExecutor newPartExecutor() {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(MAX_PART_THREADS, MAX_PART_THREADS,
                0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<Runnable>(), new PartThreadFactory());
        return executor;
    }

    /**
     * 分片线程命名 os-sdk-part-%d，daemon 避免阻塞 JVM 退出。
     */
    private static final class PartThreadFactory implements ThreadFactory {

        private final AtomicInteger sequence = new AtomicInteger(1);

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "os-sdk-part-" + sequence.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        }
    }
}
