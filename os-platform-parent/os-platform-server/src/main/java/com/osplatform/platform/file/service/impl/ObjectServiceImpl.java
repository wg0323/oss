package com.osplatform.platform.file.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.framework.config.OsProperties;
import com.osplatform.platform.file.entity.OsObject;
import com.osplatform.platform.file.mapper.ObjectMapper;
import com.osplatform.platform.file.service.ObjectService;
import com.osplatform.platform.framework.infra.storage.MinioGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 物理对象 Service 实现：引用计数在对象层维护，物理回收每日批处理。
 *
 * @author os-platform
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ObjectServiceImpl extends ServiceImpl<ObjectMapper, OsObject> implements ObjectService {

    private static final int ACTIVE_STATUS = 1;

    private static final int RECLAIMED_STATUS = 2;

    private static final int INITIAL_REF_COUNT = 1;

    private static final int ONE_REFERENCE = 1;

    private static final int ZERO_REFERENCE = 0;

    private static final int PURGE_BATCH = 200;

    private final OsProperties osProperties;

    private final MinioGateway minioGateway;

    @Override
    public void createObject(String bucket, String objectKey, String sha256, Long size, String etag,
                             String contentType) {
        OsObject object = new OsObject();
        object.setObjectKey(objectKey);
        object.setBucket(bucket);
        object.setSha256(sha256);
        object.setSize(size);
        object.setEtag(etag);
        object.setContentType(contentType);
        object.setRefCount(INITIAL_REF_COUNT);
        object.setStatus(ACTIVE_STATUS);
        save(object);
    }

    @Override
    public void incrementRefCount(String bucket, String objectKey) {
        boolean updated = lambdaUpdate()
                .eq(OsObject::getBucket, bucket)
                .eq(OsObject::getObjectKey, objectKey)
                .eq(OsObject::getStatus, ACTIVE_STATUS)
                .setSql("ref_count = ref_count + " + ONE_REFERENCE + ", update_time = NOW(3)")
                .update();
        if (!updated) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "对象引用记录缺失，无法秒传");
        }
    }

    @Override
    public void decrementRefCount(String bucket, String objectKey) {
        boolean updated = lambdaUpdate()
                .eq(OsObject::getBucket, bucket)
                .eq(OsObject::getObjectKey, objectKey)
                .gt(OsObject::getRefCount, ZERO_REFERENCE)
                .setSql("ref_count = ref_count - " + ONE_REFERENCE + ", update_time = NOW(3)")
                .update();
        if (!updated) {
            log.warn("对象引用计数未递减（对象缺失或计数已为 0） bucket={} objectKey={}", bucket, objectKey);
        }
    }

    @Override
    public void purgeIfUnreferenced(String bucket, String objectKey) {
        OsObject object = getBaseMapper().selectOne(Wrappers.<OsObject>lambdaQuery()
                .eq(OsObject::getBucket, bucket)
                .eq(OsObject::getObjectKey, objectKey)
                .eq(OsObject::getStatus, ACTIVE_STATUS)
                .eq(OsObject::getRefCount, ZERO_REFERENCE));
        if (object == null) {
            return;
        }
        minioGateway.remove(bucket, objectKey);
        lambdaUpdate()
                .eq(OsObject::getId, object.getId())
                .eq(OsObject::getStatus, ACTIVE_STATUS)
                .eq(OsObject::getRefCount, ZERO_REFERENCE)
                .set(OsObject::getStatus, RECLAIMED_STATUS)
                .update();
        log.info("公开对象已立即回收 bucket={} objectKey={}", bucket, objectKey);
    }

    @Override
    public int purgeReclaimed() {
        LocalDateTime deletedBefore = LocalDateTime.now()
                .minusDays(osProperties.getRecycle().getRetentionDays());
        List<OsObject> candidates = baseMapper.findReclaimable(deletedBefore, PURGE_BATCH);
        int purged = 0;
        for (OsObject object : candidates) {
            try {
                minioGateway.remove(object.getBucket(), object.getObjectKey());
                boolean updated = lambdaUpdate()
                        .eq(OsObject::getId, object.getId())
                        .eq(OsObject::getStatus, ACTIVE_STATUS)
                        .eq(OsObject::getRefCount, ZERO_REFERENCE)
                        .set(OsObject::getStatus, RECLAIMED_STATUS)
                        .update();
                if (updated) {
                    purged++;
                }
            } catch (BizException ex) {
                log.warn("对象物理回收失败，次日重试 objectKey={}", object.getObjectKey(), ex);
            }
        }
        log.info("回收站物理回收完成 candidates={} purged={}", candidates.size(), purged);
        return purged;
    }

    @Override
    public OsObject getByObjectKey(String bucket, String objectKey) {
        return lambdaQuery()
                .eq(OsObject::getBucket, bucket)
                .eq(OsObject::getObjectKey, objectKey)
                .one();
    }

    @Override
    public List<OsObject> listByKeyPrefix(String bucket, String prefix) {
        return lambdaQuery()
                .eq(OsObject::getBucket, bucket)
                .likeRight(OsObject::getObjectKey, prefix)
                .list();
    }

    @Override
    public List<OsObject> findRefCountZeroReferenced(int limit) {
        return baseMapper.findRefCountZeroReferenced(limit);
    }
}
