package com.osplatform.platform.app.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.osplatform.platform.app.dto.AppCreateDTO;
import com.osplatform.platform.app.dto.AppUpdateDTO;
import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.mapper.AppMapper;
import com.osplatform.platform.app.vo.AppSecretVO;
import com.osplatform.platform.app.vo.AppVO;
import com.osplatform.platform.audit.constant.AuditAction;
import com.osplatform.platform.audit.service.AuditService;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.common.constant.CacheKeys;
import com.osplatform.platform.framework.infra.crypto.AesGcmCipher;
import com.osplatform.platform.quota.entity.OsQuotaUsage;
import com.osplatform.platform.quota.service.QuotaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 应用管理核心逻辑：密钥生成与一次性返回、配额行初始化、配额下限校验、缓存失效与审计。
 *
 * @author os-platform
 */
@SuppressWarnings({"unchecked", "rawtypes"})
class AppServiceImplTest {

    private static final long GIB = 1024L * 1024 * 1024;

    private AppMapper mapper;

    private QuotaService quotaService;

    private AuditService auditService;

    private AesGcmCipher cipher;

    private StringRedisTemplate redisTemplate;

    private AppServiceImpl appService;

    @BeforeEach
    void setUp() {
        mapper = mock(AppMapper.class);
        quotaService = mock(QuotaService.class);
        auditService = mock(AuditService.class);
        cipher = mock(AesGcmCipher.class);
        redisTemplate = mock(StringRedisTemplate.class);
        appService = new AppServiceImpl(quotaService, auditService, cipher, redisTemplate, new ObjectMapper());
        ReflectionTestUtils.setField(appService, "baseMapper", mapper);
    }

    @Test
    void createAppEncryptsSecretInitializesQuotaAndAudits() {
        when(mapper.insert(any(OsApp.class))).thenAnswer(invocation -> {
            OsApp inserted = invocation.getArgument(0);
            inserted.setId(100L);
            return 1;
        });
        when(cipher.encrypt(anyString())).thenReturn("v1:enc");

        AppSecretVO secretVO = appService.createApp(createDTO());

        ArgumentCaptor<OsApp> captor = ArgumentCaptor.forClass(OsApp.class);
        verify(mapper).insert(captor.capture());
        OsApp inserted = captor.getValue();
        assertThat(inserted.getAppKey()).startsWith("ak_").hasSize(27);
        assertThat(inserted.getAppSecretEnc()).isEqualTo("v1:enc");
        assertThat(inserted.getStatus()).isEqualTo(1);
        assertThat(inserted.getAllowedTypes()).isEqualTo("[\"image/*\",\"application/pdf\"]");
        assertThat(inserted.getIsInstantUploadEnabled()).isZero();
        assertThat(secretVO.getId()).isEqualTo(100L);
        assertThat(secretVO.getAppKey()).isEqualTo(inserted.getAppKey());
        assertThat(secretVO.getAppSecret()).startsWith("sk_").hasSize(35);
        verify(quotaService).initQuota(100L);
        verify(auditService).recordAdminAction(100L, AuditAction.ADMIN_APP_CREATE);
    }

    @Test
    void createAppRejectsIllegalMimeType() {
        AppCreateDTO dto = createDTO();
        dto.setAllowedTypes(List.of("image/*", "bad type"));

        assertThatThrownBy(() -> appService.createApp(dto))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("非法 MIME 类型");
        verifyNoInteractions(mapper);
        verifyNoInteractions(quotaService);
    }

    @Test
    void createAppRejectsMaxFileSizeAboveFiveTib() {
        AppCreateDTO dto = createDTO();
        dto.setMaxFileSize(5L * 1024 * 1024 * 1024 * 1024 + 1);

        assertThatThrownBy(() -> appService.createApp(dto))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("5TiB");
        verifyNoInteractions(mapper);
    }

    @Test
    void createAppRejectsThresholdAboveMaxFileSize() {
        AppCreateDTO dto = createDTO();
        dto.setMaxFileSize(4L * 1024 * 1024);

        assertThatThrownBy(() -> appService.createApp(dto))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("普通上传阈值");
        verifyNoInteractions(mapper);
    }

