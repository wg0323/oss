package com.osplatform.platform.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 平台业务参数，绑定 application.yml 的 os.* 配置。
 *
 * @author os-platform
 */
@Data
@ConfigurationProperties(prefix = "os")
public class OsProperties {

    /**
     * AES-GCM 主密钥（Base64 32 字节），用于 appSecret 加解密。
     */
    private String masterKey;

    private Presign presign = new Presign();

    private Upload upload = new Upload();

    private Recycle recycle = new Recycle();

    private Audit audit = new Audit();

    private Multipart multipart = new Multipart();

    @Data
    public static class Presign {

        private long putTtlSeconds = 600L;

        private long partTtlSeconds = 3600L;

        private long getTtlSeconds = 300L;
    }

    @Data
    public static class Upload {

        private long sessionIdleHours = 24L;
    }

    @Data
    public static class Recycle {

        private long retentionDays = 7L;
    }

    @Data
    public static class Audit {

        private long retentionDays = 180L;
    }

    @Data
    public static class Multipart {

        private int thresholdDefault = 8388608;
    }
}
