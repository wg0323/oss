package com.osplatform.platform.framework.config;

import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;
import org.redisson.spring.starter.RedissonAutoConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redis 配置修补：spring.data.redis.password 被占位符解析为空串时，Redisson 仍会发送 AUTH，
 * 无密码 Redis 直接拒绝连接；这里把空密码还原为「未配置」。
 *
 * @author os-platform
 */
@Configuration
public class RedisConfig {

    @Bean
    public RedissonAutoConfigurationCustomizer blankPasswordCustomizer() {
        return config -> {
            if (!config.isSingleConfig()) {
                return;
            }
            SingleServerConfig single = config.useSingleServer();
            String password = single.getPassword();
            if (password != null && password.isEmpty()) {
                single.setPassword(null);
            }
        };
    }
}
