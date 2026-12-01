package com.osplatform.platform.upload.service;

import com.osplatform.platform.file.vo.FileVO;
import com.osplatform.platform.upload.dto.AbortDTO;
import com.osplatform.platform.upload.dto.CompleteDTO;
import com.osplatform.platform.upload.dto.MultipartInitDTO;
import com.osplatform.platform.upload.dto.PartsPresignDTO;
import com.osplatform.platform.upload.vo.InitVO;
import com.osplatform.platform.upload.vo.PartUrlVO;
import com.osplatform.platform.upload.vo.PartsViewVO;

import java.util.List;

/**
 * 分片上传编排 Service（纯接口）：init/parts/complete/abort 与超时清理。
 *
 * @author os-platform
 */
public interface UploadService {

    /**
     * 初始化分片上传：校验通道，应用 requestId 幂等、bizKey 分支与秒传判定，
     * CreateMultipart 后事务落库并预占配额。
     *
     * @param appId 应用ID
     * @param dto   请求
     * @return 初始化结果（秒传或 bizKey 已可用时 uploadId 为空）
     */
    InitVO init(Long appId, MultipartInitDTO dto);

    /**
     * 批量签发分片 PUT URL（≤50/批），刷新会话活动时间。
     *
     * @param appId  应用ID
     * @param fileId 文件ID
     * @param dto    分片号列表
     * @return 预签名列表
     */
    List<PartUrlVO> presignParts(Long appId, String fileId, PartsPresignDTO dto);

    /**
     * 查询分片进度（以 MinIO ListParts 实时结果为准），计算缺失分片。
     *
     * @param appId  应用ID
     * @param fileId 文件ID
     * @return 分片视图
     */
    PartsViewVO listParts(Long appId, String fileId);

    /**
     * 完成分片上传：条件更新 COMPLETING → ListParts 核对（40905 差异明细）→
     * CompleteMultipartUpload → HEAD → 事务置 AVAILABLE 并转正配额。
     *
     * @param appId  应用ID
     * @param fileId 文件ID
     * @param dto    客户端分片 ETag 清单
     * @return 文件元数据
     */
    FileVO complete(Long appId, String fileId, CompleteDTO dto);

    /**
     * 放弃分片上传：MinIO Abort（失败由 ILM 兜底）→ 置 ABORTED 并释放预占。
     * 已 ABORTED 幂等返回成功。
     *
     * @param appId  应用ID
     * @param fileId 文件ID
     * @param dto    放弃原因（可选）
     */
    void abort(Long appId, String fileId, AbortDTO dto);

    /**
     * 管理端手动放弃会话：已放弃幂等返回；仅进行中会话可放弃；
     * MinIO Abort 失败由 ILM 兜底；释放预占并写 ADMIN_SESSION_ABORT 审计。
     *
     * @param sessionId 会话ID
     * @param reason    放弃原因（必填，记日志）
     */
    void adminAbort(Long sessionId, String reason);

    /**
     * 超时清理：PENDING 超 TTL+5min 置 EXPIRED；过期会话 Abort 并置 EXPIRED；
     * COMPLETING 卡死超 1h 按 HEAD 结果兜底。
     */
    void cleanupExpired();
}
