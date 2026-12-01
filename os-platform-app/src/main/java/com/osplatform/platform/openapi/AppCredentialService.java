package com.osplatform.platform.openapi;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.service.AppService;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.common.constant.CacheKeys;
import com.osplatform.platform.infra.crypto.AesGcmCipher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 应用凭据加载：按 appKey 查询并解密，Redis 缓存 5 分钟。
 *
 * <p>应用更新/重置密钥时由管理端调用 {@link #evict(String)} 立即失效。</p>
 *
 * @author os-platform
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppCredentialService {

    private static final Duration TTL = Duration.ofMinutes(5);

    private final AppService appService;

    private final AesGcmCipher cipher;

    private final StringRedisTemplate redisTemplate;

    private final ObjectMapper objectMapper;

    public AppPrincipal load(String appKey) {
        String cacheKey = CacheKeys.APP_CREDENTIAL_PREFIX + appKey;
        String cached = readCache(cacheKey);
        if (cached != null) {
            try {
                CachedCredential credential = objectMapper.readValue(cached, CachedCredential.class);
                return new AppPrincipal(credential.appId(), appKey, credential.secret());
            } catch (Exception ex) {
                log.warn("应用凭据缓存解析失败，回退数据库 appKey={}", appKey);
            }
        }
        OsApp app = appService.lambdaQuery().eq(OsApp::getAppKey, appKey).one();
        if (app == null) {
            throw new BizException(ErrorCode.INVALID_SIGN);
        }
        if (!Integer.valueOf(1).equals(app.getStatus())) {
            throw new BizException(ErrorCode.APP_DISABLED);
        }
        String secret = cipher.decrypt(app.getAppSecretEnc());
        writeCache(cacheKey, app.getId(), secret);
        return new AppPrincipal(app.getId(), appKey, secret);
    }

    public void evict(String appKey) {
        try {
            redisTemplate.delete(CacheKeys.APP_CREDENTIAL_PREFIX + appKey);
        } catch (RuntimeException ex) {
            log.warn("应用凭据缓存失效失败 appKey={}", appKey, ex);
        }
    }

    private String readCache(String cacheKey) {
        try {
            return redisTemplate.opsForValue().get(cacheKey);
        } catch (RuntimeException ex) {
            log.warn("应用凭据缓存读取失败，回退数据库", ex);
            return null;
        }
    }

    private void writeCache(String cacheKey, Long appId, String secret) {
        try {
            String value = objectMapper.writeValueAsString(new CachedCredential(appId, secret));
            redisTemplate.opsForValue().set(cacheKey, value, TTL);
        } catch (Exception ex) {
            log.warn("应用凭据缓存写入失败 appKey={}", cacheKey, ex);
        }
    }

    private record CachedCredential(Long appId, String secret) {
    }
}
