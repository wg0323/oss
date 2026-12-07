package com.osplatform.platform.framework.security;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * nonce 去重：同应用同 nonce 10 分钟内只允许出现一次。
 *
 * @author os-platform
 */
@Service
@RequiredArgsConstructor
public class NonceService {

    private static final String KEY_PREFIX = "os:nonce:";

    private static final Duration TTL = Duration.ofSeconds(600);

    private final StringRedisTemplate redisTemplate;

    public boolean register(String appKey, String nonce) {
        Boolean first = redisTemplate.opsForValue().setIfAbsent(KEY_PREFIX + appKey + ":" + nonce, "1", TTL);
        return Boolean.TRUE.equals(first);
    }
}
