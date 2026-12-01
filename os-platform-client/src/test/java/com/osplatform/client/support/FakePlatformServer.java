package com.osplatform.client.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * 进程内伪平台：复刻 14 个 OpenAPI 的签名、幂等头、状态机与 S3 数据面，供 SDK 集成测试使用。
 *
 * <p>仅测试使用，不连接真实 MySQL/Redis/MinIO。</p>
 *
 * @author os-platform
 */
public final class FakePlatformServer implements AutoCloseable {

    public static final String APP_KEY = "ak-sdk-test";

    public static final String APP_SECRET = "sk-sdk-test";

    private static final int MAX_ATTEMPTS_BEFORE_SUCCESS = 3;

    private static final long MAX_CLOCK_SKEW_MILLIS = 300_000L;

    private static final Pattern DIGEST_PATTERN = Pattern.compile("^sha-256=:[A-Za-z0-9+/]{43}=:$");

    private static final String HEADER_APP_KEY = "X-App-Key";

    private static final String HEADER_TIMESTAMP = "X-Timestamp";

    private static final String HEADER_NONCE = "X-Nonce";

    private static final String HEADER_SIGN = "X-Sign";

    private static final String HEADER_IDEMPOTENCY_KEY = "Idempotency-Key";

    private static final String HEADER_CONTENT_DIGEST = "Content-Digest";

    private static final String STATUS_AVAILABLE = "AVAILABLE";

    private static final String STATUS_DELETED = "DELETED";

    private static final String STATUS_ABORTED = "ABORTED";

    private final ObjectMapper mapper = new ObjectMapper();

    private final HttpServer server;

    private final ThreadPoolExecutor executor;

    private final Map<String, FakeFile> files = new ConcurrentHashMap<>();

    private final Map<String, FakeFile> filesByObjectKey = new ConcurrentHashMap<>();

    private final Map<String, FakeUpload> uploads = new ConcurrentHashMap<>();

    private final Map<String, String> requestIds = new ConcurrentHashMap<>();

    private final Map<String, CachedResponse> idempotent = new ConcurrentHashMap<>();

    private final Set<String> nonces = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private final List<RecordedRequest> requests = Collections.synchronizedList(new ArrayList<RecordedRequest>());

    private final Map<Integer, AtomicInteger> partFailures = new ConcurrentHashMap<>();

    private final Map<Integer, AtomicInteger> partPutCounts = new ConcurrentHashMap<>();

    private final List<Integer> presignedPartNumbers = Collections.synchronizedList(new ArrayList<Integer>());

    private final AtomicInteger sequence = new AtomicInteger(1);

    private final AtomicInteger activePuts = new AtomicInteger();

    private final AtomicInteger maxActivePuts = new AtomicInteger();

    private final AtomicLong totalPutBytes = new AtomicLong();

    private volatile int partSize = 8 * 1024 * 1024;

    private volatile long threshold = 8L * 1024 * 1024;

    private volatile long maxFileSize = 6L * 1024 * 1024 * 1024;

    private volatile boolean instantEnabled = true;

    private volatile boolean expireFirstPartUrl;

    private volatile boolean expiredUrlServed;

    private volatile int presignUploadFailures;

    private volatile int presignUploadFailureCode;

    private volatile int completeMismatchRemaining;

    private volatile boolean timestampExpiredOnce;

    private volatile int confirmProcessingRemaining;

    private volatile String lastRangeHeader;

    private volatile String lastPutContentType;

    private volatile long partDelayMillis;

    public FakePlatformServer() {
        try {
            this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException ex) {
            throw new IllegalStateException("启动伪平台失败", ex);
        }
        this.executor = new ThreadPoolExecutor(8, 8, 60L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<Runnable>(), new ServerThreadFactory());
        server.setExecutor(executor);
        server.createContext("/", this::handle);
        server.start();
    }

    public String endpoint() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public void setThreshold(long threshold) {
        this.threshold = threshold;
    }

    public void setPartSize(int partSize) {
        this.partSize = partSize;
    }

    public void setPartDelayMillis(long partDelayMillis) {
        this.partDelayMillis = partDelayMillis;
    }

    public void setMaxFileSize(long maxFileSize) {
        this.maxFileSize = maxFileSize;
    }

    public void setInstantEnabled(boolean instantEnabled) {
        this.instantEnabled = instantEnabled;
    }

    public void setExpireFirstPartUrl(boolean expireFirstPartUrl) {
        this.expireFirstPartUrl = expireFirstPartUrl;
        this.expiredUrlServed = false;
    }

    public void failPart(int partNumber, int times) {
        partFailures.put(Integer.valueOf(partNumber), new AtomicInteger(times));
    }

    public void failPresignUpload(int times, int code) {
        this.presignUploadFailures = times;
        this.presignUploadFailureCode = code;
    }

    public void failCompleteWithMismatch(int times) {
        this.completeMismatchRemaining = times;
    }

    public void expireTimestampOnce() {
        this.timestampExpiredOnce = true;
    }

    public void processConfirmOnce() {
        this.confirmProcessingRemaining = 1;
    }

    public int partPutCount(int partNumber) {
        AtomicInteger count = partPutCounts.get(Integer.valueOf(partNumber));
        return count == null ? 0 : count.get();
    }

    public int maxConcurrentPuts() {
        return maxActivePuts.get();
    }

