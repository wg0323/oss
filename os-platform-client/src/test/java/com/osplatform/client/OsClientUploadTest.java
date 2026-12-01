package com.osplatform.client;

import com.osplatform.client.exception.OsClientException;
import com.osplatform.client.model.FileMeta;
import com.osplatform.client.support.FakePlatformServer;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 普通上传、秒传、进度、阈值选路与错误映射。
 *
 * @author os-platform
 */
class OsClientUploadTest extends AbstractOsClientTest {

    @Test
    void simpleUploadSendsSignedHeadersAndConfirms() throws Exception {
        byte[] content = patternBytes(512 * 1024, 7);
        Path file = writeFile("small.bin", content);
        AtomicLong lastTransferred = new AtomicLong(-1L);
        UploadOptions options = UploadOptions.builder()
                .contentType("application/octet-stream")
                .progressListener((transferred, total) -> {
                    assertEquals(content.length, total);
                    lastTransferred.set(transferred);
                })
                .build();

        UploadResult result = client.upload(file, options);

        assertNotNull(result.getFileId());
        assertFalse(result.isInstant());
        assertEquals(content.length, result.getSize());
        assertEquals(content.length, lastTransferred.get());
        FileMeta meta = client.getFile(result.getFileId());
        assertEquals("AVAILABLE", meta.getStatus());
        assertEquals(sha256Hex(content), meta.getSha256());
        assertEquals("application/octet-stream", server.lastPutContentType());

        List<FakePlatformServer.RecordedRequest> presign = server.requestsOf("/presign-upload");
        assertEquals(1, presign.size());
        assertTrue(presign.get(0).header("Idempotency-Key").matches("^[A-Za-z0-9_-]{8,128}$"));
        assertTrue(presign.get(0).header("Content-Digest").matches("^sha-256=:[A-Za-z0-9+/]{43}=:$"));
        assertEquals(FakePlatformServer.APP_KEY, presign.get(0).header("X-App-Key"));
    }

    @Test
    void instantUploadSkipsDataPlane() throws Exception {
        byte[] content = patternBytes(256 * 1024, 11);
        Path first = writeFile("first.bin", content);
        Path second = writeFile("second.bin", content);

        UploadResult firstResult = client.upload(first, UploadOptions.builder().build());
        long putBytesAfterFirst = server.totalPutBytes();
        UploadResult secondResult = client.upload(second, UploadOptions.builder().build());

        assertFalse(firstResult.isInstant());
        assertTrue(secondResult.isInstant());
        assertEquals(putBytesAfterFirst, server.totalPutBytes());
        assertNotEquals(firstResult.getFileId(), secondResult.getFileId());
    }

    @Test
    void staleThresholdRefreshesAppConfig() throws Exception {
        client.getAppConfig();
        server.setThreshold(1024L * 1024);
        byte[] content = patternBytes(2 * 1024 * 1024, 3);
        Path file = writeFile("grow.bin", content);

        UploadResult result = client.upload(file, UploadOptions.builder().build());

        assertEquals("AVAILABLE", client.getFile(result.getFileId()).getStatus());
        assertEquals(1, server.requestsOf("/presign-upload").size());
        assertEquals(1, server.requestsOf("/multipart/init").size());
    }

    @Test
    void serverErrorRetriesWithSameKeyAndFreshNonce() throws Exception {
        server.failPresignUpload(1, 50000);
        Path file = writeFile("retry.bin", patternBytes(128 * 1024, 5));

        UploadResult result = client.upload(file, UploadOptions.builder().build());

        assertNotNull(result.getFileId());
        List<FakePlatformServer.RecordedRequest> calls = server.requestsOf("/presign-upload");
        assertEquals(2, calls.size());
        assertEquals(calls.get(0).header("Idempotency-Key"), calls.get(1).header("Idempotency-Key"));
        assertNotEquals(calls.get(0).header("X-Nonce"), calls.get(1).header("X-Nonce"));
    }

    @Test
    void exhaustedServerErrorMapsBusinessCode() throws Exception {
        server.failPresignUpload(3, 50000);
        Path file = writeFile("fail.bin", patternBytes(64 * 1024, 1));

        OsClientException error = assertThrows(OsClientException.class,
                () -> client.upload(file, UploadOptions.builder().build()));

        assertEquals(50000, error.getCode());
        assertEquals(500, error.getHttpStatus());
        assertEquals("req-test", error.getRequestId());
    }

    @Test
    void closedClientRejectsFurtherCalls() {
        client.close();
        assertThrows(IllegalStateException.class, () -> client.getAppConfig());
    }
}
