package com.osplatform.platform.quota.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.quota.entity.OsQuotaUsage;
import com.osplatform.platform.quota.entity.QuotaLimitCheck;
import com.osplatform.platform.quota.mapper.QuotaMapper;
import com.osplatform.platform.quota.service.QuotaService;
import com.osplatform.platform.quota.vo.QuotaOverviewVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 配额 Service 实现：DB 为权威来源，所有变更走条件更新。
 *
 * @author os-platform
 */
@Slf4j
@Service
public class QuotaServiceImpl extends ServiceImpl<QuotaMapper, OsQuotaUsage> implements QuotaService {

    private static final long ZERO = 0L;

    @Override
    public void initQuota(Long appId) {
        OsQuotaUsage usage = new OsQuotaUsage();
        usage.setAppId(appId);
        usage.setUsedBytes(ZERO);
        usage.setUsedFiles(ZERO);
        usage.setReservedBytes(ZERO);
        usage.setReservedFiles(ZERO);
        save(usage);
    }

    @Override
    public OsQuotaUsage getByAppId(Long appId) {
        return lambdaQuery().eq(OsQuotaUsage::getAppId, appId).one();
    }

    @Override
    public void reserve(Long appId, long bytes, long files) {
        if (baseMapper.reserve(appId, bytes, files) == 1) {
            return;
        }
        throw limitExceeded(appId, bytes, files);
    }

    @Override
    public void occupyDirect(Long appId, long bytes, long files) {
        if (baseMapper.occupyDirect(appId, bytes, files) == 1) {
            return;
        }
        throw limitExceeded(appId, bytes, files);
    }

    @Override
    public void convertReserved(Long appId, long bytes, long files) {
        if (baseMapper.convertReserved(appId, bytes, files) != 1) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "配额预占转正失败，预占记录不足");
        }
    }

    @Override
    public void releaseReserved(Long appId, long bytes, long files) {
        if (baseMapper.releaseReserved(appId, bytes, files) != 1) {
            log.warn("配额预占释放未生效（预占不足或记录缺失） appId={} bytes={} files={}", appId, bytes, files);
        }
    }

    @Override
    public void releaseUsed(Long appId, long bytes, long files) {
        if (baseMapper.releaseUsed(appId, bytes, files) != 1) {
            log.warn("配额占用释放未生效（占用不足或记录缺失） appId={} bytes={} files={}", appId, bytes, files);
        }
    }

    @Override
    public void recalibrate(Long appId) {
        if (baseMapper.recalibrate(appId) != 1) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "配额记录缺失，无法校准");
        }
    }

    @Override
    public List<QuotaOverviewVO> overview() {
        return baseMapper.selectOverview();
    }

    private BizException limitExceeded(Long appId, long bytes, long files) {
        QuotaLimitCheck check = baseMapper.checkLimits(appId, bytes, files);
        if (check == null) {
            return new BizException(ErrorCode.INTERNAL_ERROR, "配额记录缺失");
        }
        if (Boolean.TRUE.equals(check.getFilesExceeded())) {
            return new BizException(ErrorCode.QUOTA_FILES_EXCEEDED);
        }
        if (Boolean.TRUE.equals(check.getBytesExceeded())) {
            return new BizException(ErrorCode.QUOTA_BYTES_EXCEEDED);
        }
        return new BizException(ErrorCode.QUOTA_BYTES_EXCEEDED);
    }
}