    public long totalPutBytes() {
        return totalPutBytes.get();
    }

    public List<Integer> presignedPartNumbers() {
        synchronized (presignedPartNumbers) {
            return new ArrayList<>(presignedPartNumbers);
        }
    }

    public List<RecordedRequest> requests() {
        synchronized (requests) {
            return new ArrayList<>(requests);
        }
    }

    public List<RecordedRequest> requestsOf(String pathSuffix) {
        List<RecordedRequest> matched = new ArrayList<>();
        for (RecordedRequest request : requests()) {
            if (request.getPath().endsWith(pathSuffix)) {
                matched.add(request);
            }
        }
        return matched;
    }

    public String lastRangeHeader() {
        return lastRangeHeader;
    }

    public String lastPutContentType() {
        return lastPutContentType;
    }

    public FakeFile file(String fileId) {
        return files.get(fileId);
    }

    public FakeFile fileByObjectKey(String objectKey) {
        return filesByObjectKey.get(objectKey);
    }

    public FakeFile fileByBizKey(String bizKey) {
        for (FakeFile file : files.values()) {
            if (bizKey != null && bizKey.equals(file.getBizKey())) {
                return file;
            }
        }
        return null;
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            if (path.startsWith("/s3/")) {
                handleS3(exchange, path);
                return;
            }
            byte[] body = readAll(exchange.getRequestBody());
            record(exchange, body);
            if (!authorize(exchange, body)) {
                return;
            }
            route(exchange, body);
        } catch (RuntimeException ex) {
            writeJson(exchange, error(500, 50000, "伪平台内部错误：" + ex.getMessage()));
        }
    }

    private void route(HttpExchange exchange, byte[] body) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        Map<String, Object> json = body.length == 0 ? Collections.<String, Object>emptyMap() : readMap(body);
        if ("POST".equals(method)) {
            handleIdempotentPost(exchange, body, path, json);
            return;
        }
        FakeResponse response;
        if ("/openapi/v1/files/multipart/init".equals(path)) {
            response = initMultipart(json);
        } else if (path.matches("/openapi/v1/files/multipart/[^/]+/parts")) {
            response = listParts(fileIdOfMultipart(path));
        } else if (path.matches("/openapi/v1/files/by-biz-key/[^/]+")) {
            response = getByBizKey(path.substring(path.lastIndexOf('/') + 1));
        } else if (path.matches("/openapi/v1/files/[^/]+/download-url")) {
            response = downloadUrl(fileIdOf(path, "/download-url"));
        } else if (path.matches("/openapi/v1/files/[^/]+")) {
            String fileId = path.substring(path.lastIndexOf('/') + 1);
            response = "DELETE".equals(method) ? delete(fileId) : fileMeta(fileId);
        } else if ("/openapi/v1/app/config".equals(path)) {
            response = appConfig();
        } else {
            response = error(404, 404, "接口不存在");
        }
        writeJson(exchange, response);
    }

    private void handleIdempotentPost(HttpExchange exchange, byte[] body, String path,
                                      Map<String, Object> json) throws IOException {
        String key = exchange.getRequestHeaders().getFirst(HEADER_IDEMPOTENCY_KEY);
        String digest = exchange.getRequestHeaders().getFirst(HEADER_CONTENT_DIGEST);
        if (key == null || digest == null || !DIGEST_PATTERN.matcher(digest).matches()) {
            writeJson(exchange, error(400, 40005, "缺少或非法的幂等头"));
            return;
        }
        String fingerprint = exchange.getRequestMethod() + "\n" + path + "\n"
                + exchange.getRequestURI().getRawQuery() + "\n" + digest;
        CachedResponse cached = idempotent.get(key);
        if (cached != null) {
            if (cached.getFingerprint().equals(fingerprint)) {
                writeJson(exchange, cached.getResponse());
            } else {
                writeJson(exchange, error(422, 40901, "幂等键已被不同请求使用"));
            }
            return;
        }
        FakeResponse response = dispatchPost(path, json, exchange);
        if (response.getStatus() == 200) {
            idempotent.put(key, new CachedResponse(fingerprint, response));
        }
        writeJson(exchange, response);
    }

    private FakeResponse dispatchPost(String path, Map<String, Object> json, HttpExchange exchange) {
        if ("/openapi/v1/files/presign-upload".equals(path)) {
            return presignUpload(json);
        }
        if ("/openapi/v1/files/download-urls".equals(path)) {
            @SuppressWarnings("unchecked")
            List<String> fileIds = (List<String>) json.get("fileIds");
            return downloadUrls(fileIds);
        }
        if ("/openapi/v1/files/multipart/init".equals(path)) {
            return initMultipart(json);
        }
        if (path.matches("/openapi/v1/files/multipart/[^/]+/parts/presign")) {
            return presignParts(fileIdOfMultipart(path), json);
        }
        if (path.matches("/openapi/v1/files/multipart/[^/]+/complete")) {
            return complete(fileIdOfMultipart(path), json, exchange);
        }
        if (path.matches("/openapi/v1/files/multipart/[^/]+/abort")) {
            return abort(fileIdOfMultipart(path));
        }
        if (path.matches("/openapi/v1/files/[^/]+/confirm")) {
            return confirm(fileIdOf(path, "/confirm"));
        }
        if (path.matches("/openapi/v1/files/[^/]+/restore")) {
            return restore(fileIdOf(path, "/restore"));
        }
        return error(404, 404, "接口不存在");
    }

    private FakeResponse appConfig() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("multipartThreshold", Integer.valueOf((int) threshold));
        data.put("maxFileSize", String.valueOf(maxFileSize));
        data.put("instantUploadEnabled", Boolean.valueOf(instantEnabled));
        data.put("allowedTypes", Collections.singletonList("*/*"));
        return ok(data);
    }

    private FakeResponse presignUpload(Map<String, Object> json) {
        if (presignUploadFailures > 0) {
            presignUploadFailures--;
            int code = presignUploadFailureCode == 0 ? 50000 : presignUploadFailureCode;
            return error(500, code, "预签名失败（注入）");
        }
        long size = longOf(json.get("size"));
        String sha256 = (String) json.get("sha256");
        String bizKey = (String) json.get("bizKey");
        String fileName = (String) json.get("fileName");
        String contentType = (String) json.get("contentType");
        if (size > maxFileSize) {
            return error(413, 41301, "单文件超过上限");
        }
        if (size > threshold) {
            return error(413, 41304, "文件超过普通上传阈值，请使用分片上传");
        }
        FakeFile reusable = findByBizKey(bizKey, size, sha256);
        if (reusable != null) {
            return ok(presignResult(reusable.getFileId(), false, null));
        }
        FakeFile instant = findInstant(sha256, size);
        if (instant != null) {
            FakeFile copy = newFile(instant.getFileName(), instant.getContentType(), size, sha256, bizKey);
            copy.setStatus(STATUS_AVAILABLE);
            copy.setContent(instant.getContent());
            files.put(copy.getFileId(), copy);
            filesByObjectKey.put(copy.getObjectKey(), copy);
            return ok(presignResult(copy.getFileId(), true, null));
        }
        FakeFile file = newFile(fileName, contentType, size, sha256, bizKey);
        String url = endpoint() + "/s3/" + file.getObjectKey() + "?put=1";
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", contentType);
        return ok(presignResult(file.getFileId(), false, url, headers));
    }

    private FakeResponse initMultipart(Map<String, Object> json) {
        long size = longOf(json.get("size"));
        String sha256 = (String) json.get("sha256");
        String bizKey = (String) json.get("bizKey");
        String requestId = (String) json.get("requestId");
        String fileName = (String) json.get("fileName");
        String contentType = (String) json.get("contentType");
        if (size > maxFileSize) {
            return error(413, 41301, "单文件超过上限");
        }
        if (size <= threshold) {
            return error(413, 41304, "文件未超过普通上传阈值，请使用普通上传");
        }
        String existingFileId = requestIds.get(requestId);
        if (existingFileId != null) {
            FakeUpload upload = findUploadByFileId(existingFileId);
            if (upload != null) {
                return ok(initResult(upload, true));
            }
        }
        FakeUpload active = findActiveUpload(bizKey, size, sha256);
        if (active != null) {
            return ok(initResult(active, true));
        }
        FakeFile instant = findInstant(sha256, size);
        if (instant != null) {
            FakeFile copy = newFile(instant.getFileName(), instant.getContentType(), size, sha256, bizKey);
            copy.setStatus(STATUS_AVAILABLE);
            copy.setContent(instant.getContent());
            files.put(copy.getFileId(), copy);
            filesByObjectKey.put(copy.getObjectKey(), copy);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("fileId", copy.getFileId());
            data.put("instant", Boolean.TRUE);
            data.put("uploadedParts", Collections.emptyList());
            return ok(data);
        }
        FakeFile file = newFile(fileName, contentType, size, sha256, bizKey);
        file.setStatus("UPLOADING");
        int partCount = (int) ((size + partSize - 1) / partSize);
        FakeUpload upload = new FakeUpload();
        upload.setFileId(file.getFileId());
        upload.setUploadId("up-" + sequence.getAndIncrement());
        upload.setObjectKey(file.getObjectKey());
        upload.setSize(size);
        upload.setPartSize(partSize);
        upload.setPartCount(partCount);
        upload.setBizKey(bizKey);
        upload.setSha256(sha256);
        uploads.put(upload.getUploadId(), upload);
        requestIds.put(requestId, file.getFileId());
        return ok(initResult(upload, false));
    }

    private FakeResponse presignParts(String fileId, Map<String, Object> json) {
        FakeUpload upload = findUploadByFileId(fileId);
        if (upload == null) {
            return error(404, 40402, "上传会话不存在");
        }
        @SuppressWarnings("unchecked")
        List<Object> numbers = (List<Object>) json.get("partNumbers");
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object value : numbers) {
            int partNumber = ((Number) value).intValue();
            presignedPartNumbers.add(Integer.valueOf(partNumber));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("partNumber", Integer.valueOf(partNumber));
            item.put("url", endpoint() + "/s3/" + upload.getObjectKey() + "?uploadId="
                    + upload.getUploadId() + "&partNumber=" + partNumber
                    + "&gen=" + sequence.getAndIncrement());
            item.put("expiresAt", "2026-12-01T13:00:00+08:00");
            result.add(item);
        }
        return ok(result);
    }

    private FakeResponse listParts(String fileId) {
        FakeUpload upload = findUploadByFileId(fileId);
        if (upload == null) {
            return error(404, 40402, "上传会话不存在");
        }
        List<Map<String, Object>> uploaded = new ArrayList<>();
        List<Integer> missing = new ArrayList<>();
        for (int number = 1; number <= upload.getPartCount(); number++) {
            FakePart part = upload.getParts().get(Integer.valueOf(number));
            if (part == null) {
                missing.add(Integer.valueOf(number));
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("partNumber", Integer.valueOf(number));
            item.put("size", String.valueOf(part.getSize()));
            item.put("etag", part.getEtag());
            uploaded.add(item);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("uploadId", upload.getUploadId());
        data.put("partSize", Integer.valueOf(upload.getPartSize()));
        data.put("partCount", Integer.valueOf(upload.getPartCount()));
        data.put("uploaded", uploaded);
        data.put("missing", missing);
        return ok(data);
    }

    private FakeResponse complete(String fileId, Map<String, Object> json, HttpExchange exchange) {
        FakeFile file = files.get(fileId);
        if (file == null) {
            return error(404, 40401, "文件不存在");
        }
        if (STATUS_AVAILABLE.equals(file.getStatus())) {
            return ok(fileMetaMap(file));
        }
        FakeUpload upload = findUploadByFileId(fileId);
        if (upload == null) {
            return error(404, 40402, "上传会话不存在");
        }
        if (completeMismatchRemaining > 0) {
            completeMismatchRemaining--;
            Map<String, Object> diff = new LinkedHashMap<>();
            diff.put("missing", Collections.emptyList());
            diff.put("unreported", Collections.emptyList());
            diff.put("tooSmall", Collections.emptyList());
            Map<String, Object> mismatch = new LinkedHashMap<>();
            mismatch.put("partNumber", Integer.valueOf(1));
            mismatch.put("client", "client-etag");
            mismatch.put("server", "server-etag");
            diff.put("etagMismatch", Collections.singletonList(mismatch));
            return errorData(409, 40905, "分片核对不一致", diff);
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> parts = (List<Map<String, Object>>) json.get("parts");
        Map<Integer, String> client = new LinkedHashMap<>();
        if (parts != null) {
            for (Map<String, Object> part : parts) {
                client.put(Integer.valueOf(((Number) part.get("partNumber")).intValue()),
                        stripQuotes((String) part.get("etag")));
            }
        }
        List<Integer> missing = new ArrayList<>();
        List<Integer> unreported = new ArrayList<>();
        List<Map<String, Object>> mismatch = new ArrayList<>();
        for (int number = 1; number <= upload.getPartCount(); number++) {
            FakePart part = upload.getParts().get(Integer.valueOf(number));
            String clientEtag = client.get(Integer.valueOf(number));
            if (part == null) {
                continue;
            }
            if (clientEtag == null) {
                missing.add(Integer.valueOf(number));
            } else if (!clientEtag.equalsIgnoreCase(part.getEtag())) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("partNumber", Integer.valueOf(number));
                item.put("client", clientEtag);
                item.put("server", part.getEtag());
                mismatch.add(item);
            }
        }
        for (Integer number : client.keySet()) {
            if (upload.getParts().get(number) == null) {
                unreported.add(number);
            }
        }
        if (!missing.isEmpty() || !unreported.isEmpty() || !mismatch.isEmpty()
                || client.size() != upload.getPartCount()) {
            Map<String, Object> diff = new LinkedHashMap<>();
            diff.put("missing", missing);
            diff.put("unreported", unreported);
            diff.put("tooSmall", Collections.emptyList());
            diff.put("etagMismatch", mismatch);
            return errorData(409, 40905, "分片核对不一致", diff);
        }
        file.setStatus(STATUS_AVAILABLE);
        file.setContent(null);
        return ok(fileMetaMap(file));
    }

    private FakeResponse abort(String fileId) {
        FakeFile file = files.get(fileId);
        if (file == null) {
            return error(404, 40401, "文件不存在");
        }
        if (!STATUS_ABORTED.equals(file.getStatus()) && !STATUS_AVAILABLE.equals(file.getStatus())) {
            file.setStatus(STATUS_ABORTED);
        }
        return ok(null);
    }

    private FakeResponse confirm(String fileId) {
        if (confirmProcessingRemaining > 0) {
            confirmProcessingRemaining--;
            return error(409, 40903, "幂等请求处理中");
        }
        FakeFile file = files.get(fileId);
        if (file == null) {
            return error(404, 40401, "文件不存在");
        }
        if (STATUS_AVAILABLE.equals(file.getStatus())) {
            return ok(fileMetaMap(file));
        }
        if (file.getContent() == null || file.getContent().length != file.getSize()) {
            return error(404, 40403, "对象尚未上传");
        }
        file.setStatus(STATUS_AVAILABLE);
        return ok(fileMetaMap(file));
    }

    private FakeResponse fileMeta(String fileId) {
        FakeFile file = files.get(fileId);
        if (file == null) {
            return error(404, 40401, "文件不存在");
        }
        return ok(fileMetaMap(file));
    }

    private FakeResponse getByBizKey(String bizKey) {
        for (FakeFile file : files.values()) {
            if (STATUS_AVAILABLE.equals(file.getStatus()) && bizKey.equals(file.getBizKey())) {
                return ok(fileMetaMap(file));
            }
        }
        return error(404, 40401, "文件不存在");
    }

    private FakeResponse downloadUrl(String fileId) {
        FakeFile file = files.get(fileId);
        if (file == null || !STATUS_AVAILABLE.equals(file.getStatus())) {
            return error(404, 40401, "文件不存在");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("url", endpoint() + "/s3/" + file.getObjectKey() + "?get=1");
        data.put("expiresAt", "2026-12-01T12:00:00+08:00");
        return ok(data);
    }

    private FakeResponse downloadUrls(List<String> fileIds) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (String fileId : fileIds) {
            FakeFile file = files.get(fileId);
            if (file == null || !STATUS_AVAILABLE.equals(file.getStatus())) {
                return error(404, 40401, "文件不存在");
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("fileId", fileId);
            item.put("url", endpoint() + "/s3/" + file.getObjectKey() + "?get=1");
            item.put("expiresAt", "2026-12-01T12:00:00+08:00");
            items.add(item);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        return ok(data);
    }

    private FakeResponse delete(String fileId) {
        FakeFile file = files.get(fileId);
        if (file == null) {
            return error(404, 40401, "文件不存在");
        }
        if (STATUS_DELETED.equals(file.getStatus())) {
            return ok(null);
        }
        if (!STATUS_AVAILABLE.equals(file.getStatus())) {
            return error(409, 40902, "当前状态不允许删除");
        }
        file.setStatus(STATUS_DELETED);
        return ok(null);
    }

    private FakeResponse restore(String fileId) {
        FakeFile file = files.get(fileId);
        if (file == null) {
            return error(404, 40401, "文件不存在");
        }
        if (!STATUS_DELETED.equals(file.getStatus())) {
            return error(409, 40902, "当前状态不允许恢复");
        }
        file.setStatus(STATUS_AVAILABLE);
        return ok(fileMetaMap(file));
    }

    private void handleS3(HttpExchange exchange, String path) throws IOException {
        String objectKey = path.substring("/s3/".length());
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        if ("GET".equals(exchange.getRequestMethod())) {
            serveGet(exchange, objectKey);
            return;
        }
        int active = activePuts.incrementAndGet();
        maxActivePuts.accumulateAndGet(active, Math::max);
        try {
            String partNumberValue = query.get("partNumber");
            if (partNumberValue != null) {
                putPart(exchange, query, Integer.parseInt(partNumberValue));
            } else {
                putWholeObject(exchange, objectKey);
            }
        } finally {
            activePuts.decrementAndGet();
        }
    }

    private void putWholeObject(HttpExchange exchange, String objectKey) throws IOException {
        lastPutContentType = exchange.getRequestHeaders().getFirst("Content-Type");
        StreamResult result = drain(exchange.getRequestBody(), true);
        totalPutBytes.addAndGet(result.size);
        FakeFile file = filesByObjectKey.get(objectKey);
        if (file == null) {
            writeText(exchange, 404, "NoSuchKey");
            return;
        }
        file.setContent(result.content);
        exchange.getResponseHeaders().set("ETag", quote(result.etag));
        writeText(exchange, 200, "");
    }

    private void putPart(HttpExchange exchange, Map<String, String> query, int partNumber) throws IOException {
        FakeUpload upload = uploads.get(query.get("uploadId"));
        if (upload == null) {
            writeText(exchange, 404, "NoSuchUpload");
            return;
        }
        if (partDelayMillis > 0) {
            try {
                Thread.sleep(partDelayMillis);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        StreamResult result = drain(exchange.getRequestBody(), false);
        totalPutBytes.addAndGet(result.size);
        partPutCounts.computeIfAbsent(Integer.valueOf(partNumber), key -> new AtomicInteger())
                .incrementAndGet();
        AtomicInteger failures = partFailures.get(Integer.valueOf(partNumber));
        if (failures != null && failures.getAndDecrement() > 0) {
            writeText(exchange, 500, "injected part failure");
            return;
        }
        if (expireFirstPartUrl && !expiredUrlServed) {
            expiredUrlServed = true;
            writeText(exchange, 403, "Request has expired");
            return;
        }
        upload.getParts().put(Integer.valueOf(partNumber), new FakePart(result.size, result.etag));
        exchange.getResponseHeaders().set("ETag", quote(result.etag));
        writeText(exchange, 200, "");
    }

    private void serveGet(HttpExchange exchange, String objectKey) throws IOException {
        FakeFile file = filesByObjectKey.get(objectKey);
        if (file == null || file.getContent() == null) {
            writeText(exchange, 404, "NoSuchKey");
            return;
        }
        byte[] content = file.getContent();
        String range = exchange.getRequestHeaders().getFirst("Range");
        lastRangeHeader = range;
        int start = 0;
        if (range != null && range.startsWith("bytes=") && range.endsWith("-")) {
            start = Integer.parseInt(range.substring("bytes=".length(), range.length() - 1));
        }
        if (start >= content.length) {
            writeText(exchange, 416, "Range Not Satisfiable");
            return;
        }
        int status = start > 0 ? 206 : 200;
        if (status == 206) {
            exchange.getResponseHeaders().set("Content-Range",
                    "bytes " + start + "-" + (content.length - 1) + "/" + content.length);
        }
        exchange.sendResponseHeaders(status, content.length - start);
        OutputStream output = exchange.getResponseBody();
        output.write(content, start, content.length - start);
        output.close();
    }

    private boolean authorize(HttpExchange exchange, byte[] body) throws IOException {
        String appKey = exchange.getRequestHeaders().getFirst(HEADER_APP_KEY);
        String timestamp = exchange.getRequestHeaders().getFirst(HEADER_TIMESTAMP);
        String nonce = exchange.getRequestHeaders().getFirst(HEADER_NONCE);
        String sign = exchange.getRequestHeaders().getFirst(HEADER_SIGN);
        if (appKey == null || timestamp == null || nonce == null || sign == null) {
            writeJson(exchange, error(400, 40001, "缺少签名头"));
            return false;
        }
        long requestTime;
        try {
            requestTime = Long.parseLong(timestamp);
        } catch (NumberFormatException ex) {
            writeJson(exchange, error(400, 40001, "时间戳非法"));
            return false;
        }
        if (timestampExpiredOnce) {
            timestampExpiredOnce = false;
            writeJson(exchange, error(400, 40002, "时间戳超出允许偏差"));
            return false;
        }
        if (Math.abs(System.currentTimeMillis() - requestTime) > MAX_CLOCK_SKEW_MILLIS) {
            writeJson(exchange, error(400, 40002, "时间戳超出允许偏差"));
            return false;
        }
        if (!nonces.add(nonce)) {
            writeJson(exchange, error(400, 40001, "nonce 重放"));
            return false;
        }
        String path = exchange.getRequestURI().getRawPath();
        String canonicalQuery = canonicalQuery(exchange.getRequestURI().getRawQuery());
        String bodyHash = sha256Hex(body);
        String expected = hmacHex(APP_SECRET,
                exchange.getRequestMethod() + "\n" + path + "\n" + canonicalQuery + "\n"
                        + timestamp + "\n" + nonce + "\n" + bodyHash);
        if (!expected.equals(sign.toLowerCase(Locale.ROOT))) {
            writeJson(exchange, error(400, 40001, "签名无效"));
            return false;
        }
        return true;
    }

    private void record(HttpExchange exchange, byte[] body) {
        Map<String, String> headers = new LinkedHashMap<>();
        for (String name : exchange.getRequestHeaders().keySet()) {
            headers.put(name, exchange.getRequestHeaders().getFirst(name));
        }
        requests.add(new RecordedRequest(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                exchange.getRequestURI().getRawQuery(), sha256Hex(body), headers));
    }

    private FakeFile newFile(String fileName, String contentType, long size, String sha256, String bizKey) {
        FakeFile file = new FakeFile();
        String fileId = "file-" + sequence.getAndIncrement();
        file.setFileId(fileId);
        file.setFileName(fileName);
        file.setContentType(contentType);
        file.setSize(size);
        file.setSha256(sha256);
        file.setBizKey(bizKey);
        file.setStatus("PENDING");
        file.setObjectKey("obj-" + fileId);
        files.put(fileId, file);
        filesByObjectKey.put(file.getObjectKey(), file);
        return file;
    }

    private FakeFile findByBizKey(String bizKey, long size, String sha256) {
        if (bizKey == null) {
            return null;
        }
        for (FakeFile file : files.values()) {
            if (STATUS_AVAILABLE.equals(file.getStatus()) && bizKey.equals(file.getBizKey())
                    && file.getSize() == size
                    && (file.getSha256() == null || sha256 == null || file.getSha256().equals(sha256))) {
                return file;
            }
        }
        return null;
    }

    private FakeFile findInstant(String sha256, long size) {
        if (!instantEnabled || sha256 == null) {
            return null;
        }
        for (FakeFile file : files.values()) {
            if (STATUS_AVAILABLE.equals(file.getStatus()) && sha256.equals(file.getSha256())
                    && file.getSize() == size) {
                return file;
            }
        }
        return null;
    }

    private FakeUpload findActiveUpload(String bizKey, long size, String sha256) {
        if (bizKey == null) {
            return null;
        }
        for (FakeUpload upload : uploads.values()) {
            if (upload.getFileId() != null && bizKey.equals(upload.getBizKey())
                    && upload.getSize() == size
                    && (upload.getSha256() == null || sha256 == null || upload.getSha256().equals(sha256))) {
                FakeFile file = files.get(upload.getFileId());
                if (file != null && "UPLOADING".equals(file.getStatus())) {
                    return upload;
                }
            }
        }
        return null;
    }

    private FakeUpload findUploadByFileId(String fileId) {
        for (FakeUpload upload : uploads.values()) {
            if (upload.getFileId() != null && upload.getFileId().equals(fileId)) {
                return upload;
            }
        }
        return null;
    }

    private Map<String, Object> presignResult(String fileId, boolean instant, String url) {
        Map<String, String> headers = new LinkedHashMap<>();
        return presignResult(fileId, instant, url, headers);
    }

    private Map<String, Object> presignResult(String fileId, boolean instant, String url,
                                              Map<String, String> headers) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fileId", fileId);
        data.put("instant", Boolean.valueOf(instant));
        data.put("uploadUrl", url);
        data.put("headers", headers);
        data.put("expiresAt", url == null ? null : "2026-12-01T12:00:00+08:00");
        return data;
    }

    private Map<String, Object> initResult(FakeUpload upload, boolean reuse) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fileId", upload.getFileId());
        data.put("instant", Boolean.FALSE);
        data.put("uploadId", upload.getUploadId());
        data.put("partSize", Integer.valueOf(upload.getPartSize()));
        data.put("partCount", Integer.valueOf(upload.getPartCount()));
        data.put("expireAt", "2026-12-02T12:00:00+08:00");
        List<Map<String, Object>> uploaded = new ArrayList<>();
        if (reuse) {
            for (Map.Entry<Integer, FakePart> entry : upload.getParts().entrySet()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("partNumber", entry.getKey());
                item.put("size", String.valueOf(entry.getValue().getSize()));
                item.put("etag", entry.getValue().getEtag());
                uploaded.add(item);
            }
        }
        data.put("uploadedParts", uploaded);
        return data;
    }

    private Map<String, Object> fileMetaMap(FakeFile file) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fileId", file.getFileId());
        data.put("fileName", file.getFileName());
        data.put("contentType", file.getContentType());
        data.put("size", String.valueOf(file.getSize()));
        data.put("sha256", file.getSha256());
        data.put("bizKey", file.getBizKey());
        data.put("status", file.getStatus());
        data.put("createTime", "2026-12-01T10:00:00+08:00");
        data.put("updateTime", "2026-12-01T10:00:00+08:00");
        return data;
    }

    private FakeResponse ok(Object data) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("code", Integer.valueOf(0));
        root.put("message", "success");
        root.put("data", data);
        root.put("requestId", "req-test");
        return new FakeResponse(200, root);
    }

    private FakeResponse error(int status, int code, String message) {
        return errorData(status, code, message, null);
    }

    private FakeResponse errorData(int status, int code, String message, Object data) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("code", Integer.valueOf(code));
        root.put("message", message);
        root.put("data", data);
        root.put("requestId", "req-test");
        return new FakeResponse(status, root);
    }

    private void writeJson(HttpExchange exchange, FakeResponse response) throws IOException {
        byte[] body;
        try {
            body = mapper.writeValueAsBytes(response.body);
        } catch (IOException ex) {
            body = "{\"code\":50000,\"message\":\"serialize error\"}".getBytes(StandardCharsets.UTF_8);
        }
        exchange.getResponseHeaders().set("Content-Type", "application/json;charset=UTF-8");
        exchange.sendResponseHeaders(response.status, body.length);
        OutputStream output = exchange.getResponseBody();
        output.write(body);
        output.close();
    }

    private void writeText(HttpExchange exchange, int status, String text) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain;charset=UTF-8");
        exchange.sendResponseHeaders(status, body.length);
        OutputStream output = exchange.getResponseBody();
        output.write(body);
        output.close();
    }

    private static byte[] readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static StreamResult drain(InputStream input, boolean storeContent) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("MD5");
        } catch (Exception ex) {
            throw new IOException("MD5 不可用", ex);
        }
        ByteArrayOutputStream content = storeContent ? new ByteArrayOutputStream() : null;
        long size = 0L;
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            digest.update(buffer, 0, read);
            size += read;
            if (content != null && size <= 4L * 1024 * 1024) {
                content.write(buffer, 0, read);
            }
        }
        return new StreamResult(size, toHex(digest.digest()), content == null ? new byte[0] : content.toByteArray());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readMap(byte[] body) {
        try {
            return mapper.readValue(body, Map.class);
        } catch (IOException ex) {
            return Collections.emptyMap();
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> result = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return result;
        }
        for (String pair : rawQuery.split("&")) {
            int separator = pair.indexOf('=');
            if (separator < 0) {
                result.put(decode(pair), "");
            } else {
                result.put(decode(pair.substring(0, separator)), decode(pair.substring(separator + 1)));
            }
        }
        return result;
    }

    private static String canonicalQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isEmpty()) {
            return "";
        }
        List<String[]> pairs = new ArrayList<>();
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int separator = pair.indexOf('=');
            String name = separator < 0 ? pair : pair.substring(0, separator);
            String value = separator < 0 ? "" : pair.substring(separator + 1);
            pairs.add(new String[]{encode(decode(name)), encode(decode(value))});
        }
        Collections.sort(pairs, (left, right) -> {
            int byName = left[0].compareTo(right[0]);
            return byName != 0 ? byName : left[1].compareTo(right[1]);
        });
        StringBuilder builder = new StringBuilder();
        for (String[] pair : pairs) {
            if (builder.length() > 0) {
                builder.append('&');
            }
            builder.append(pair[0]).append('=').append(pair[1]);
        }
        return builder.toString();
    }

    private static String encode(String value) {
        try {
            return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8.name())
                    .replace("+", "%20").replace("*", "%2A").replace("%7E", "~");
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (Exception ex) {
            return value;
        }
    }

    private static String sha256Hex(byte[] data) {
        try {
            return toHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String hmacHex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return toHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(Character.forDigit((value >> 4) & 0xF, 16))
                    .append(Character.forDigit(value & 0xF, 16));
        }
        return builder.toString();
    }

    private static String stripQuotes(String etag) {
        if (etag == null) {
            return null;
        }
        String value = etag.trim();
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static String quote(String etag) {
        return "\"" + etag + "\"";
    }

    private static long longOf(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }

    private static String fileIdOf(String path, String suffix) {
        String trimmed = path.substring(0, path.length() - suffix.length());
        return trimmed.substring(trimmed.lastIndexOf('/') + 1);
    }

    private static String fileIdOfMultipart(String path) {
        String trimmed = path.substring("/openapi/v1/files/multipart/".length());
        int separator = trimmed.indexOf('/');
        return separator < 0 ? trimmed : trimmed.substring(0, separator);
    }

    /**
     * 供测试断言的请求快照。
     */
    public static final class RecordedRequest {

        private final String method;

        private final String path;

        private final String query;

        private final String bodySha256;

        private final Map<String, String> headers;

        RecordedRequest(String method, String path, String query, String bodySha256,
                        Map<String, String> headers) {
            this.method = method;
            this.path = path;
            this.query = query;
            this.bodySha256 = bodySha256;
            this.headers = headers;
        }

        public String getMethod() {
            return method;
        }

        public String getPath() {
            return path;
        }

        public String getQuery() {
            return query;
        }

        public String getBodySha256() {
            return bodySha256;
        }

        public String header(String name) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(name)) {
                    return entry.getValue();
                }
            }
            return null;
        }

        @Override
        public String toString() {
            return method + " " + path + "?" + query + " headers=" + headers;
        }
    }

    /**
     * 伪文件记录。
     */
    public static final class FakeFile {

        private String fileId;

        private String fileName;

        private String contentType;

        private long size;

        private String sha256;

        private String bizKey;

        private String status;

        private String objectKey;

        private byte[] content;

        public String getFileId() {
            return fileId;
        }

        void setFileId(String fileId) {
            this.fileId = fileId;
        }

        public String getFileName() {
            return fileName;
        }

        void setFileName(String fileName) {
            this.fileName = fileName;
        }

        public String getContentType() {
            return contentType;
        }

        void setContentType(String contentType) {
            this.contentType = contentType;
        }

        public long getSize() {
            return size;
        }

        void setSize(long size) {
            this.size = size;
        }

        public String getSha256() {
            return sha256;
        }

        void setSha256(String sha256) {
            this.sha256 = sha256;
        }

        public String getBizKey() {
            return bizKey;
        }

        void setBizKey(String bizKey) {
            this.bizKey = bizKey;
        }

        public String getStatus() {
            return status;
        }

        void setStatus(String status) {
            this.status = status;
        }

        public String getObjectKey() {
            return objectKey;
        }

        void setObjectKey(String objectKey) {
            this.objectKey = objectKey;
        }

        public byte[] getContent() {
            return content;
        }

        void setContent(byte[] content) {
            this.content = content;
        }

        @Override
        public String toString() {
            return "FakeFile{fileId='" + fileId + "', status='" + status + "', size=" + size + "}";
        }
    }

    private static final class FakeUpload {

        private String fileId;

        private String uploadId;

        private String objectKey;

        private long size;

        private int partSize;

        private int partCount;

        private String bizKey;

        private String sha256;

        private final Map<Integer, FakePart> parts = new ConcurrentHashMap<>();

        String getFileId() {
            return fileId;
        }

        void setFileId(String fileId) {
            this.fileId = fileId;
        }

        String getUploadId() {
            return uploadId;
        }

        void setUploadId(String uploadId) {
            this.uploadId = uploadId;
        }

        String getObjectKey() {
            return objectKey;
        }

        void setObjectKey(String objectKey) {
            this.objectKey = objectKey;
        }

        long getSize() {
            return size;
        }

        void setSize(long size) {
            this.size = size;
        }

        int getPartSize() {
            return partSize;
        }

        void setPartSize(int partSize) {
            this.partSize = partSize;
        }

        int getPartCount() {
            return partCount;
        }

        void setPartCount(int partCount) {
            this.partCount = partCount;
        }

        String getBizKey() {
            return bizKey;
        }

        void setBizKey(String bizKey) {
            this.bizKey = bizKey;
        }

        String getSha256() {
            return sha256;
        }

        void setSha256(String sha256) {
            this.sha256 = sha256;
        }

        Map<Integer, FakePart> getParts() {
            return parts;
        }
    }

    private static final class FakePart {

        private final long size;

        private final String etag;

        FakePart(long size, String etag) {
            this.size = size;
            this.etag = etag;
        }

        long getSize() {
            return size;
        }

        String getEtag() {
            return etag;
        }
    }

    private static final class StreamResult {

        private final long size;

        private final String etag;

        private final byte[] content;

        StreamResult(long size, String etag, byte[] content) {
            this.size = size;
            this.etag = etag;
            this.content = content;
        }
    }

    private static final class CachedResponse {

        private final String fingerprint;

        private final FakeResponse response;

        CachedResponse(String fingerprint, FakeResponse response) {
            this.fingerprint = fingerprint;
            this.response = response;
        }

        String getFingerprint() {
            return fingerprint;
        }

        FakeResponse getResponse() {
            return response;
        }
    }

    private static final class FakeResponse {

        private final int status;

        private final Object body;

        FakeResponse(int status, Object body) {
            this.status = status;
            this.body = body;
        }

        int getStatus() {
            return status;
        }
    }

    private static final class ServerThreadFactory implements ThreadFactory {

        private final AtomicInteger sequence = new AtomicInteger(1);

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "fake-platform-" + sequence.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        }
    }
}
