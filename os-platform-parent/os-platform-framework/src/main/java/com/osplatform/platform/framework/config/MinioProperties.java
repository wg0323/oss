package com.osplatform.platform.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MinIO 连接参数：internal 供服务端调用，public 只用于签发预签名 URL。
 *
 * @author os-platform
 */
@Data
@ConfigurationProperties(prefix = "minio")
public class MinioProperties {

    /**
     * 服务端调用地址（内网，含 scheme）。
     */
    private String internalEndpoint;

    /**
     * 预签名签发地址，必须等于业务实际访问地址（公网反代，含 scheme）。
     */
    private String publicEndpoint;

    private String accessKey;

    private String secretKey;

    /**
     * 区域：显式配置后预签名不再调用 GetBucketLocation，避免签发时访问 public endpoint。
     */
    private String region = "us-east-1";

    private String bucket = "os-platform";

    /**
     * 公开桶：visible=public 的对象存放于此，整桶开放匿名只读。
     */
    private String publicBucket = "os-platform-public";

    /**
     * 公开桶对外访问基础地址（不含结尾斜杠）。
     *
     * <p>生产指向反代到公开桶根路径的独立域名（如 https://cdn.example.com），
     * 本地可直接用 MinIO 地址加桶名。公开对象 URL 由该前缀拼接对象键得到。</p>
     */
    private String publicUrl = "http://127.0.0.1:9000/os-platform-public";

    private boolean sseEnabled;
}
