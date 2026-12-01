package com.osplatform.client.internal;

import com.fasterxml.jackson.core.type.TypeReference;
import com.osplatform.client.Disposition;
import com.osplatform.client.exception.OsClientException;
import com.osplatform.client.model.DownloadUrl;
import com.osplatform.client.model.FileMeta;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 下载与校验：单/批量下载 URL、Range 断点下载、流式 SHA-256 比对。
 *
 * @author os-platform
 */
public final class Downloader {

    private static final int DEFAULT_EXPIRES_SECONDS = 300;

    private static final int COPY_BUFFER_SIZE = 8192;

    private static final int HTTP_OK = 200;

    private static final int HTTP_PARTIAL_CONTENT = 206;

    private static final int HTTP_RANGE_NOT_SATISFIABLE = 416;

    private static final String SUFFIX_PART = ".part";

    private static final String FIELD_FILE_IDS = "fileIds";

    private static final String FIELD_EXPIRES = "expires";

    private static final String FIELD_DISPOSITION = "disposition";

    private static final Pattern SHA256_PATTERN = Pattern.compile("^[a-fA-F0-9]{64}$");

    private static final TypeReference<DownloadUrl> DOWNLOAD_URL_TYPE = new TypeReference<DownloadUrl>() {
    };

    private static final TypeReference<Map<String, List<DownloadUrl>>> BATCH_TYPE =
            new TypeReference<Map<String, List<DownloadUrl>>>() {
            };

    private static final TypeReference<FileMeta> FILE_META_TYPE = new TypeReference<FileMeta>() {
    };

    private final HttpExecutor http;

    public Downloader(HttpExecutor http) {
        this.http = http;
    }

