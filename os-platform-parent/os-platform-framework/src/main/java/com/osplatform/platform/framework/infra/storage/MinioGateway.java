package com.osplatform.platform.framework.infra.storage;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.framework.config.MinioProperties;
import io.minio.BucketExistsArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.ListObjectsArgs;
import io.minio.ListPartsResponse;
import io.minio.MinioAsyncClient;
import io.minio.MinioClient;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import io.minio.errors.ErrorResponseException;
import io.minio.errors.ServerException;
import io.minio.http.Method;
import io.minio.messages.Item;
import io.minio.messages.ListMultipartUploadsResult;
import io.minio.messages.Part;
import io.minio.messages.Upload;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

/**
 * MinIO 网关：双 endpoint、预签名、分片、ListParts 分页与错误映射。
 *
 * <p>预签名使用 presign 同步客户端（public endpoint，本地签名、包含 Content-Type）；
 * HEAD/删除/列举使用 internal 同步客户端；分片接口在 minio-java 8.5.x 仅提供异步版本，
 * 使用 internal 异步客户端并在此阻塞等待。</p>
 *
 * @author os-platform
 */
@Slf4j
@Component
public class MinioGateway {

    private static final int MAX_PARTS_PER_PAGE = 1000;

    private static final int MAX_UPLOADS_PER_PAGE = 1000;

    private static final int MAX_EXPIRY_SECONDS = 7 * 24 * 3600;

    private static final String HEADER_CONTENT_TYPE = "Content-Type";

    private final MinioClient internalClient;

    private final MinioAsyncClient internalAsyncClient;

    private final MinioClient presignClient;

    private final MinioProperties properties;

    public MinioGateway(@Qualifier("internalMinioClient") MinioClient internalClient,
                        @Qualifier("internalMinioAsyncClient") MinioAsyncClient internalAsyncClient,
                        @Qualifier("presignMinioClient") MinioClient presignClient,
                        MinioProperties properties) {
        this.internalClient = internalClient;
        this.internalAsyncClient = internalAsyncClient;
        this.presignClient = presignClient;
        this.properties = properties;
    }

    public String createMultipart(String bucket, String objectKey, String contentType) {
        Multimap<String, String> headers = ArrayListMultimap.create();
        headers.put(HEADER_CONTENT_TYPE, contentType);
        return await("createMultipart", () -> internalAsyncClient.createMultipartUploadAsync(
                bucket, properties.getRegion(), objectKey, headers, null)).result().uploadId();
    }

    public String presignPut(String bucket, String objectKey, String contentType, long ttlSeconds) {
        GetPresignedObjectUrlArgs args = GetPresignedObjectUrlArgs.builder()
                .method(Method.PUT)
                .bucket(bucket)
                .object(objectKey)
                .expiry(toExpiry(ttlSeconds))
                .extraHeaders(Map.of(HEADER_CONTENT_TYPE, contentType))
                .build();
        return invoke("presignPut", () -> presignClient.getPresignedObjectUrl(args));
    }

    public String presignPart(String bucket, String objectKey, String uploadId, int partNumber, long ttlSeconds) {
        GetPresignedObjectUrlArgs args = GetPresignedObjectUrlArgs.builder()
                .method(Method.PUT)
                .bucket(bucket)
                .object(objectKey)
                .expiry(toExpiry(ttlSeconds))
                .extraQueryParams(Map.of("uploadId", uploadId, "partNumber", String.valueOf(partNumber)))
                .build();
        return invoke("presignPart", () -> presignClient.getPresignedObjectUrl(args));
    }

    public String presignGet(String bucket, String objectKey, String contentDisposition, long ttlSeconds) {
        GetPresignedObjectUrlArgs.Builder builder = GetPresignedObjectUrlArgs.builder()
                .method(Method.GET)
                .bucket(bucket)
                .object(objectKey)
                .expiry(toExpiry(ttlSeconds));
        if (contentDisposition != null && !contentDisposition.isEmpty()) {
            builder.extraQueryParams(Map.of("response-content-disposition", contentDisposition));
        }
        GetPresignedObjectUrlArgs args = builder.build();
        return invoke("presignGet", () -> presignClient.getPresignedObjectUrl(args));
    }

    public List<Part> listPartsAll(String bucket, String objectKey, String uploadId) {
        return listPartsAll(bucket, objectKey, uploadId, MAX_PARTS_PER_PAGE);
    }

    /**
     * 分页拉取全部分片，maxPartsPerPage 仅用于验证分页循环。
     */
    List<Part> listPartsAll(String bucket, String objectKey, String uploadId, int maxPartsPerPage) {
        List<Part> all = new ArrayList<>();
        int marker = 0;
        while (true) {
            int currentMarker = marker;
            ListPartsResponse response = await("listParts", () -> internalAsyncClient.listPartsAsync(
                    bucket, properties.getRegion(), objectKey,
                    maxPartsPerPage, currentMarker, uploadId, null, null));
            List<Part> page = response.result().partList();
            if (page == null || page.isEmpty()) {
                break;
            }
            all.addAll(page);
            if (!Boolean.TRUE.equals(response.result().isTruncated())) {
                break;
            }
            marker = response.result().nextPartNumberMarker();
        }
        return all;
    }

