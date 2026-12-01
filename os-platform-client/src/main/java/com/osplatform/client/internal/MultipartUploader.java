package com.osplatform.client.internal;

import com.fasterxml.jackson.core.type.TypeReference;
import com.osplatform.client.InitRequest;
import com.osplatform.client.PartETag;
import com.osplatform.client.PresignRequest;
import com.osplatform.client.UploadOptions;
import com.osplatform.client.UploadResult;
import com.osplatform.client.exception.OsClientException;
import com.osplatform.client.model.AppConfig;
import com.osplatform.client.model.FileMeta;
import com.osplatform.client.model.InitResult;
import com.osplatform.client.model.PartUrl;
import com.osplatform.client.model.PartsView;
import com.osplatform.client.model.PresignUpload;
import com.osplatform.client.model.UploadedPart;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 上传编排：阈值选路、秒传、分片并发、重试、URL 续签、断点续传与 40905 补传。
 *
 * @author os-platform
 */
public final class MultipartUploader {

    private static final Logger LOG = LoggerFactory.getLogger(MultipartUploader.class);

    private static final int PART_PRESIGN_BATCH_SIZE = 50;

    private static final int MAX_MISMATCH_ROUNDS = 2;

    private static final long RETRY_BASE_DELAY_MILLIS = 200L;

    private static final long RETRY_MAX_DELAY_MILLIS = 2000L;

    private static final String FIELD_PART_NUMBERS = "partNumbers";

    private static final String FIELD_PARTS = "parts";

    private static final int HTTP_UNAUTHORIZED = 401;

    private static final int HTTP_FORBIDDEN = 403;

    private static final TypeReference<PresignUpload> PRESIGN_UPLOAD_TYPE =
            new TypeReference<PresignUpload>() {
            };

    private static final TypeReference<FileMeta> FILE_META_TYPE = new TypeReference<FileMeta>() {
    };

    private static final TypeReference<InitResult> INIT_TYPE = new TypeReference<InitResult>() {
    };

    private static final TypeReference<PartsView> PARTS_VIEW_TYPE = new TypeReference<PartsView>() {
    };

    private static final TypeReference<List<PartUrl>> PART_URL_LIST_TYPE =
            new TypeReference<List<PartUrl>>() {
            };

    private final HttpExecutor http;

    private final AppConfigCache appConfigCache;

    private final ThreadPoolExecutor partExecutor;

    public MultipartUploader(HttpExecutor http, AppConfigCache appConfigCache, ThreadPoolExecutor partExecutor) {
        this.http = http;
        this.appConfigCache = appConfigCache;
        this.partExecutor = partExecutor;
    }

