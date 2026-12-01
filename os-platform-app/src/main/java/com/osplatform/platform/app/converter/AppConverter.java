package com.osplatform.platform.app.converter;

import com.osplatform.platform.app.dto.AppCreateDTO;
import com.osplatform.platform.app.dto.AppUpdateDTO;
import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.vo.AppConfigVO;
import com.osplatform.platform.app.vo.AppSecretVO;
import com.osplatform.platform.app.vo.AppVO;

import java.util.List;

/**
 * 应用 DTO/Entity/VO 转换，非等价映射（JSON 白名单、开关布尔与 tinyint）集中在此。
 *
 * @author os-platform
 */
public final class AppConverter {

    private static final int STATUS_ENABLED = 1;

    private static final int FLAG_ON = 1;

    private static final int FLAG_OFF = 0;

    private AppConverter() {
    }

    public static OsApp toEntity(AppCreateDTO dto, String appKey, String appSecretEnc, String allowedTypesJson) {
        OsApp app = new OsApp();
        app.setAppName(dto.getAppName().trim());
        app.setAppKey(appKey);
        app.setAppSecretEnc(appSecretEnc);
        app.setStatus(STATUS_ENABLED);
        app.setQuotaBytes(dto.getQuotaBytes());
        app.setQuotaFiles(dto.getQuotaFiles());
        app.setMaxFileSize(dto.getMaxFileSize());
        app.setAllowedTypes(allowedTypesJson);
        app.setMultipartThreshold(dto.getMultipartThreshold());
        app.setIsInstantUploadEnabled(Boolean.TRUE.equals(dto.getInstantUploadEnabled()) ? FLAG_ON : FLAG_OFF);
        app.setRemark(trimToNull(dto.getRemark()));
        return app;
    }

    public static OsApp toUpdateEntity(Long id, AppUpdateDTO dto, String allowedTypesJson) {
        OsApp app = new OsApp();
        app.setId(id);
        app.setAppName(dto.getAppName().trim());
        app.setQuotaBytes(dto.getQuotaBytes());
        app.setQuotaFiles(dto.getQuotaFiles());
        app.setMaxFileSize(dto.getMaxFileSize());
        app.setAllowedTypes(allowedTypesJson);
        app.setMultipartThreshold(dto.getMultipartThreshold());
        app.setIsInstantUploadEnabled(Boolean.TRUE.equals(dto.getInstantUploadEnabled()) ? FLAG_ON : FLAG_OFF);
        app.setRemark(trimToNull(dto.getRemark()));
        return app;
    }

    public static AppVO toVO(OsApp app, List<String> allowedTypes) {
        AppVO vo = new AppVO();
        vo.setId(app.getId());
        vo.setAppName(app.getAppName());
        vo.setAppKey(app.getAppKey());
        vo.setStatus(app.getStatus());
        vo.setQuotaBytes(app.getQuotaBytes());
        vo.setQuotaFiles(app.getQuotaFiles());
        vo.setMaxFileSize(app.getMaxFileSize());
        vo.setMultipartThreshold(app.getMultipartThreshold());
        vo.setInstantUploadEnabled(Integer.valueOf(FLAG_ON).equals(app.getIsInstantUploadEnabled()));
        vo.setAllowedTypes(allowedTypes);
        vo.setRemark(app.getRemark());
        vo.setCreateTime(app.getCreateTime());
        vo.setUpdateTime(app.getUpdateTime());
        return vo;
    }

    public static AppSecretVO toSecretVO(Long id, String appKey, String appSecret) {
        AppSecretVO vo = new AppSecretVO();
        vo.setId(id);
        vo.setAppKey(appKey);
        vo.setAppSecret(appSecret);
        return vo;
    }

    public static AppConfigVO toConfigVO(OsApp app, List<String> allowedTypes) {
        AppConfigVO vo = new AppConfigVO();
        vo.setMultipartThreshold(app.getMultipartThreshold());
        vo.setMaxFileSize(app.getMaxFileSize());
        vo.setInstantUploadEnabled(Integer.valueOf(FLAG_ON).equals(app.getIsInstantUploadEnabled()));
        vo.setAllowedTypes(allowedTypes);
        return vo;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
