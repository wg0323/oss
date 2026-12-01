package com.osplatform.platform.file.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.osplatform.platform.file.entity.OsObject;

import java.util.List;

/**
 * 物理对象 Service。
 *
 * @author os-platform
 */
public interface ObjectService extends IService<OsObject> {

    /**
     * 创建物理对象记录（首次上传确认时调用，引用计数初始为 1）。
     *
     * @param bucket      桶名（私有桶或公开桶）
     * @param objectKey   对象键
     * @param sha256      内容 SHA-256（客户端声明，可为空）
     * @param size        大小（字节）
     * @param etag        MinIO ETag（去引号）
     * @param contentType 内容类型
     */
    void createObject(String bucket, String objectKey, String sha256, Long size, String etag, String contentType);

    /**
     * 引用计数 +1（秒传/恢复时调用）；对象缺失或已回收说明状态不一致，抛内部错误。
     *
     * @param bucket    桶名
     * @param objectKey 对象键
     */
    void incrementRefCount(String bucket, String objectKey);

    /**
     * 引用计数 -1（软删时调用）；对象缺失或计数已为 0 时仅记录告警，不中断。
     *
     * @param bucket    桶名
     * @param objectKey 对象键
     */
    void decrementRefCount(String bucket, String objectKey);

    /**
     * 公开对象删除时立即回收：计数归零即刻删 MinIO 对象并置 RECLAIMED，不等每日回收任务。
     *
     * @param bucket    桶名
     * @param objectKey 对象键
     */
    void purgeIfUnreferenced(String bucket, String objectKey);

    /**
     * 物理回收（每日任务）：ref_count=0 且引用文件均软删超保留期的对象先删 MinIO 对象再置 RECLAIMED，
     * 文件记录与对象记录均不物理删除；单条失败不中断整批。
     *
     * @return 回收成功的对象数
     */
    int purgeReclaimed();

    /**
     * 按桶与对象键查询。
     *
     * @param bucket    桶名
     * @param objectKey 对象键
     * @return 对象记录，不存在返回 null
     */
    OsObject getByObjectKey(String bucket, String objectKey);

    /**
     * 按桶与对象键前缀查询（对账孤儿对象比对用）。
     *
     * @param bucket 桶名
     * @param prefix 对象键前缀
     * @return 对象列表
     */
    List<OsObject> listByKeyPrefix(String bucket, String prefix);

    /**
     * 引用计数异常对象：ref_count=0 但仍被 AVAILABLE 文件引用。
     *
     * @param limit 最大条数
     * @return 对象列表
     */
    List<OsObject> findRefCountZeroReferenced(int limit);
}