    public DownloadUrl downloadUrl(String fileId, int expires, Disposition disposition) {
        List<QueryParam> query = new ArrayList<>(2);
        query.add(new QueryParam(FIELD_EXPIRES, String.valueOf(expires <= 0 ? DEFAULT_EXPIRES_SECONDS : expires)));
        query.add(new QueryParam(FIELD_DISPOSITION,
                (disposition == null ? Disposition.INLINE : disposition).getValue()));
        DownloadUrl result = http.call("GET", ApiPaths.downloadUrl(fileId), query, null, null, DOWNLOAD_URL_TYPE);
        if (result == null || result.getUrl() == null) {
            throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, 0, null, "下载 URL 响应缺少 url", null);
        }
        return result;
    }

    public List<DownloadUrl> downloadUrls(List<String> fileIds, int expires, Disposition disposition) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(FIELD_FILE_IDS, fileIds);
        body.put(FIELD_EXPIRES, Integer.valueOf(expires <= 0 ? DEFAULT_EXPIRES_SECONDS : expires));
        body.put(FIELD_DISPOSITION, (disposition == null ? Disposition.INLINE : disposition).getValue());
        Map<String, List<DownloadUrl>> result = http.call("POST", ApiPaths.DOWNLOAD_URLS, null, body,
                Signer.randomIdempotencyKey(), BATCH_TYPE);
        if (result == null || result.get("items") == null) {
            return Collections.emptyList();
        }
        return result.get("items");
    }

    public void download(String fileId, Path target, boolean resume) {
        Path part = partPath(target);
        ensureParentDirectory(target);
        long offset = preparePartFile(part, resume);
        DownloadUrl downloadUrl = downloadUrl(fileId, DEFAULT_EXPIRES_SECONDS, Disposition.INLINE);
        HttpUriRequestBase request = new HttpUriRequestBase("GET", URI.create(downloadUrl.getUrl()));
        if (offset > 0) {
            request.addHeader("Range", "bytes=" + offset + "-");
        }
        try (HttpResponseData response = http.executeTransfer(request)) {
            int status = response.getStatus();
            if (status == HTTP_RANGE_NOT_SATISFIABLE && offset > 0) {
                deleteQuietly(part);
                download(fileId, target, false);
                return;
            }
            if (status != HTTP_OK && status != HTTP_PARTIAL_CONTENT) {
                throw dataPlaneError(status, response.getBodyText());
            }
            boolean append = status == HTTP_PARTIAL_CONTENT && offset > 0;
            InputStream body = response.getBody();
            if (body == null) {
                throw new OsClientException(ErrorCodes.PROTOCOL_ERROR, status, null, "下载响应没有响应体", null);
            }
            writeBody(body, part, append);
        } catch (IOException ex) {
            throw new OsClientException(ErrorCodes.LOCAL_IO_ERROR, 0, null,
                    "下载失败，已保留 .part 供续传：" + part, null, ex);
        }
        movePartFile(part, target);
    }

    public boolean verify(String fileId, String expectedSha256) {
        if (expectedSha256 == null || !SHA256_PATTERN.matcher(expectedSha256).matches()) {
            return false;
        }
        FileMeta meta = http.call("GET", ApiPaths.file(fileId), null, null, null, FILE_META_TYPE);
        if (meta == null || meta.getSha256() == null) {
            return false;
        }
        DownloadUrl downloadUrl = downloadUrl(fileId, DEFAULT_EXPIRES_SECONDS, Disposition.INLINE);
        HttpUriRequestBase request = new HttpUriRequestBase("GET", URI.create(downloadUrl.getUrl()));
        try (HttpResponseData response = http.executeTransfer(request)) {
            if (response.getStatus() != HTTP_OK) {
                throw dataPlaneError(response.getStatus(), response.getBodyText());
            }
            InputStream body = response.getBody();
            if (body == null) {
                return false;
            }
            return expectedSha256.equalsIgnoreCase(Hashing.sha256Hex(body));
        } catch (IOException ex) {
            throw new OsClientException(ErrorCodes.NETWORK_ERROR, 0, null, "下载校验失败：" + fileId, null, ex);
        }
    }

    private long preparePartFile(Path part, boolean resume) {
        try {
            if (!resume) {
                Files.deleteIfExists(part);
                return 0L;
            }
            return Files.exists(part) ? Files.size(part) : 0L;
        } catch (IOException ex) {
            throw new OsClientException(ErrorCodes.LOCAL_IO_ERROR, 0, null, "准备临时文件失败：" + part, null, ex);
        }
    }

    private void writeBody(InputStream body, Path part, boolean append) throws IOException {
        OutputStream output = Files.newOutputStream(part, append
                ? new StandardOpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND}
                : new StandardOpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING});
        try {
            byte[] buffer = new byte[COPY_BUFFER_SIZE];
            int read;
            while ((read = body.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
        } finally {
            output.close();
        }
    }

    private void movePartFile(Path part, Path target) {
        try {
            try {
                Files.move(part, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new OsClientException(ErrorCodes.LOCAL_IO_ERROR, 0, null,
                    "下载完成但落盘改名失败：" + target, null, ex);
        }
    }

    private Path partPath(Path target) {
        if (target == null || target.getFileName() == null) {
            throw new IllegalArgumentException("target 必须是文件路径");
        }
        return target.resolveSibling(target.getFileName().toString() + SUFFIX_PART);
    }

    private void ensureParentDirectory(Path target) {
        Path parent = target.getParent();
        if (parent == null) {
            return;
        }
        try {
            Files.createDirectories(parent);
        } catch (IOException ex) {
            throw new OsClientException(ErrorCodes.LOCAL_IO_ERROR, 0, null, "创建目录失败：" + parent, null, ex);
        }
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            throw new OsClientException(ErrorCodes.LOCAL_IO_ERROR, 0, null, "删除临时文件失败：" + path, null, ex);
        }
    }

    private OsClientException dataPlaneError(int status, String bodyText) {
        String message = "下载失败 HTTP " + status;
        if (bodyText != null && !bodyText.isEmpty()) {
            message = message + "：" + bodyText;
        }
        return new OsClientException(ErrorCodes.DATA_PLANE_ERROR, status, null, message, null);
    }
}