    public void completeMultipart(String bucket, String objectKey, String uploadId, List<Part> parts) {
        List<Part> sorted = new ArrayList<>(parts);
        sorted.sort(Comparator.comparingInt(Part::partNumber));
        Part[] partArray = sorted.toArray(new Part[0]);
        await("completeMultipart", () -> internalAsyncClient.completeMultipartUploadAsync(
                bucket, properties.getRegion(), objectKey, uploadId, partArray, null, null));
    }

    public void abortMultipart(String bucket, String objectKey, String uploadId) {
        await("abortMultipart", () -> internalAsyncClient.abortMultipartUploadAsync(
                bucket, properties.getRegion(), objectKey, uploadId, null, null));
    }

    public StatObjectResponse stat(String bucket, String objectKey) {
        return invoke("stat", () -> internalClient.statObject(StatObjectArgs.builder()
                .bucket(bucket)
                .object(objectKey)
                .build()));
    }

    public void remove(String bucket, String objectKey) {
        invoke("remove", () -> {
            internalClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
            return null;
        });
    }

    public List<Item> listObjectsAll(String bucket, String prefix) {
        return invoke("listObjects", () -> {
            List<Item> items = new ArrayList<>();
            for (io.minio.Result<Item> result : internalClient.listObjects(ListObjectsArgs.builder()
                    .bucket(bucket)
                    .prefix(prefix)
                    .recursive(true)
                    .build())) {
                items.add(result.get());
            }
            return items;
        });
    }

    /**
     * 列出未完成分片上传（ListMultipartUploads 分页）。
     */
    public List<Upload> listIncompleteUploadsAll(String bucket, String prefix) {
        List<Upload> all = new ArrayList<>();
        String keyMarker = null;
        String uploadIdMarker = null;
        while (true) {
            String currentKeyMarker = keyMarker;
            String currentUploadIdMarker = uploadIdMarker;
            ListMultipartUploadsResult result = await("listMultipartUploads",
                    () -> internalAsyncClient.listMultipartUploadsAsync(
                            bucket, properties.getRegion(), prefix,
                            currentKeyMarker, currentUploadIdMarker, MAX_UPLOADS_PER_PAGE,
                            null, null, null, null)).result();
            List<Upload> page = result.uploads();
            if (page == null || page.isEmpty()) {
                break;
            }
            all.addAll(page);
            if (!result.isTruncated()) {
                break;
            }
            keyMarker = result.nextKeyMarker();
            uploadIdMarker = result.nextUploadIdMarker();
        }
        return all;
    }

    public boolean bucketExists(String bucket) {
        return invoke("bucketExists", () -> internalClient.bucketExists(BucketExistsArgs.builder()
                .bucket(bucket)
                .build()));
    }

    private int toExpiry(long ttlSeconds) {
        if (ttlSeconds <= 0 || ttlSeconds > MAX_EXPIRY_SECONDS) {
            throw new IllegalArgumentException("预签名有效期必须在 1~604800 秒之间: " + ttlSeconds);
        }
        return (int) ttlSeconds;
    }

    private <T> T await(String action, Callable<CompletableFuture<T>> call) {
        CompletableFuture<T> future;
        try {
            future = call.call();
        } catch (Exception ex) {
            throw mapThrowable(action, ex);
        }
        try {
            return future.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BizException(ErrorCode.INTERNAL_ERROR, "对象存储调用被中断");
        } catch (ExecutionException ex) {
            throw mapThrowable(action, ex);
        }
    }

    private <T> T invoke(String action, MinioCall<T> call) {
        try {
            return call.call();
        } catch (Exception ex) {
            throw mapThrowable(action, ex);
        }
    }

    private BizException mapThrowable(String action, Throwable throwable) {
        Throwable cause = throwable;
        if (cause instanceof ExecutionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof ErrorResponseException) {
            ErrorResponseException error = (ErrorResponseException) cause;
            String code = error.errorResponse() == null ? "Unknown" : error.errorResponse().code();
            if ("NoSuchUpload".equals(code)) {
                return new BizException(ErrorCode.UPLOAD_SESSION_NOT_FOUND);
            }
            if ("NoSuchKey".equals(code) || "NoSuchObject".equals(code)) {
                return new BizException(ErrorCode.OBJECT_NOT_UPLOADED);
            }
            log.error("MinIO 返回错误 action={} code={}", action, code);
            return new BizException(ErrorCode.MINIO_ERROR, "对象存储返回错误: " + code);
        }
        if (cause instanceof ServerException || cause instanceof IOException) {
            log.error("MinIO 不可用 action={}", action, cause);
            return new BizException(ErrorCode.MINIO_UNAVAILABLE);
        }
        log.error("MinIO 调用失败 action={}", action, cause);
        return new BizException(ErrorCode.MINIO_ERROR);
    }

    @FunctionalInterface
    private interface MinioCall<T> {

        T call() throws Exception;
    }
}
