package com.osplatform.platform.audit.converter;

import com.osplatform.platform.audit.entity.OsAuditLog;
import com.osplatform.platform.audit.vo.AuditLogVO;

/**
 * 审计实体到 VO 的转换（管理端查询与文件详情共用）。
 *
 * @author os-platform
 */
public final class AuditConverter {

    private AuditConverter() {
    }

    public static AuditLogVO toVO(OsAuditLog auditLog) {
        AuditLogVO vo = new AuditLogVO();
        vo.setId(auditLog.getId());
        vo.setAppId(auditLog.getAppId());
        vo.setFileId(auditLog.getFileId());
        vo.setAction(auditLog.getAction());
        vo.setSourceIp(auditLog.getSourceIp());
        vo.setResult(auditLog.getResult());
        vo.setErrorCode(auditLog.getErrorCode());
        vo.setCostMs(auditLog.getCostMs());
        vo.setOperator(auditLog.getOperator());
        vo.setBizTraceId(auditLog.getBizTraceId());
        vo.setCreateTime(auditLog.getCreateTime());
        return vo;
    }
}