    @Test
    void getAppThrowsWhenAppMissing() {
        when(mapper.selectById(9L)).thenReturn(null);

        assertThatThrownBy(() -> appService.getApp(9L))
                .isInstanceOf(BizException.class)
                .hasMessage("应用不存在");
    }

    @Test
    void updateAppRejectsQuotaBelowOccupied() {
        OsApp existing = existingApp();
        when(mapper.selectById(1L)).thenReturn(existing);
        OsQuotaUsage usage = new OsQuotaUsage();
        usage.setUsedBytes(10 * GIB);
        usage.setUsedFiles(10L);
        usage.setReservedBytes(GIB);
        usage.setReservedFiles(1L);
        when(quotaService.getByAppId(1L)).thenReturn(usage);
        AppUpdateDTO dto = updateDTO();
        dto.setQuotaBytes(5 * GIB);

        assertThatThrownBy(() -> appService.updateApp(1L, dto))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("容量配额不能低于已用与预占之和");
        verify(mapper, never()).updateById(any(OsApp.class));
        verify(auditService, never()).recordAdminAction(any(), anyString());
    }

    @Test
    void updateAppEvictsCredentialCacheAndAudits() {
        OsApp existing = existingApp();
        OsApp updated = existingApp();
        updated.setAppName("新名称");
        updated.setQuotaBytes(200 * GIB);
        updated.setIsInstantUploadEnabled(1);
        when(mapper.selectById(1L)).thenReturn(existing, updated);
        OsQuotaUsage usage = new OsQuotaUsage();
        usage.setUsedBytes(0L);
        usage.setUsedFiles(0L);
        usage.setReservedBytes(0L);
        usage.setReservedFiles(0L);
        when(quotaService.getByAppId(1L)).thenReturn(usage);
        when(mapper.updateById(any(OsApp.class))).thenReturn(1);
        AppUpdateDTO dto = updateDTO();

        AppVO vo = appService.updateApp(1L, dto);

        ArgumentCaptor<OsApp> captor = ArgumentCaptor.forClass(OsApp.class);
        verify(mapper).updateById(captor.capture());
        assertThat(captor.getValue().getAllowedTypes()).isEqualTo("[\"image/*\"]");
        assertThat(captor.getValue().getIsInstantUploadEnabled()).isEqualTo(1);
        verify(redisTemplate).delete(CacheKeys.APP_CREDENTIAL_PREFIX + "ak_test");
        verify(auditService).recordAdminAction(1L, AuditAction.ADMIN_APP_UPDATE);
        assertThat(vo.getAppName()).isEqualTo("新名称");
        assertThat(vo.getInstantUploadEnabled()).isTrue();
    }

