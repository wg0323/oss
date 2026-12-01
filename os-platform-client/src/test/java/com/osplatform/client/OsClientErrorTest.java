package com.osplatform.client;

import com.osplatform.client.exception.OsClientException;
import com.osplatform.client.support.FakePlatformServer;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 签名失败、时钟偏差、40903 重试与幂等键复用的错误路径。
 *
 * @author os-platform
 */
class OsClientErrorTest extends AbstractOsClientTest {

    @Test
    void wrongSecretMapsToInvalidSignature() {
        OsClient badClient = newClient("wrong-secret");
        try {
            OsClientException error = assertThrows(OsClientException.class, badClient::getAppConfig);
            assertEquals(40001, error.getCode());
            assertEquals(400, error.getHttpStatus());
        } finally {
            badClient.close();
        }
    }

    @Test
    void timestampExpiredSuggestsNtp() {
        server.expireTimestampOnce();

        OsClientException error = assertThrows(OsClientException.class, client::getAppConfig);

        assertEquals(40002, error.getCode());
        assertTrue(error.getMessage().contains("NTP"));
    }

    @Test
    void processingResponseIsRetriedWithSameKey() throws Exception {
        server.processConfirmOnce();
        Path file = writeFile("processing.bin", patternBytes(96 * 1024, 71));

        UploadResult result = client.upload(file, UploadOptions.builder().build());

        assertEquals("AVAILABLE", client.getFile(result.getFileId()).getStatus());
        List<FakePlatformServer.RecordedRequest> confirms = server.requestsOf("/confirm");
        assertEquals(2, confirms.size());
        assertEquals(confirms.get(0).header("Idempotency-Key"), confirms.get(1).header("Idempotency-Key"));
        assertNotEquals(confirms.get(0).header("X-Nonce"), confirms.get(1).header("X-Nonce"));
    }
}
