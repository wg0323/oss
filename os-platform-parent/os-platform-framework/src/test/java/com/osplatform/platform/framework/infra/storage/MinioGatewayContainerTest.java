package com.osplatform.platform.framework.infra.storage;

import com.osplatform.platform.framework.config.MinioProperties;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioAsyncClient;
import io.minio.MinioClient;
import io.minio.messages.Part;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * MinIO 容器集成测试：分片创建、预签名分片上传、ListParts 分页、Complete 与 HEAD 核对。
 *
 * <p>本机无 Docker 时跳过（计划中的降级口径）。</p>
 *
 * @author os-platform
 */
@Testcontainers(disabledWithoutDocker = true)
class MinioGatewayContainerTest {

    private static final String BUCKET = "os-platform-test";

    private static final String ACCESS_KEY = "osadmin";

    private static final String SECRET_KEY = "osadmin123";

    private static final int PART_SIZE = 5 * 1024 * 1024;

    @Container
    static final GenericContainer<?> MINIO = new GenericContainer<>(DockerImageName.parse("quay.io/minio/minio:latest"))
            .withEnv("MINIO_ROOT_USER", ACCESS_KEY)
            .withEnv("MINIO_ROOT_PASSWORD", SECRET_KEY)
            .withCommand("server", "/data")
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/live").forPort(9000).withStartupTimeout(Duration.ofMinutes(3)));

    @Test
    void multipartUploadWithPagedListParts() throws Exception {
        MinioClient client = minioClient();
        ensureBucket(client);
        MinioGateway gateway = new MinioGateway(client, asyncClient(), client, properties());

        String objectKey = "1728/0a/part-test.bin";
        String uploadId = gateway.createMultipart(BUCKET, objectKey, "application/octet-stream");
        assertThat(uploadId).isNotBlank();

        byte[] payload = new byte[PART_SIZE];
        Arrays.fill(payload, (byte) 7);
        HttpClient httpClient = HttpClient.newHttpClient();
        for (int partNumber = 1; partNumber <= 3; partNumber++) {
            HttpResponse<Void> response = uploadPart(httpClient, gateway, objectKey, uploadId, partNumber, payload);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("ETag")).isPresent();
        }

        List<Part> listed = gateway.listPartsAll(BUCKET, objectKey, uploadId, 2);
        assertThat(listed).hasSize(3);
        assertThat(listed.get(0).partSize()).isEqualTo(PART_SIZE);

        gateway.completeMultipart(BUCKET, objectKey, uploadId, listed);
        assertThat(gateway.stat(BUCKET, objectKey).size()).isEqualTo(3L * PART_SIZE);
        assertThat(gateway.listIncompleteUploadsAll(BUCKET, "1728/")).isEmpty();
    }

    @Test
    void presignedGetAppliesResponseContentDisposition() throws Exception {
        MinioClient client = minioClient();
        ensureBucket(client);
        MinioGateway gateway = new MinioGateway(client, asyncClient(), client, properties());
        String objectKey = "1728/0a/download-test.bin";
        HttpClient httpClient = HttpClient.newHttpClient();
        assertThat(putObject(httpClient, gateway, objectKey)).isEqualTo(200);

        String disposition = "attachment; filename*=UTF-8''%E5%8F%91%E7%A5%A8.pdf";
        HttpResponse<byte[]> response = httpClient.send(
                HttpRequest.newBuilder(URI.create(gateway.presignGet(BUCKET, objectKey, disposition, 600))).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Disposition")).hasValue(disposition);
        assertThat(response.body()).containsExactly(1, 2, 3);
    }

    private int putObject(HttpClient httpClient, MinioGateway gateway, String objectKey) throws Exception {
        String url = gateway.presignPut(BUCKET, objectKey, "application/octet-stream", 600);
        HttpResponse<Void> response = httpClient.send(HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/octet-stream")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(new byte[]{1, 2, 3}))
                .build(), HttpResponse.BodyHandlers.discarding());
        return response.statusCode();
    }

    private MinioClient minioClient() {
        return MinioClient.builder()
                .endpoint(endpoint())
                .region("us-east-1")
                .credentials(ACCESS_KEY, SECRET_KEY)
                .build();
    }

    private MinioAsyncClient asyncClient() {
        return MinioAsyncClient.builder()
                .endpoint(endpoint())
                .region("us-east-1")
                .credentials(ACCESS_KEY, SECRET_KEY)
                .build();
    }

    private MinioProperties properties() {
        MinioProperties properties = new MinioProperties();
        properties.setBucket(BUCKET);
        properties.setAccessKey(ACCESS_KEY);
        properties.setSecretKey(SECRET_KEY);
        return properties;
    }

    private void ensureBucket(MinioClient client) throws Exception {
        if (!client.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build())) {
            client.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
        }
    }

    private HttpResponse<Void> uploadPart(HttpClient httpClient, MinioGateway gateway, String objectKey,
                                          String uploadId, int partNumber, byte[] payload) throws Exception {
        String url = gateway.presignPart(BUCKET, objectKey, uploadId, partNumber, 600);
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/octet-stream")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(payload))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.discarding());
    }

    private String endpoint() {
        return "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000);
    }
}
