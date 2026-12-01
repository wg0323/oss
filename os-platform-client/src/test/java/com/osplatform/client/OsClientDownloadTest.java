package com.osplatform.client;

import com.osplatform.client.model.DownloadUrl;
import com.osplatform.client.model.FileMeta;
import com.osplatform.client.model.PresignUpload;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 下载、Range 续传、verify、元数据、删除恢复、批量 URL 与低层方法。
 *
 * @author os-platform
 */
class OsClientDownloadTest extends AbstractOsClientTest {

    @Test
    void downloadWritesFileAndRemovesPartFile() throws Exception {
        byte[] content = patternBytes(200 * 1024, 41);
        UploadResult uploaded = uploadSmall("download.bin", content);
        Path target = tempDir.resolve("out.bin");

        client.download(uploaded.getFileId(), target, false);

        assertArrayEquals(content, Files.readAllBytes(target));
        assertFalse(Files.exists(tempDir.resolve("out.bin.part")));
    }

    @Test
    void resumeDownloadSendsRangeHeader() throws Exception {
        byte[] content = patternBytes(300 * 1024, 43);
        UploadResult uploaded = uploadSmall("resume-download.bin", content);
        Path target = tempDir.resolve("resume-out.bin");
        int half = content.length / 2;
        Files.write(tempDir.resolve("resume-out.bin.part"), Arrays.copyOfRange(content, 0, half));

        client.download(uploaded.getFileId(), target, true);

        assertArrayEquals(content, Files.readAllBytes(target));
        assertEquals("bytes=" + half + "-", server.lastRangeHeader());
    }

    @Test
    void downloadWithoutResumeOverwritesStalePartFile() throws Exception {
        byte[] content = patternBytes(120 * 1024, 47);
        UploadResult uploaded = uploadSmall("overwrite.bin", content);
        Path target = tempDir.resolve("overwrite-out.bin");
        Files.write(tempDir.resolve("overwrite-out.bin.part"), patternBytes(1024, 1));

        client.download(uploaded.getFileId(), target, false);

        assertArrayEquals(content, Files.readAllBytes(target));
    }

    @Test
    void verifyComparesStreamedSha256() throws Exception {
        byte[] content = patternBytes(160 * 1024, 53);
        UploadResult uploaded = uploadSmall("verify.bin", content);

        assertTrue(client.verify(uploaded.getFileId(), sha256Hex(content)));
        assertFalse(client.verify(uploaded.getFileId(), sha256Hex(patternBytes(160 * 1024, 54))));
        assertFalse(client.verify(uploaded.getFileId(), null));
    }

    @Test
    void verifyReturnsFalseWhenFileHasNoSha256() throws Exception {
        server.setInstantEnabled(false);
        byte[] content = patternBytes(64 * 1024, 59);
        Path file = writeFile("no-sha.bin", content);
        UploadResult result = client.upload(file, UploadOptions.builder().build());
        assertNull(client.getFile(result.getFileId()).getSha256());

        assertFalse(client.verify(result.getFileId(), sha256Hex(content)));
    }

    @Test
    void metadataDeleteRestoreAndBatchUrls() throws Exception {
        byte[] content = patternBytes(90 * 1024, 61);
        Path file = writeFile("lifecycle.bin", content);
        UploadResult uploaded = client.upload(file, UploadOptions.builder().bizKey("bk-life").build());
        String fileId = uploaded.getFileId();

        FileMeta meta = client.getFile(fileId);
        assertEquals("AVAILABLE", meta.getStatus());
        assertEquals(fileId, client.getByBizKey("bk-life").getFileId());

        client.delete(fileId);
        assertEquals("DELETED", client.getFile(fileId).getStatus());

        FileMeta restored = client.restore(fileId);
        assertEquals("AVAILABLE", restored.getStatus());

        List<DownloadUrl> urls = client.downloadUrls(Arrays.asList(fileId), 120, Disposition.ATTACHMENT);
        assertEquals(1, urls.size());
        assertEquals(fileId, urls.get(0).getFileId());
        assertNotNull(urls.get(0).getUrl());
    }

    @Test
    void lowLevelPresignAndConfirmFlow() throws Exception {
        byte[] content = patternBytes(70 * 1024, 67);
        PresignUpload presign = client.presignUpload(PresignRequest.builder()
                .fileName("low-level.bin")
                .size(Long.valueOf(content.length))
                .contentType("application/octet-stream")
                .build());
        assertNotNull(presign.getUploadUrl());

        putByUrl(presign.getUploadUrl(), presign.getHeaders(), content);

        FileMeta meta = client.confirm(presign.getFileId());
        assertEquals("AVAILABLE", meta.getStatus());
        assertEquals(content.length, meta.getSize().longValue());
    }

    private UploadResult uploadSmall(String name, byte[] content) throws Exception {
        Path file = writeFile(name, content);
        return client.upload(file, UploadOptions.builder().build());
    }

    private void putByUrl(String url, Map<String, String> headers, byte[] content) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("PUT");
        connection.setDoOutput(true);
        for (Map.Entry<String, String> header : headers.entrySet()) {
            connection.setRequestProperty(header.getKey(), header.getValue());
        }
        OutputStream output = connection.getOutputStream();
        try {
            output.write(content);
        } finally {
            output.close();
        }
        assertEquals(200, connection.getResponseCode());
        InputStream input = connection.getInputStream();
        input.close();
        connection.disconnect();
    }
}
