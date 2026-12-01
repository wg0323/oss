package com.osplatform.platform.audit.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.osplatform.platform.audit.dto.AuditQueryDTO;
import com.osplatform.platform.audit.entity.OsAuditLog;
import com.osplatform.platform.audit.vo.AuditLogVO;
import com.osplatform.platform.common.PageResult;

import java.util.List;

/**
 * 操作审计 Service：同步落库（fail-closed）、管理端查询与超期清理。
 *
 * @author os-platform
 */
public interface AuditService extends IService<OsAuditLog> {

    /**
     * 记录管理端操作审计：操作人取当前登录名，来源 IP 取当前请求。
     *
     * @param appId  应用ID，可为空（与具体应用无关的动作）
     * @param action 动作码，取值见 {@link com.osplatform.platform.audit.constant.AuditAction}
     */
    void recordAdminAction(Long appId, String action);

    /**
     * 记录 OpenAPI 动作审计（成功），来源 IP 取当前请求。
     *
     * @param appId  应用ID
     * @param fileId 文件ID
     * @param action 动作码（PRESIGN_UPLOAD/CONFIRM/INSTANT_HIT 等）
     */
    void recordAppAction(Long appId, String fileId, String action);

    /**
     * 记录 OpenAPI 动作审计（成功），并透传业务操作人与跟踪ID（仅记录，不参与鉴权）。
     *
     * @param appId      应用ID
     * @param fileId     文件ID，批量动作为空
     * @param action     动作码
     * @param operator   业务操作人
     * @param bizTraceId 业务跟踪ID
     */
    void recordAppAction(Long appId, String fileId, String action, String operator, String bizTraceId);

    /**
     * 管理端分页查询（按时间倒序）。
     *
     * @param query 筛选条件与分页
     * @return 分页结果
     */
    PageResult<AuditLogVO> page(AuditQueryDTO query);

    /**
     * 按文件查最近审计（文件详情用）。
     *
     * @param fileId 文件ID
     * @param limit  最大条数
     * @return 审计列表，时间倒序
     */
    List<AuditLogVO> listRecentByFileId(String fileId, int limit);

    /**
     * 清理超保留期的审计日志（每日任务，批次删除）。
     *
     * @return 删除条数
     */
    int purgeExpired();
}
