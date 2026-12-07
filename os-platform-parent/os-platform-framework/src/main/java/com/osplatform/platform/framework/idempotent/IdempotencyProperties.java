package com.osplatform.platform.framework.idempotent;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 幂等参数：key 长度、两个 TTL、结果大小上限。
 *
 * @author os-platform
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "idempotent")
public class IdempotencyProperties {

    private int minKeyLength = 8;

    private int maxKeyLength = 128;

    private Duration inProgressTtl = Duration.ofSeconds(30);

    private Duration completedTtl = Duration.ofHours(24);

    private int maxResultBytes = 64 * 1024;
}
