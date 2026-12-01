package com.osplatform.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.RandomAccessFile;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * 1GiB 分片上传：128 个 8MiB 分片，数据面全部走伪平台。
 *
 * @author os-platform
 */
class LargeFileUploadTest extends AbstractOsClientTest {

    private static final long GIB = 1024L * 1024 * 1024;

    private static final int PART_SIZE = 8 * 1024 * 1024;

    @Test
    @Timeout(300)
    void oneGibMultipartUploadSucceeds() throws Exception {
        server.setInstantEnabled(false);
        Path file = tempDir.resolve("one-gib.bin");
        RandomAccessFile randomAccessFile = new RandomAccessFile(file.toFile(), "rw");
        try {
            randomAccessFile.setLength(GIB);
        } finally {
            randomAccessFile.close();
        }

        UploadResult result = client.upload(file, UploadOptions.builder().concurrency(4).build());

        assertEquals(GIB, result.getSize());
        assertFalse(result.isInstant());
        assertEquals("AVAILABLE", client.getFile(result.getFileId()).getStatus());
        assertEquals(GIB, server.totalPutBytes());
        int partCount = (int) (GIB / PART_SIZE);
        assertEquals(1, server.partPutCount(partCount));
        assertEquals(1, server.partPutCount(1));
    }
}