    @Test
    void disableAppUpdatesStatusEvictsCacheAndAudits() {
        when(mapper.selectById(1L)).thenReturn(existingApp());
        when(mapper.updateById(any(OsApp.class))).thenReturn(1);

        appService.changeStatus(1L, false);

        ArgumentCaptor<OsApp> captor = ArgumentCaptor.forClass(OsApp.class);
        verify(mapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isZero();
        verify(redisTemplate).delete(CacheKeys.APP_CREDENTIAL_PREFIX + "ak_test");
        verify(auditService).recordAdminAction(1L, AuditAction.ADMIN_APP_UPDATE);
    }

    @Test
    void disableAppSkipsWhenAlreadyDisabled() {
        OsApp disabled = existingApp();
        disabled.setStatus(0);
        when(mapper.selectById(1L)).thenReturn(disabled);

        appService.changeStatus(1L, false);

        verify(mapper, never()).updateById(any(OsApp.class));
        verify(redisTemplate, never()).delete(anyString());
        verify(auditService, never()).recordAdminAction(any(), anyString());
    }

    @Test
    void resetSecretStoresEncryptedValueAndReturnsPlaintextOnce() {
        when(mapper.selectById(1L)).thenReturn(existingApp());
        when(cipher.encrypt(anyString())).thenReturn("v1:new");
        when(mapper.updateById(any(OsApp.class))).thenReturn(1);

        AppSecretVO secretVO = appService.resetSecret(1L);

        ArgumentCaptor<OsApp> captor = ArgumentCaptor.forClass(OsApp.class);
        verify(mapper).updateById(captor.capture());
        assertThat(captor.getValue().getAppSecretEnc()).isEqualTo("v1:new");
        assertThat(captor.getValue().getId()).isEqualTo(1L);
        assertThat(secretVO.getAppKey()).isEqualTo("ak_test");
        assertThat(secretVO.getAppSecret()).startsWith("sk_").hasSize(35);
        verify(redisTemplate).delete(CacheKeys.APP_CREDENTIAL_PREFIX + "ak_test");
        verify(auditService).recordAdminAction(1L, AuditAction.ADMIN_SECRET_RESET);
    }

    @Test
    void pageAppsMapsEntityToVo() {
        OsApp app = existingApp();
        app.setIsInstantUploadEnabled(1);
        app.setAllowedTypes("[\"image/*\",\"video/mp4\"]");
        Page<OsApp> page = new Page<>(1, 20);
        page.setRecords(List.of(app));
        page.setTotal(1);
        when(mapper.selectPage(any(Page.class), any())).thenReturn(page);

        PageResult<AppVO> result = appService.pageApps("外", 1, 1, 20);

        assertThat(result.getTotal()).isEqualTo(1);
        AppVO vo = result.getList().get(0);
        assertThat(vo.getAppKey()).isEqualTo("ak_test");
        assertThat(vo.getInstantUploadEnabled()).isTrue();
        assertThat(vo.getAllowedTypes()).containsExactly("image/*", "video/mp4");
    }

    @Test
    void isContentTypeAllowedMatchesWildcardExactAndRejectsOthers() {
        when(mapper.selectById(1L)).thenReturn(existingAppWithTypes());

        assertThat(appService.isContentTypeAllowed(1L, "image/png")).isTrue();
        assertThat(appService.isContentTypeAllowed(1L, "application/pdf; charset=utf-8")).isTrue();
        assertThat(appService.isContentTypeAllowed(1L, "video/mp4")).isFalse();
    }

    @Test
    void getOpenApiConfigMapsThresholdAndTypes() {
        when(mapper.selectById(1L)).thenReturn(existingAppWithTypes());

        assertThat(appService.getOpenApiConfig(1L).getMultipartThreshold()).isEqualTo(8 * 1024 * 1024);
        assertThat(appService.getOpenApiConfig(1L).getInstantUploadEnabled()).isFalse();
        assertThat(appService.getOpenApiConfig(1L).getAllowedTypes()).containsExactly("image/*", "application/pdf");
    }

    private OsApp existingAppWithTypes() {
        OsApp app = existingApp();
        app.setAllowedTypes("[\"image/*\",\"application/pdf\"]");
        return app;
    }

    private OsApp existingApp() {
        OsApp app = new OsApp();
        app.setId(1L);
        app.setAppName("外卖业务中台");
        app.setAppKey("ak_test");
        app.setAppSecretEnc("v1:old");
        app.setStatus(1);
        app.setQuotaBytes(100 * GIB);
        app.setQuotaFiles(100000L);
        app.setMaxFileSize(100 * GIB);
        app.setMultipartThreshold((int) (8 * 1024 * 1024));
        app.setAllowedTypes("[\"image/*\"]");
        app.setIsInstantUploadEnabled(0);
        return app;
    }

    private AppCreateDTO createDTO() {
        AppCreateDTO dto = new AppCreateDTO();
        dto.setAppName("外卖业务中台");
        dto.setQuotaBytes(10 * GIB);
        dto.setQuotaFiles(100000L);
        dto.setMaxFileSize(100 * GIB);
        dto.setMultipartThreshold((int) (8 * 1024 * 1024));
        dto.setInstantUploadEnabled(false);
        dto.setAllowedTypes(List.of("image/*", "application/pdf"));
        dto.setRemark("测试应用");
        return dto;
    }

    private AppUpdateDTO updateDTO() {
        AppUpdateDTO dto = new AppUpdateDTO();
        dto.setAppName("外卖业务中台");
        dto.setQuotaBytes(200 * GIB);
        dto.setQuotaFiles(500000L);
        dto.setMaxFileSize(100 * GIB);
        dto.setMultipartThreshold((int) (8 * 1024 * 1024));
        dto.setInstantUploadEnabled(true);
        dto.setAllowedTypes(List.of("IMAGE/*"));
        dto.setRemark("更新");
        return dto;
    }
}
