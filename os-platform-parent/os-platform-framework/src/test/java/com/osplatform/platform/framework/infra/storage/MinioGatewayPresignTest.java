package com.osplatform.platform.framework.infra.storage;

import com.osplatform.platform.framework.config.MinioProperties;
import io.minio.MinioAsyncClient;
import io.minio.MinioClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 预签名 URL 断言：无需 MinIO 服务，签名在本地完成。
 *
 * @author os-platform
 */
class MinioGatewayPresignTest {

    private static final String ENDPOINT = "http://127.0.0.1:9000";

    private static final String BUCKET = "os-platform";

    private MinioGateway gateway;

    @BeforeEach
    void setUp() {
        MinioProperties properties = new MinioProperties();
        properties.setBucket("os-platform");
        properties.setAccessKey("osadmin");
        properties.setSecretKey("osadmin123");
        MinioClient client = MinioClient.builder()
                .endpoint(ENDPOINT)
                .region("us-east-1")
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .build();
        MinioAsyncClient asyncClient = MinioAsyncClient.builder()
                .endpoint(ENDPOINT)
                .region("us-east-1")
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .build();
        gateway = new MinioGateway(client, asyncClient, client, properties);
    }

    @Test
    void presignPutBindsContentTypeAndExpiry() {
        String url = gateway.presignPut(BUCKET, "1728/0a/file.bin", "image/png", 600);

        assertThat(url).startsWith(ENDPOINT + "/os-platform/1728/0a/file.bin?");
        assertThat(url).contains("X-Amz-Signature");
        assertThat(url).contains("X-Amz-Expires=600");
        assertThat(url).contains("content-type");
    }

    @Test
    void presignPartCarriesUploadIdAndPartNumber() {
        String url = gateway.presignPart(BUCKET, "1728/0a/file.bin", "upload-abc", 3, 3600);

        assertThat(url).contains("uploadId=upload-abc");
        assertThat(url).contains("partNumber=3");
        assertThat(url).contains("X-Amz-Expires=3600");
    }

    @Test
    void presignGetCarriesContentDisposition() {
        String url = gateway.presignGet(BUCKET, "1728/0a/file.bin", "attachment; filename*=UTF-8''report.pdf", 300);

        assertThat(url).contains("response-content-disposition");
        assertThat(url).contains("X-Amz-Expires=300");
    }

    @Test
    void presignRejectsOutOfRangeExpiry() {
        assertThatThrownBy(() -> gateway.presignPut(BUCKET, "a/b.bin", "text/plain", 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> gateway.presignPut(BUCKET, "a/b.bin", "text/plain", 7 * 24 * 3600 + 1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
