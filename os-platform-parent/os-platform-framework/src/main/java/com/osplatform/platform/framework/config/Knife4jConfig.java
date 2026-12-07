package com.osplatform.platform.framework.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Knife4j / OpenAPI3 分组：OpenAPI 与管理端接口分开。
 *
 * @author os-platform
 */
@Configuration
public class Knife4jConfig {

    @Bean
    public OpenAPI osPlatformOpenApi() {
        return new OpenAPI().info(new Info()
                .title("对象存储平台 API")
                .version("1.0.0")
                .description("OpenAPI 走 HMAC 鉴权，管理端走会话 + CSRF"));
    }

    @Bean
    public GroupedOpenApi openApiGroup() {
        return GroupedOpenApi.builder()
                .group("openapi")
                .pathsToMatch("/openapi/**")
                .build();
    }

    @Bean
    public GroupedOpenApi adminGroup() {
        return GroupedOpenApi.builder()
                .group("admin")
                .pathsToMatch("/admin/**")
                .build();
    }
}
