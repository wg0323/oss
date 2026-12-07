package com.osplatform.platform.upload.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.upload.entity.OsUploadSession;
import com.osplatform.platform.upload.vo.UploadSessionVO;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 上传会话 Service。
 *
 * @author os-platform
 */
public interface UploadSessionService extends IService<OsUploadSession> {

    /**
     * 按 fileId 查询会话（fileId 唯一）。
     *
     * @param fileId 文件ID
     * @return 会话，不存在返回 null
     */
    OsUploadSession getByFileId(String fileId);

    /**
     * 按业务请求ID查询会话（同参重复 init 返回同一会话）。
     *
     * @param appId     应用ID
     * @param requestId 业务请求ID
     * @return 会话，不存在返回 null
     */
    OsUploadSession getByRequestId(Long appId, String requestId);

    /**
     * 查询 bizKey 对应的进行中会话（续传复用）。
     *
     * @param appId  应用ID
     * @param bizKey 业务键
     * @return 会话，不存在返回 null
     */
    OsUploadSession getActiveByBizKey(Long appId, String bizKey);

    /**
     * 刷新会话活动时间与过期时间（仅进行中会话生效）。
     *
     * @param id       会话ID
     * @param expireAt 新的过期时间
     * @return true-刷新成功；false-会话已非进行中
     */
    boolean touch(Long id, LocalDateTime expireAt);

    /**
     * 条件状态迁移：UPDATE ... WHERE id=? AND status=?。
     *
     * @param id             会话ID
     * @param expectedStatus 期望前态
     * @param targetStatus   目标状态
     * @return true-迁移成功
     */
    boolean transitionStatus(Long id, int expectedStatus, int targetStatus);

    /**
     * 查询已过期的进行中会话。
     *
     * @param now   当前时间
     * @param limit 最大条数
     * @return 会话列表
     */
    List<OsUploadSession> findExpired(LocalDateTime now, int limit);

    /**
     * 查询全部进行中会话（对账无主会话比对用）。
     *
     * @return 会话列表
     */
    List<OsUploadSession> listActive();

    /**
     * 管理端会话分页（按创建时间倒序）。
     *
     * @param appId    应用ID筛选，可为空
     * @param status   状态筛选，可为空
     * @param fileId   文件ID筛选，可为空
     * @param pageNo   页码，从 1 起
     * @param pageSize 每页条数
     * @return 分页结果
     */
    PageResult<UploadSessionVO> pageSessions(Long appId, Integer status, String fileId,
                                             int pageNo, int pageSize);
}
