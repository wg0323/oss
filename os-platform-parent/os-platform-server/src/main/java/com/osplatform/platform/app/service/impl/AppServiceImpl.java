package com.osplatform.platform.app.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.osplatform.platform.app.converter.AppConverter;
import com.osplatform.platform.app.dto.AppCreateDTO;
import com.osplatform.platform.app.dto.AppUpdateDTO;
import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.mapper.AppMapper;
import com.osplatform.platform.app.service.AppService;
import com.osplatform.platform.app.vo.AppConfigVO;
import com.osplatform.platform.app.vo.AppSecretVO;
import com.osplatform.platform.app.vo.AppVO;
import com.osplatform.platform.audit.constant.AuditAction;
import com.osplatform.platform.audit.service.AuditService;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.common.constant.CacheKeys;
import com.osplatform.platform.framework.infra.crypto.AesGcmCipher;
import com.osplatform.platform.quota.entity.OsQuotaUsage;
import com.osplatform.platform.quota.service.QuotaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 应用（租户）Service 实现：密钥加密落库、配额行初始化、凭据缓存失效与审计。
 *
 * @author os-platform
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppServiceImpl extends ServiceImpl<AppMapper, OsApp> implements AppService {

    private static final long MAX_FILE_SIZE_LIMIT_BYTES = 5L * 1024 * 1024 * 1024 * 1024;

    private static final int DEFAULT_PAGE_SIZE = 20;

    private static final int MAX_PAGE_SIZE = 100;

    private static final int MAX_MIME_TYPE_LENGTH = 128;

    private static final int APP_KEY_RANDOM_BYTES = 12;

    private static final int APP_SECRET_RANDOM_BYTES = 16;

    private static final String APP_KEY_PREFIX = "ak_";

    private static final String APP_SECRET_PREFIX = "sk_";

    private static final int STATUS_ENABLED = 1;

    private static final int STATUS_DISABLED = 0;

    private static final Pattern MIME_TYPE_PATTERN = Pattern.compile(
            "^(\\*|[a-z0-9][a-z0-9!#$&^_.+-]{0,126})/(\\*|[a-z0-9][a-z0-9!#$&^_.+-]{0,126})$",
            Pattern.CASE_INSENSITIVE);

    private static final String WILDCARD_ALL = "*/*";

    private static final String WILDCARD_SUFFIX = "/*";

    private final QuotaService quotaService;

    private final AuditService auditService;

    private final AesGcmCipher cipher;

    private final StringRedisTemplate redisTemplate;

    private final ObjectMapper objectMapper;

    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public PageResult<AppVO> pageApps(String appNamePrefix, Integer status, int pageNo, int pageSize) {
        int safePageNo = Math.max(pageNo, 1);
        int safePageSize = pageSize < 1 ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);
        String prefix = appNamePrefix == null ? null : appNamePrefix.trim();
        LambdaQueryWrapper<OsApp> query = Wrappers.<OsApp>lambdaQuery()
                .likeRight(StringUtils.hasText(prefix), OsApp::getAppName, prefix)
                .eq(status != null, OsApp::getStatus, status)
                .orderByDesc(OsApp::getCreateTime);
        Page<OsApp> page = page(new Page<>(safePageNo, safePageSize), query);
        List<AppVO> list = page.getRecords().stream()
                .map(app -> AppConverter.toVO(app, parseAllowedTypes(app.getAllowedTypes())))
                .collect(Collectors.toList());
        return PageResult.of(list, page.getTotal(), safePageNo, safePageSize);
    }

    @Override
    public AppVO getApp(Long id) {
        OsApp app = requireApp(id);
        return AppConverter.toVO(app, parseAllowedTypes(app.getAllowedTypes()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppSecretVO createApp(AppCreateDTO dto) {
        List<String> allowedTypes = normalizeAllowedTypes(dto.getAllowedTypes());
        validateSizeRules(dto.getMaxFileSize(), dto.getMultipartThreshold());
        String appKey = generateAppKey();
        String appSecret = generateAppSecret();
        OsApp app = AppConverter.toEntity(dto, appKey, cipher.encrypt(appSecret), writeAllowedTypes(allowedTypes));
        save(app);
        quotaService.initQuota(app.getId());
        auditService.recordAdminAction(app.getId(), AuditAction.ADMIN_APP_CREATE);
        log.info("应用已创建 appId={} appKey={}", app.getId(), appKey);
        return AppConverter.toSecretVO(app.getId(), appKey, appSecret);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppVO updateApp(Long id, AppUpdateDTO dto) {
        OsApp existing = requireApp(id);
        List<String> allowedTypes = normalizeAllowedTypes(dto.getAllowedTypes());
        validateSizeRules(dto.getMaxFileSize(), dto.getMultipartThreshold());
        validateQuotaReduction(existing.getId(), dto.getQuotaBytes(), dto.getQuotaFiles());
        updateById(AppConverter.toUpdateEntity(id, dto, writeAllowedTypes(allowedTypes)));
        evictCredentialCache(existing.getAppKey());
        auditService.recordAdminAction(id, AuditAction.ADMIN_APP_UPDATE);
        log.info("应用已更新 appId={}", id);
        return AppConverter.toVO(requireApp(id), allowedTypes);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, boolean enabled) {
        OsApp existing = requireApp(id);
        int targetStatus = enabled ? STATUS_ENABLED : STATUS_DISABLED;
        if (Integer.valueOf(targetStatus).equals(existing.getStatus())) {
            return;
        }
        OsApp update = new OsApp();
        update.setId(id);
        update.setStatus(targetStatus);
        updateById(update);
        evictCredentialCache(existing.getAppKey());
        auditService.recordAdminAction(id, AuditAction.ADMIN_APP_UPDATE);
        log.info("应用状态已变更 appId={} status={}", id, targetStatus);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppSecretVO resetSecret(Long id) {
        OsApp existing = requireApp(id);
        String appSecret = generateAppSecret();
        OsApp update = new OsApp();
        update.setId(id);
        update.setAppSecretEnc(cipher.encrypt(appSecret));
        updateById(update);
        evictCredentialCache(existing.getAppKey());
        auditService.recordAdminAction(id, AuditAction.ADMIN_SECRET_RESET);
        log.info("应用密钥已重置 appId={}", id);
        return AppConverter.toSecretVO(id, existing.getAppKey(), appSecret);
    }

    @Override
    public AppConfigVO getOpenApiConfig(Long appId) {
        OsApp app = requireApp(appId);
        return AppConverter.toConfigVO(app, parseAllowedTypes(app.getAllowedTypes()));
    }

    @Override
    public boolean isContentTypeAllowed(Long appId, String contentType) {
        OsApp app = requireApp(appId);
        String target = baseType(contentType).toLowerCase(Locale.ROOT);
        for (String allowed : parseAllowedTypes(app.getAllowedTypes())) {
            if (WILDCARD_ALL.equals(allowed)) {
                return true;
            }
            if (allowed.endsWith(WILDCARD_SUFFIX)) {
                String prefix = allowed.substring(0, allowed.length() - WILDCARD_SUFFIX.length() + 1);
                if (target.startsWith(prefix)) {
                    return true;
                }
            } else if (allowed.equals(target)) {
                return true;
            }
        }
        return false;
    }

    private String baseType(String contentType) {
        int index = contentType.indexOf(';');
        return (index < 0 ? contentType : contentType.substring(0, index)).trim();
    }

    private OsApp requireApp(Long id) {
        OsApp app = getById(id);
        if (app == null) {
            throw new BizException(ErrorCode.APP_NOT_FOUND);
        }
        return app;
    }

    private void validateSizeRules(Long maxFileSize, Integer multipartThreshold) {
        if (maxFileSize > MAX_FILE_SIZE_LIMIT_BYTES) {
            throw new BizException(ErrorCode.PARAM_INVALID, "单文件上限不能超过 5TiB");
        }
        if (multipartThreshold > maxFileSize) {
            throw new BizException(ErrorCode.PARAM_INVALID, "普通上传阈值不能大于单文件上限");
        }
    }

    private void validateQuotaReduction(Long appId, Long quotaBytes, Long quotaFiles) {
        OsQuotaUsage usage = quotaService.getByAppId(appId);
        if (usage == null) {
            return;
        }
        long occupiedBytes = usage.getUsedBytes() + usage.getReservedBytes();
        long occupiedFiles = usage.getUsedFiles() + usage.getReservedFiles();
        if (quotaBytes < occupiedBytes) {
            throw new BizException(ErrorCode.PARAM_INVALID, "容量配额不能低于已用与预占之和");
        }
        if (quotaFiles < occupiedFiles) {
            throw new BizException(ErrorCode.PARAM_INVALID, "文件数配额不能低于已用与预占之和");
        }
    }

    private List<String> normalizeAllowedTypes(List<String> allowedTypes) {
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String raw : allowedTypes) {
            String type = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
            if (type.isEmpty() || type.length() > MAX_MIME_TYPE_LENGTH || !MIME_TYPE_PATTERN.matcher(type).matches()) {
                throw new BizException(ErrorCode.PARAM_INVALID, "非法 MIME 类型：" + raw);
            }
            normalized.add(type);
        }
        if (normalized.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "MIME 白名单不能为空");
        }
        return new ArrayList<>(normalized);
    }

    private String writeAllowedTypes(List<String> allowedTypes) {
        try {
            return objectMapper.writeValueAsString(allowedTypes);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("MIME 白名单序列化失败", ex);
        }
    }

    private List<String> parseAllowedTypes(String allowedTypesJson) {
        if (allowedTypesJson == null || allowedTypesJson.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(allowedTypesJson, new TypeReference<List<String>>() {
            });
        } catch (JsonProcessingException ex) {
            log.warn("MIME 白名单解析失败，按空列表处理", ex);
            return new ArrayList<>();
        }
    }

    private String generateAppKey() {
        return APP_KEY_PREFIX + randomHex(APP_KEY_RANDOM_BYTES);
    }

    private String generateAppSecret() {
        return APP_SECRET_PREFIX + randomHex(APP_SECRET_RANDOM_BYTES);
    }

    private String randomHex(int byteLength) {
        byte[] bytes = new byte[byteLength];
        secureRandom.nextBytes(bytes);
        StringBuilder hex = new StringBuilder(byteLength * 2);
        for (byte value : bytes) {
            hex.append(Character.forDigit((value >> 4) & 0xF, 16))
                    .append(Character.forDigit(value & 0xF, 16));
        }
        return hex.toString();
    }

    private void evictCredentialCache(String appKey) {
        try {
            redisTemplate.delete(CacheKeys.APP_CREDENTIAL_PREFIX + appKey);
        } catch (RuntimeException ex) {
            log.warn("应用凭据缓存失效失败 appKey={}", appKey, ex);
        }
    }
}
