package com.osplatform.platform.file.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.file.dto.BatchDownloadUrlDTO;
import com.osplatform.platform.file.dto.DownloadUrlQueryDTO;
import com.osplatform.platform.file.dto.FileQueryDTO;
import com.osplatform.platform.file.dto.PresignUploadDTO;
import com.osplatform.platform.file.entity.OsFile;
import com.osplatform.platform.file.vo.BatchDownloadUrlVO;
import com.osplatform.platform.file.vo.DownloadUrlVO;
import com.osplatform.platform.file.vo.FileAdminVO;
import com.osplatform.platform.file.vo.FileVO;
import com.osplatform.platform.file.vo.PresignUploadVO;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 文件记录 Service。
 *
 * @author os-platform
 */
public interface FileService extends IService<OsFile> {

    /**
     * 普通上传预签名：校验类型/大小/通道，应用 bizKey 四分支与秒传判定，
     * 新建 PENDING 记录并预占配额，返回带 Content-Type 的 PUT URL。
     *
     * @param appId 应用ID
     * @param dto   请求
     * @return 预签名结果（秒传或 bizKey 直接命中时 uploadUrl 为空）
     */
    PresignUploadVO presignUpload(Long appId, PresignUploadDTO dto);

    /**
     * 普通上传确认：HEAD 核对大小与类型，PENDING→AVAILABLE，预占转正并建对象记录。
     * 已 AVAILABLE 时幂等返回当前元数据。
     *
     * @param appId  应用ID
     * @param fileId 文件ID
     * @return 文件元数据
     */
    FileVO confirm(Long appId, String fileId);

    /**
     * 文件元数据；不存在或不属于该应用统一 40401。
     *
     * @param appId  应用ID
     * @param fileId 文件ID
     * @return 文件元数据
     */
    FileVO getFile(Long appId, String fileId);

    /**
     * 按业务键找回 AVAILABLE 文件；不存在统一 40401。
     *
     * @param appId  应用ID
     * @param bizKey 业务键
     * @return 文件元数据
     */
    FileVO getByBizKey(Long appId, String bizKey);

    /**
     * 签发单文件下载 URL（仅 AVAILABLE），operator/bizTraceId 只写审计。
     *
     * @param appId  应用ID
     * @param fileId 文件ID
     * @param query  签发参数
     * @return 下载 URL 与过期时间
     */
    DownloadUrlVO downloadUrl(Long appId, String fileId, DownloadUrlQueryDTO query);

    /**
     * 批量签发下载 URL（≤50），全有或全无：任一不可用则整体 40401/40902。
     *
     * @param appId 应用ID
     * @param dto   请求
     * @return 与请求顺序一致的结果
     */
    BatchDownloadUrlVO downloadUrls(Long appId, BatchDownloadUrlDTO dto);

    /**
     * 软删：AVAILABLE→DELETED，释放配额与引用计数；已 DELETED 幂等成功。
     *
     * @param appId  应用ID
     * @param fileId 文件ID
     */
    void delete(Long appId, String fileId);

    /**
     * 回收站恢复（保留期内）：DELETED→AVAILABLE，重新占用配额与引用计数；
     * 已 AVAILABLE 幂等返回；超期或配额不足 40902/429。
     *
     * @param appId  应用ID
     * @param fileId 文件ID
     * @return 文件元数据
     */
    FileVO restore(Long appId, String fileId);

    /**
     * 按应用与 fileId 查询（归属校验）。
     *
     * @param appId  应用ID
     * @param fileId 文件ID
     * @return 文件记录，不存在返回 null
     */
    OsFile getByFileId(Long appId, String fileId);

    /**
     * 按 fileId 全局查询（仅管理端使用，不做应用隔离）。
     *
     * @param fileId 文件ID
     * @return 文件记录，不存在返回 null
     */
    OsFile getByFileId(String fileId);

    /**
     * 管理端文件分页：fileNamePrefix 只做右模糊，其余条件精确匹配。
     *
     * @param query 筛选条件与分页
     * @return 分页结果
     */
    PageResult<FileAdminVO> pageFiles(FileQueryDTO query);

    /**
     * 按 bizKey 查 AVAILABLE 文件（应用内活跃态唯一）。
     *
     * @param appId  应用ID
     * @param bizKey 业务键
     * @return 文件记录，不存在返回 null
     */
    OsFile findAvailableByBizKey(Long appId, String bizKey);

    /**
     * 按 sha256 + size 查 AVAILABLE 文件（秒传源，可见性必须一致）。
     *
     * @param appId      应用ID
     * @param sha256     内容哈希
     * @param size       大小
     * @param visibility 可见性
     * @return 文件记录，不存在返回 null
     */
    OsFile findAvailableBySha256(Long appId, String sha256, Long size, Integer visibility);

    /**
     * 条件状态迁移：UPDATE ... WHERE file_id=? AND status=?。
     *
     * @param fileId         文件ID
     * @param expectedStatus 期望前态
     * @param targetStatus   目标状态
     * @return true-迁移成功；false-前态不匹配
     */
    boolean transitionStatus(String fileId, int expectedStatus, int targetStatus);

    /**
     * 超时未确认的 PENDING 文件（update_time 早于 cutoff，按时间升序）。
     *
     * @param cutoff 截止时间
     * @param limit  最大条数
     * @return 文件列表
     */
    List<OsFile> findExpiredPending(LocalDateTime cutoff, int limit);

    /**
     * 卡在 COMPLETING 的文件（update_time 早于 cutoff）。
     *
     * @param cutoff 截止时间
     * @param limit  最大条数
     * @return 文件列表
     */
    List<OsFile> findStuckCompleting(LocalDateTime cutoff, int limit);

    /**
     * 按主键游标分页查 AVAILABLE 文件（对账全文 HEAD 用）。
     *
     * @param lastId 上一页最后一个主键，首页传 0
     * @param limit  最大条数
     * @return 文件列表，主键升序
     */
    List<OsFile> listAvailableAfter(Long lastId, int limit);

    /**
     * 随机抽取 AVAILABLE 文件（内容一致性抽样）。
     *
     * @param limit 抽样条数
     * @return 文件列表
     */
    List<OsFile> sampleAvailable(int limit);

    /**
     * 对象键规则：私有 {appId}/{fileId 前两位}/{fileId}；公开 {fileId 前两位}/{fileId}（不带 appId）。
     *
     * @param appId      应用ID
     * @param fileId     文件ID
     * @param visibility 可见性
     * @return 对象键
     */
    String objectKeyOf(Long appId, String fileId, Integer visibility);
}
