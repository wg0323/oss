package com.osplatform.client;

import com.osplatform.client.exception.OsClientException;
import com.osplatform.client.model.InitResult;
import com.osplatform.client.model.PartsView;
import com.osplatform.client.support.FakePlatformServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分片上传：并发、重试、URL 续签、续传、40905 补传与放弃。
 *
 * @author os-platform
 */
class OsClientMultipartTest extends AbstractOsClientTest {

    private static final int PART_SIZE = 1024 * 1024;

    private static final int FILE_SIZE = 1024 * 1024 + 512 * 1024;

    @BeforeEach
    void configureThreshold() {
        server.setThreshold(1024L * 1024);
        server.setPartSize(PART_SIZE);
    }

    @Test
    void multipartUploadRunsPartsConcurrently() throws Exception {
        server.setPartDelayMillis(50L);
        Path file = writeFile("concurrent.bin", patternBytes(FILE_SIZE, 13));

        UploadResult result = client.upload(file, UploadOptions.builder().concurrency(3).build());

        assertEquals("AVAILABLE", client.getFile(result.getFileId()).getStatus());
        assertEquals(1, server.partPutCount(1));
        assertEquals(1, server.partPutCount(2));
        assertTrue(server.maxConcurrentPuts() <= 3);
        assertTrue(server.maxConcurrentPuts() >= 2);
    }

    @Test
    void partRetrySucceedsWithinLimit() throws Exception {
        server.failPart(2, 2);
        Path file = writeFile("retry-part.bin", patternBytes(FILE_SIZE, 17));

        UploadResult result = client.upload(file, UploadOptions.builder()
                .concurrency(1).partRetryMax(3).build());

        assertEquals("AVAILABLE", client.getFile(result.getFileId()).getStatus());
        assertEquals(3, server.partPutCount(2));
        assertEquals(1, server.partPutCount(1));
    }

    @Test
    void expiredPartUrlIsRepresigned() throws Exception {
        server.setExpireFirstPartUrl(true);
        Path file = writeFile("expired-url.bin", patternBytes(FILE_SIZE, 19));

        UploadResult result = client.upload(file, UploadOptions.builder()
                .concurrency(1).partRetryMax(3).build());

        assertEquals("AVAILABLE", client.getFile(result.getFileId()).getStatus());
        int partOnePresigns = 0;
        for (Integer partNumber : server.presignedPartNumbers()) {
            if (partNumber.intValue() == 1) {
                partOnePresigns++;
            }
        }
        assertTrue(partOnePresigns >= 2);
    }

    @Test
    void retryExhaustionKeepsSessionForResume() throws Exception {
        server.failPart(2, 3);
        Path file = writeFile("exhausted.bin", patternBytes(FILE_SIZE, 23));

        OsClientException error = assertThrows(OsClientException.class,
                () -> client.upload(file, UploadOptions.builder()
                        .concurrency(1).partRetryMax(3).bizKey("bk-exhausted").build()));

        assertEquals(500, error.getHttpStatus());
        assertEquals(3, server.partPutCount(2));
        assertTrue(server.requestsOf("/abort").isEmpty());
        String fileId = server.fileByBizKey("bk-exhausted").getFileId();
        assertEquals("UPLOADING", server.file(fileId).getStatus());
    }

    @Test
    void resumeUploadsOnlyMissingParts() throws Exception {
        server.failPart(2, 3);
        Path file = writeFile("resume.bin", patternBytes(FILE_SIZE, 29));
        UploadOptions options = UploadOptions.builder()
                .concurrency(1).partRetryMax(3).bizKey("bk-resume").build();

        assertThrows(OsClientException.class, () -> client.upload(file, options));
        assertEquals(1, server.partPutCount(1));
        assertEquals(3, server.partPutCount(2));

        UploadResult result = client.upload(file, options);

        assertEquals("AVAILABLE", client.getFile(result.getFileId()).getStatus());
        assertEquals(1, server.partPutCount(1));
        assertEquals(4, server.partPutCount(2));
        assertTrue(listPartsWasCalled());
    }

    @Test
    void mismatchTriggersRetransmission() throws Exception {
        server.failCompleteWithMismatch(1);
        Path file = writeFile("mismatch.bin", patternBytes(FILE_SIZE, 31));

        UploadResult result = client.upload(file, UploadOptions.builder().concurrency(1).build());

        assertEquals("AVAILABLE", client.getFile(result.getFileId()).getStatus());
        assertEquals(2, server.partPutCount(1));
        assertEquals(1, server.partPutCount(2));
        assertEquals(2, server.requestsOf("/complete").size());
    }

    @Test
    void abortMarksSessionAborted() throws Exception {
        InitResult init = client.initMultipart(InitRequest.builder()
                .fileName("abort.bin")
                .size(Long.valueOf(FILE_SIZE))
                .contentType("application/octet-stream")
                .requestId("req-abort")
                .build());
        assertNotNull(init.getUploadId());
        PartsView before = client.listParts(init.getFileId());
        assertEquals(2, before.getMissing().size());

        client.abortMultipart(init.getFileId());

        assertEquals("ABORTED", server.file(init.getFileId()).getStatus());
    }

    private boolean listPartsWasCalled() {
        for (FakePlatformServer.RecordedRequest request : server.requests()) {
            if ("GET".equals(request.getMethod()) && request.getPath().endsWith("/parts")) {
                return true;
            }
        }
        return false;
    }
}
