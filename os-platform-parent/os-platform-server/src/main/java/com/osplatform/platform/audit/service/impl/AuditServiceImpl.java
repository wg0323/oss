package com.osplatform.platform.audit.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.osplatform.platform.audit.converter.AuditConverter;
import com.osplatform.platform.audit.dto.AuditQueryDTO;
import com.osplatform.platform.audit.entity.OsAuditLog;
import com.osplatform.platform.audit.mapper.AuditMapper;
import com.osplatform.platform.audit.service.AuditService;
import com.osplatform.platform.audit.vo.AuditLogVO;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.framework.idempotent.CurrentUserProvider;
import com.osplatform.platform.framework.config.OsProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 操作审计 Service 实现。
 *
 * @author os-platform
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditServiceImpl extends ServiceImpl<AuditMapper, OsAuditLog> implements AuditService {

    private static final int RESULT_SUCCESS = 1;

    private static final int NO_COST = 0;

    private static final int PURGE_BATCH = 1000;

    private static final String UNKNOWN_IP = "unknown";

    private final CurrentUserProvider currentUserProvider;

    private final OsProperties osProperties;

    @Override
    public void recordAdminAction(Long appId, String action) {
        OsAuditLog auditLog = newEntry(appId, null, action);
        auditLog.setOperator(currentUserProvider.getUserId());
        save(auditLog);
    }

    @Override
    public void recordAppAction(Long appId, String fileId, String action) {
        recordAppAction(appId, fileId, action, null, null);
    }

    @Override
    public void recordAppAction(Long appId, String fileId, String action, String operator, String bizTraceId) {
        OsAuditLog auditLog = newEntry(appId, fileId, action);
        auditLog.setOperator(operator);
        auditLog.setBizTraceId(bizTraceId);
        save(auditLog);
    }

    @Override
    public PageResult<AuditLogVO> page(AuditQueryDTO query) {
        Page<OsAuditLog> result = page(new Page<>(query.getPageNo(), query.getPageSize()),
                Wrappers.<OsAuditLog>lambdaQuery()
                        .eq(query.getAppId() != null, OsAuditLog::getAppId, query.getAppId())
                        .eq(StringUtils.hasText(query.getFileId()), OsAuditLog::getFileId, query.getFileId())
                        .eq(StringUtils.hasText(query.getAction()), OsAuditLog::getAction, query.getAction())
                        .eq(query.getResult() != null, OsAuditLog::getResult, query.getResult())
                        .ge(query.getStartTime() != null, OsAuditLog::getCreateTime, query.getStartTime())
                        .le(query.getEndTime() != null, OsAuditLog::getCreateTime, query.getEndTime())
                        .orderByDesc(OsAuditLog::getCreateTime));
        List<AuditLogVO> list = result.getRecords().stream().map(AuditConverter::toVO).toList();
        return PageResult.of(list, result.getTotal(), query.getPageNo(), query.getPageSize());
    }

    @Override
    public List<AuditLogVO> listRecentByFileId(String fileId, int limit) {
        return lambdaQuery()
                .eq(OsAuditLog::getFileId, fileId)
                .orderByDesc(OsAuditLog::getCreateTime)
                .last("LIMIT " + limit)
                .list().stream().map(AuditConverter::toVO).toList();
    }

    @Override
    public int purgeExpired() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(osProperties.getAudit().getRetentionDays());
        int total = 0;
        while (true) {
            int deleted = getBaseMapper().delete(Wrappers.<OsAuditLog>lambdaQuery()
                    .lt(OsAuditLog::getCreateTime, cutoff)
                    .last("LIMIT " + PURGE_BATCH));
            total += deleted;
            if (deleted < PURGE_BATCH) {
                break;
            }
        }
        if (total > 0) {
            log.info("审计清理完成 cutoff={} deleted={}", cutoff, total);
        }
        return total;
    }

    private OsAuditLog newEntry(Long appId, String fileId, String action) {
        OsAuditLog auditLog = new OsAuditLog();
        auditLog.setAppId(appId);
        auditLog.setFileId(fileId);
        auditLog.setAction(action);
        auditLog.setSourceIp(resolveSourceIp());
        auditLog.setResult(RESULT_SUCCESS);
        auditLog.setCostMs(NO_COST);
        return auditLog;
    }

    private String resolveSourceIp() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            String remoteAddr = servletAttributes.getRequest().getRemoteAddr();
            if (remoteAddr != null && !remoteAddr.isBlank()) {
                return remoteAddr;
            }
        }
        return UNKNOWN_IP;
    }
}