    public UploadResult upload(Path file, UploadOptions options, AppConfig config) {
        long size = sizeOf(file);
        if (size <= 0) {
            throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, 0, null, "文件大小必须大于 0", null);
        }
        if (config.getMaxFileSize() > 0 && size > config.getMaxFileSize()) {
            throw new OsClientException(ErrorCodes.FILE_TOO_LARGE, 0, null,
                    "文件大小 " + size + " 超过应用上限 " + config.getMaxFileSize(), null);
        }
        String sha256 = options.getSha256();
        if (sha256 == null && config.isInstantUploadEnabled()) {
            sha256 = sha256Of(file);
        }
        for (int round = 0; ; round++) {
            try {
                if (size <= config.getMultipartThreshold()) {
                    return simpleUpload(file, options, sha256, size);
                }
                return multipartUpload(file, options, sha256, size);
            } catch (OsClientException ex) {
                if (ex.isCode(ErrorCodes.SIZE_CHANNEL_MISMATCH) && round == 0) {
                    LOG.info("上传通道与应用阈值不匹配，刷新应用约束后重试");
                    config = appConfigCache.refresh();
                    continue;
                }
                throw ex;
            }
        }
    }

    private UploadResult simpleUpload(Path file, UploadOptions options, String sha256, long size) {
        PresignRequest request = PresignRequest.builder()
                .fileName(fileNameOf(file, options))
                .size(Long.valueOf(size))
                .contentType(options.getContentType())
                .sha256(sha256)
                .bizKey(options.getBizKey())
                .visibility(options.getVisibility())
                .build();
        PresignUpload presign = http.call("POST", ApiPaths.PRESIGN_UPLOAD, null, request,
                Signer.randomIdempotencyKey(), PRESIGN_UPLOAD_TYPE);
        if (presign == null || presign.getFileId() == null) {
            throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, 0, null, "预签名上传响应缺少 fileId", null);
        }
        if (presign.getUploadUrl() == null) {
            return new UploadResult(presign.getFileId(), true, size, sha256);
        }
        ProgressTracker tracker = new ProgressTracker(size, options.getProgressListener());
        tracker.reset(0L);
        putWholeFile(presign.getUploadUrl(), presign.getHeaders(), file, tracker, options.getPartRetryMax());
        FileMeta meta = http.call("POST", ApiPaths.confirm(presign.getFileId()), null, null,
                Signer.randomIdempotencyKey(), FILE_META_TYPE);
        return new UploadResult(meta == null ? presign.getFileId() : meta.getFileId(), false, size,
                meta == null ? sha256 : meta.getSha256());
    }

    private UploadResult multipartUpload(Path file, UploadOptions options, String sha256, long size) {
        InitRequest request = InitRequest.builder()
                .fileName(fileNameOf(file, options))
                .size(Long.valueOf(size))
                .contentType(options.getContentType())
                .sha256(sha256)
                .bizKey(options.getBizKey())
                .visibility(options.getVisibility())
                .requestId(Signer.randomRequestId())
                .build();
        InitResult init = http.call("POST", ApiPaths.MULTIPART_INIT, null, request,
                Signer.randomIdempotencyKey(), INIT_TYPE);
        if (init == null || init.getFileId() == null) {
            throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, 0, null, "分片初始化响应缺少 fileId", null);
        }
        if (init.getUploadId() == null) {
            return new UploadResult(init.getFileId(), true, size, sha256);
        }
        int partCount = init.getPartCount() == null ? 0 : init.getPartCount().intValue();
        int partSize = init.getPartSize() == null ? 0 : init.getPartSize().intValue();
        if (partCount <= 0 || partSize <= 0) {
            throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, 0, null, "分片初始化响应缺少 partSize/partCount", null);
        }
        Map<Integer, String> etags = new TreeMap<>();
        long uploadedBytes = 0L;
        List<Integer> pending;
        if (options.isResume() && init.getUploadedParts() != null && !init.getUploadedParts().isEmpty()) {
            PartsView view = listParts(init.getFileId());
            for (UploadedPart part : view.getUploaded()) {
                if (part.getPartNumber() != null && part.getEtag() != null) {
                    etags.put(part.getPartNumber(), part.getEtag());
                    uploadedBytes += part.getSize() == null ? 0L : part.getSize().longValue();
                }
            }
            pending = new ArrayList<>(view.getMissing());
            LOG.info("续传命中 fileId={} 已传={} 缺失={}", init.getFileId(), etags.size(), pending.size());
        } else {
            pending = partitionRange(1, partCount);
        }
        ProgressTracker tracker = new ProgressTracker(size, options.getProgressListener());
        tracker.reset(uploadedBytes);
        uploadParts(init.getFileId(), file, size, partSize, pending, options, tracker, etags);
        FileMeta meta = completeWithRetry(init.getFileId(), file, size, partCount, partSize, options, tracker, etags);
        return new UploadResult(meta == null ? init.getFileId() : meta.getFileId(), false, size,
                meta == null ? sha256 : meta.getSha256());
    }

    private void uploadParts(String fileId, Path file, long fileSize, int partSize, List<Integer> partNumbers,
                             UploadOptions options, ProgressTracker tracker, Map<Integer, String> etags) {
        if (partNumbers.isEmpty()) {
            return;
        }
        List<PartUrl> urls = new ArrayList<>();
        for (List<Integer> batch : partition(partNumbers, PART_PRESIGN_BATCH_SIZE)) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put(FIELD_PART_NUMBERS, batch);
            List<PartUrl> batchUrls = http.call("POST", ApiPaths.multipartPartPresign(fileId), null, body,
                    Signer.randomIdempotencyKey(), PART_URL_LIST_TYPE);
            if (batchUrls == null) {
                throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, 0, null, "分片预签名响应为空", null);
            }
            urls.addAll(batchUrls);
        }
        Semaphore permits = new Semaphore(options.getConcurrency());
        List<Future<PartETag>> futures = new ArrayList<>(urls.size());
        try {
            for (PartUrl url : urls) {
                permits.acquire();
                final PartUrl target = url;
                try {
                    futures.add(partExecutor.submit(() -> {
                        try {
                            return uploadPart(fileId, target, file, fileSize, partSize,
                                    options.getPartRetryMax(), tracker);
                        } finally {
                            permits.release();
                        }
                    }));
                } catch (RuntimeException ex) {
                    permits.release();
                    throw ex;
                }
            }
            for (Future<PartETag> future : futures) {
                PartETag result = future.get();
                etags.put(result.getPartNumber(), result.getEtag());
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            cancelAll(futures);
            throw new OsClientException(ErrorCodes.NETWORK_ERROR, 0, null, "分片上传被中断", null, ex);
        } catch (ExecutionException ex) {
            cancelAll(futures);
            throw unwrap(ex);
        } catch (RuntimeException ex) {
            cancelAll(futures);
            throw ex;
        }
    }

    private PartETag uploadPart(String fileId, PartUrl partUrl, Path file, long fileSize, int partSize,
                                int retryMax, ProgressTracker tracker) {
        int partNumber = partUrl.getPartNumber().intValue();
        long offset = (long) (partNumber - 1) * partSize;
        long length = Math.min(partSize, fileSize - offset);
        String url = partUrl.getUrl();
        for (int attempt = 1; attempt <= retryMax; attempt++) {
            HttpUriRequestBase request = new HttpUriRequestBase("PUT", URI.create(url));
            request.setEntity(new FileRangeEntity(file, offset, length, tracker));
            try (HttpResponseData response = http.executeTransfer(request)) {
                int status = response.getStatus();
                if (status >= 200 && status < 300) {
                    String etag = stripQuotes(response.getEtag());
                    if (etag == null || etag.isEmpty()) {
                        throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, status, null,
                                "分片 PUT 未返回 ETag，partNumber=" + partNumber, null);
                    }
                    return new PartETag(Integer.valueOf(partNumber), etag);
                }
                if ((status == HTTP_UNAUTHORIZED || status == HTTP_FORBIDDEN) && attempt < retryMax) {
                    LOG.info("分片 URL 已失效，续签后重试 partNumber={} status={}", partNumber, status);
                    url = presignSinglePart(fileId, partNumber);
                    continue;
                }
                if (status >= 500 && attempt < retryMax) {
                    sleepBeforeRetry(attempt, "分片 PUT", partNumber, status);
                    continue;
                }
                throw dataPlaneError("分片 PUT", status, response.getBodyText());
            } catch (IOException ex) {
                if (attempt < retryMax) {
                    sleepBeforeRetry(attempt, "分片 PUT", partNumber, 0);
                    continue;
                }
                throw new OsClientException(ErrorCodes.NETWORK_ERROR, 0, null,
                        "分片上传网络异常，partNumber=" + partNumber, null, ex);
            }
        }
        throw new OsClientException(ErrorCodes.NETWORK_ERROR, 0, null,
                "分片上传失败，partNumber=" + partNumber, null);
    }

    private FileMeta completeWithRetry(String fileId, Path file, long size, int partCount, int partSize,
                                       UploadOptions options, ProgressTracker tracker, Map<Integer, String> etags) {
        List<PartETag> parts = toPartETags(etags, partCount);
        for (int round = 0; round <= MAX_MISMATCH_ROUNDS; round++) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put(FIELD_PARTS, parts);
            try {
                return http.call("POST", ApiPaths.multipartComplete(fileId), null, body,
                        Signer.randomIdempotencyKey(), FILE_META_TYPE);
            } catch (OsClientException ex) {
                if (!ex.isCode(ErrorCodes.PART_MISMATCH) || round == MAX_MISMATCH_ROUNDS) {
                    throw ex;
                }
                List<Integer> affected = PartMismatch.from(ex.getData()).affectedPartNumbers();
                LOG.warn("分片核对不一致，第 {} 轮补传 partNumbers={}", round + 1, affected);
                if (affected.isEmpty()) {
                    throw ex;
                }
                uploadParts(fileId, file, size, partSize, affected, options, tracker, etags);
                parts = toPartETags(etags, partCount);
            }
        }
        throw new OsClientException(ErrorCodes.PART_MISMATCH, 0, null, "分片核对多轮仍不一致", null);
    }

    private void putWholeFile(String url, Map<String, String> headers, Path file, ProgressTracker tracker,
                              int retryMax) {
        long size = sizeOf(file);
        for (int attempt = 1; attempt <= retryMax; attempt++) {
            HttpUriRequestBase request = new HttpUriRequestBase("PUT", URI.create(url));
            if (headers != null) {
                for (Map.Entry<String, String> header : headers.entrySet()) {
                    request.addHeader(header.getKey(), header.getValue());
                }
            }
            request.setEntity(new FileRangeEntity(file, 0L, size, tracker));
            try (HttpResponseData response = http.executeTransfer(request)) {
                int status = response.getStatus();
                if (status >= 200 && status < 300) {
                    return;
                }
                if (status >= 500 && attempt < retryMax) {
                    sleepBeforeRetry(attempt, "普通 PUT", 0, status);
                    continue;
                }
                throw dataPlaneError("普通 PUT", status, response.getBodyText());
            } catch (IOException ex) {
                if (attempt < retryMax) {
                    sleepBeforeRetry(attempt, "普通 PUT", 0, 0);
                    continue;
                }
                throw new OsClientException(ErrorCodes.NETWORK_ERROR, 0, null, "上传数据失败", null, ex);
            }
        }
    }

    private PartsView listParts(String fileId) {
        PartsView view = http.call("GET", ApiPaths.multipartParts(fileId), null, null, null, PARTS_VIEW_TYPE);
        if (view == null) {
            throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, 0, null, "分片进度响应为空", null);
        }
        return view;
    }

    private String presignSinglePart(String fileId, int partNumber) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(FIELD_PART_NUMBERS, Collections.singletonList(Integer.valueOf(partNumber)));
        List<PartUrl> urls = http.call("POST", ApiPaths.multipartPartPresign(fileId), null, body,
                Signer.randomIdempotencyKey(), PART_URL_LIST_TYPE);
        if (urls == null || urls.isEmpty() || urls.get(0).getUrl() == null) {
            throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, 0, null,
                    "分片续签响应为空，partNumber=" + partNumber, null);
        }
        return urls.get(0).getUrl();
    }

    private List<PartETag> toPartETags(Map<Integer, String> etags, int partCount) {
        List<PartETag> parts = new ArrayList<>(partCount);
        for (int number = 1; number <= partCount; number++) {
            String etag = etags.get(Integer.valueOf(number));
            if (etag != null) {
                parts.add(new PartETag(Integer.valueOf(number), etag));
            }
        }
        return parts;
    }

    private List<Integer> partitionRange(int fromInclusive, int toInclusive) {
        List<Integer> numbers = new ArrayList<>(toInclusive - fromInclusive + 1);
        for (int number = fromInclusive; number <= toInclusive; number++) {
            numbers.add(Integer.valueOf(number));
        }
        return numbers;
    }

    private List<List<Integer>> partition(List<Integer> numbers, int batchSize) {
        List<List<Integer>> batches = new ArrayList<>();
        for (int index = 0; index < numbers.size(); index += batchSize) {
            batches.add(new ArrayList<>(numbers.subList(index, Math.min(index + batchSize, numbers.size()))));
        }
        return batches;
    }

    private void cancelAll(List<Future<PartETag>> futures) {
        for (Future<PartETag> future : futures) {
            future.cancel(true);
        }
    }

    private OsClientException unwrap(ExecutionException ex) {
        Throwable cause = ex.getCause();
        if (cause instanceof OsClientException) {
            return (OsClientException) cause;
        }
        return new OsClientException(ErrorCodes.NETWORK_ERROR, 0, null,
                "分片上传任务异常：" + (cause == null ? ex.getMessage() : cause.getMessage()), null, cause);
    }

    private OsClientException dataPlaneError(String action, int status, String bodyText) {
        String message = action + " 失败 HTTP " + status;
        if (bodyText != null && !bodyText.isEmpty()) {
            message = message + "：" + bodyText;
        }
        return new OsClientException(ErrorCodes.DATA_PLANE_ERROR, status, null, message, null);
    }

    private void sleepBeforeRetry(int attempt, String action, int partNumber, int status) {
        long delay = Math.min(RETRY_MAX_DELAY_MILLIS, RETRY_BASE_DELAY_MILLIS << (attempt - 1));
        delay += ThreadLocalRandom.current().nextLong(RETRY_BASE_DELAY_MILLIS);
        LOG.warn("{} 重试 partNumber={} status={} attempt={} delayMs={}",
                action, partNumber, status, attempt, delay);
        try {
            Thread.sleep(delay);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new OsClientException(ErrorCodes.NETWORK_ERROR, 0, null, "重试等待被中断", null, ex);
        }
    }

    private long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException ex) {
            throw new OsClientException(ErrorCodes.LOCAL_IO_ERROR, 0, null,
                    "读取文件失败：" + file, null, ex);
        }
    }

    private String sha256Of(Path file) {
        try {
            return Hashing.sha256Hex(file);
        } catch (IOException ex) {
            throw new OsClientException(ErrorCodes.LOCAL_IO_ERROR, 0, null,
                    "计算 SHA-256 失败：" + file, null, ex);
        }
    }

    private String fileNameOf(Path file, UploadOptions options) {
        if (options.getFileName() != null && !options.getFileName().isEmpty()) {
            return options.getFileName();
        }
        Path name = file.getFileName();
        return name == null ? "file" : name.toString();
    }

    private String stripQuotes(String etag) {
        if (etag == null) {
            return null;
        }
        String value = etag.trim();
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }
}
