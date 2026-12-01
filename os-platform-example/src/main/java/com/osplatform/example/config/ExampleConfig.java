package com.osplatform.example.config;

import com.osplatform.client.OsClient;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 示例服务端 Bean：OsClient 随上下文关闭释放连接与线程池。
 *
 * @author os-platform
 */
@Configuration
@RequiredArgsConstructor
public class ExampleConfig {

    private final ExampleProperties properties;

    @Bean(destroyMethod = "close")
    public OsClient osClient() {
        return OsClient.builder()
                .endpoint(properties.getPlatformEndpoint())
                .appKey(properties.getAppKey())
                .appSecret(properties.getAppSecret())
                .build();
    }
}
