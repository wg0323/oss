package com.osplatform.example.config;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 示例服务端配置：appSecret 仅保存在服务端，禁止下发浏览器。
 *
 * @author os-platform
 */
@Getter
@Setter
@ToString
@Validated
@ConfigurationProperties(prefix = "os.example")
public class ExampleProperties {

    @NotBlank(message = "示例平台地址不能为空")
    private String platformEndpoint;

    @NotBlank(message = "示例 appKey 不能为空")
    private String appKey;

    @ToString.Exclude
    @NotBlank(message = "示例 appSecret 不能为空")
    private String appSecret;
}
