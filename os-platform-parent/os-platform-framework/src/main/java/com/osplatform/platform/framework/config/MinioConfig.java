package com.osplatform.platform.framework.config;

import io.minio.MinioAsyncClient;
import io.minio.MinioClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MinIO 客户端：internal 用于服务端调用，presign 仅用于签发预签名 URL。
 *
 * <p>预签名使用同步客户端（本地签名、包含 Content-Type）；分片上传使用异步客户端。</p>
 *
 * @author os-platform
 */
@Configuration
public class MinioConfig {

    @Bean
    public MinioClient internalMinioClient(MinioProperties properties) {
        return buildClient(properties.getInternalEndpoint(), properties);
    }

    @Bean
    public MinioAsyncClient internalMinioAsyncClient(MinioProperties properties) {
        return buildAsyncClient(properties.getInternalEndpoint(), properties);
    }

    @Bean
    public MinioClient presignMinioClient(MinioProperties properties) {
        return buildClient(properties.getPublicEndpoint(), properties);
    }

    private MinioClient buildClient(String endpoint, MinioProperties properties) {
        return MinioClient.builder()
                .endpoint(endpoint)
                .region(properties.getRegion())
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .build();
    }

    private MinioAsyncClient buildAsyncClient(String endpoint, MinioProperties properties) {
        return MinioAsyncClient.builder()
                .endpoint(endpoint)
                .region(properties.getRegion())
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .build();
    }
}
