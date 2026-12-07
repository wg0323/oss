package com.osplatform.platform.reconcile.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.service.AppService;
import com.osplatform.platform.audit.constant.AuditAction;
import com.osplatform.platform.audit.service.AuditService;
import com.osplatform.platform.auth.entity.SysUser;
import com.osplatform.platform.auth.service.SysUserService;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.framework.idempotent.CurrentUserProvider;
import com.osplatform.platform.file.constant.FileStatus;
import com.osplatform.platform.file.constant.FileVisibility;
import com.osplatform.platform.file.entity.OsFile;
import com.osplatform.platform.file.entity.OsObject;
import com.osplatform.platform.file.service.FileService;
import com.osplatform.platform.file.service.ObjectService;
import com.osplatform.platform.framework.infra.storage.BucketResolver;
import com.osplatform.platform.framework.infra.storage.MinioGateway;
import com.osplatform.platform.quota.service.QuotaService;
import com.osplatform.platform.reconcile.constant.ReconcileHandleAction;
import com.osplatform.platform.reconcile.constant.ReconcileItemStatus;
import com.osplatform.platform.reconcile.constant.ReconcileItemType;
import com.osplatform.platform.reconcile.converter.ReconcileConverter;
import com.osplatform.platform.reconcile.dto.ReconcileHandleDTO;
import com.osplatform.platform.reconcile.entity.OsReconcileItem;
import com.osplatform.platform.reconcile.entity.ReconcileStat;
import com.osplatform.platform.reconcile.service.ReconcileItemService;
import com.osplatform.platform.reconcile.service.ReconcileService;
import com.osplatform.platform.reconcile.vo.ReconcileItemVO;
import com.osplatform.platform.reconcile.vo.ReconcileSummaryVO;
import com.osplatform.platform.upload.constant.SessionStatus;
import com.osplatform.platform.upload.entity.OsUploadSession;
import com.osplatform.platform.upload.service.UploadSessionService;
import io.minio.StatObjectResponse;
import io.minio.messages.Item;
import io.minio.messages.Upload;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 对账编排实现：六类检查只告警与人工处置，仅 COMPLETING 卡死与无主会话当场处理。
 *
 * @author os-platform
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReconcileServiceImpl implements ReconcileService {

    private static final int RECONCILE_BATCH = 200;

    private static final int SAMPLE_SIZE = 200;

    private static final long STUCK_MINUTES = 60L;

    private static final long FILES_PER_UPLOAD = 1L;

    private static final int OBJECT_ACTIVE = 1;

    private static final int OBJECT_RECLAIMED = 2;

    private final AppService appService;

    private final FileService fileService;

    private final ObjectService objectService;

    private final UploadSessionService uploadSessionService;

    private final QuotaService quotaService;

    private final AuditService auditService;

    private final ReconcileItemService reconcileItemService;

    private final SysUserService sysUserService;

    private final MinioGateway minioGateway;

    private final BucketResolver bucketResolver;

    private final CurrentUserProvider currentUserProvider;

    private final TransactionTemplate transactionTemplate;

    private final ObjectMapper objectMapper;

    @Override
    public void runDaily() {
        LocalDate taskDate = LocalDate.now();
        int orphan = checkOrphanObjects(taskDate);
        int ghost = checkGhostFiles(taskDate);
        int mismatch = checkContentMismatch(taskDate);
        int orphanSession = checkOrphanSessions(taskDate);
        int stuck = checkStuckCompleting(taskDate);
        int refCount = checkRefCountAbnormal(taskDate);
        log.info("每日对账完成 date={} orphanObject={} ghostFile={} contentMismatch={} orphanSession={} "
                        + "stuckCompleting={} refCountAbnormal={}",
                taskDate, orphan, ghost, mismatch, orphanSession, stuck, refCount);
    }

    @Override
    public ReconcileSummaryVO summarize(LocalDate taskDate) {
        ReconcileSummaryVO vo = new ReconcileSummaryVO();
        vo.setTaskDate(taskDate);
        vo.setOrphanObject(0);
        vo.setGhostFile(0);
        vo.setContentMismatch(0);
        vo.setOrphanSession(0);
        vo.setStuckCompleting(0);
        vo.setRefCountAbnormal(0);
        vo.setPending(0);
        vo.setIgnored(0);
        vo.setHandled(0);
        for (ReconcileStat stat : reconcileItemService.countByTypeAndStatus(taskDate)) {
            int total = stat.getTotal();
            switch (stat.getItemType()) {
                case ReconcileItemType.ORPHAN_OBJECT -> vo.setOrphanObject(vo.getOrphanObject() + total);
                case ReconcileItemType.GHOST_FILE -> vo.setGhostFile(vo.getGhostFile() + total);
                case ReconcileItemType.CONTENT_MISMATCH -> vo.setContentMismatch(vo.getContentMismatch() + total);
                case ReconcileItemType.ORPHAN_SESSION -> vo.setOrphanSession(vo.getOrphanSession() + total);
                case ReconcileItemType.STUCK_COMPLETING -> vo.setStuckCompleting(vo.getStuckCompleting() + total);
                case ReconcileItemType.REF_COUNT_ABNORMAL -> vo.setRefCountAbnormal(vo.getRefCountAbnormal() + total);
                default -> log.warn("未知对账条目类型 itemType={}", stat.getItemType());
            }
            switch (stat.getStatus()) {
                case ReconcileItemStatus.PENDING -> vo.setPending(vo.getPending() + total);
                case ReconcileItemStatus.IGNORED -> vo.setIgnored(vo.getIgnored() + total);
                case ReconcileItemStatus.HANDLED -> vo.setHandled(vo.getHandled() + total);
                default -> log.warn("未知对账条目状态 status={}", stat.getStatus());
            }
        }
        return vo;
    }

    @Override
    public PageResult<ReconcileItemVO> pageItems(LocalDate taskDate, Integer itemType, Integer status,
                                                 int pageNo, int pageSize) {
        Page<OsReconcileItem> result = reconcileItemService.page(new Page<>(pageNo, pageSize),
                Wrappers.<OsReconcileItem>lambdaQuery()
                        .eq(OsReconcileItem::getTaskDate, taskDate)
                        .eq(itemType != null, OsReconcileItem::getItemType, itemType)
                        .eq(status != null, OsReconcileItem::getStatus, status)
                        .orderByAsc(OsReconcileItem::getItemType)
                        .orderByAsc(OsReconcileItem::getId));
        List<ReconcileItemVO> list = result.getRecords().stream().map(ReconcileConverter::toVO).toList();
        return PageResult.of(list, result.getTotal(), pageNo, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handle(Long itemId, ReconcileHandleDTO dto) {
        OsReconcileItem item = reconcileItemService.getById(itemId);
        if (item == null) {
            throw new BizException(ErrorCode.RECONCILE_ITEM_NOT_FOUND);
        }
        if (!Integer.valueOf(ReconcileItemStatus.PENDING).equals(item.getStatus())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "该条目已处置或已忽略");
        }
        switch (dto.getAction()) {
            case ReconcileHandleAction.DELETE_ORPHAN -> {
                requireType(item, ReconcileItemType.ORPHAN_OBJECT);
                deleteOrphanObject(item);
                markHandled(item, ReconcileItemStatus.HANDLED);
            }
            case ReconcileHandleAction.ABORT_SESSION -> {
                requireType(item, ReconcileItemType.ORPHAN_SESSION);
                minioGateway.abortMultipart(bucketOf(item), item.getObjectKey(), item.getItemKey());
                markHandled(item, ReconcileItemStatus.HANDLED);
            }
            case ReconcileHandleAction.IGNORE -> markHandled(item, ReconcileItemStatus.IGNORED);
            case ReconcileHandleAction.MARK_ABNORMAL -> markHandled(item, ReconcileItemStatus.HANDLED);
            default -> throw new BizException(ErrorCode.PARAM_INVALID, "不支持的处置动作");
        }
        auditService.recordAdminAction(item.getAppId(), AuditAction.ADMIN_RECONCILE_HANDLE);
        log.info("对账条目已处置 itemId={} action={} reason={}", itemId, dto.getAction(), dto.getReason());
    }

    private int checkOrphanObjects(LocalDate taskDate) {
        int count = 0;
        for (OsApp app : appService.list()) {
            count += checkOrphanObjectsOfBucket(taskDate, bucketResolver.of(false), app.getId() + "/", app.getId());
        }
        count += checkOrphanObjectsOfBucket(taskDate, bucketResolver.of(true), "", null);
        return count;
    }

    /**
     * 单桶孤儿对象比对：公开桶对象键不含 appId，appId 传 null。
     */
    private int checkOrphanObjectsOfBucket(LocalDate taskDate, String bucket, String prefix, Long appId) {
        int count = 0;
        Map<String, Integer> known = new HashMap<>();
        for (OsObject object : objectService.listByKeyPrefix(bucket, prefix)) {
            known.put(object.getObjectKey(), object.getStatus());
        }
        for (Item item : minioGateway.listObjectsAll(bucket, prefix)) {
            Integer objectStatus = known.get(item.objectName());
            if (objectStatus != null && objectStatus != OBJECT_RECLAIMED) {
                continue;
            }
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("size", item.size());
            detail.put("bucket", bucket);
            detail.put("objectStatus", objectStatus == null ? "MISSING" : "RECLAIMED");
            if (saveItem(taskDate, ReconcileItemType.ORPHAN_OBJECT, item.objectName(), appId,
                    null, item.objectName(), detail, ReconcileItemStatus.PENDING)) {
                count++;
            }
        }
        return count;
    }

    private int checkGhostFiles(LocalDate taskDate) {
        int count = 0;
        long lastId = 0L;
        while (true) {
            List<OsFile> page = fileService.listAvailableAfter(lastId, RECONCILE_BATCH);
            if (page.isEmpty()) {
                break;
            }
            for (OsFile file : page) {
                if (isObjectMissing(file)) {
                    Map<String, Object> detail = new LinkedHashMap<>();
                    detail.put("fileSize", file.getSize());
                    detail.put("objectKey", file.getObjectKey());
                    if (saveItem(taskDate, ReconcileItemType.GHOST_FILE, file.getFileId(), file.getAppId(),
                            file.getFileId(), file.getObjectKey(), detail, ReconcileItemStatus.PENDING)) {
                        count++;
                    }
                }
                lastId = file.getId();
            }
            if (page.size() < RECONCILE_BATCH) {
                break;
            }
        }
        return count;
    }

    private boolean isObjectMissing(OsFile file) {
        try {
            minioGateway.stat(bucketOf(file), file.getObjectKey());
            return false;
        } catch (BizException ex) {
            if (ex.getErrorCode() == ErrorCode.OBJECT_NOT_UPLOADED) {
                return true;
            }
            log.warn("对账 HEAD 失败，跳过 objectKey={}", file.getObjectKey(), ex);
            return false;
        }
    }

    private int checkContentMismatch(LocalDate taskDate) {
        int count = 0;
        for (OsFile file : fileService.sampleAvailable(SAMPLE_SIZE)) {
            OsObject object = objectService.getByObjectKey(bucketOf(file), file.getObjectKey());
            if (object == null) {
                continue;
            }
            StatObjectResponse stat;
            try {
                stat = minioGateway.stat(bucketOf(file), file.getObjectKey());
            } catch (BizException ex) {
                continue;
            }
            boolean sizeDiff = stat.size() != object.getSize();
            boolean etagDiff = !Objects.equals(stripQuotes(stat.etag()), object.getEtag());
            if (!sizeDiff && !etagDiff) {
                continue;
            }
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("dbSize", object.getSize());
            detail.put("serverSize", stat.size());
            detail.put("dbEtag", object.getEtag());
            detail.put("serverEtag", stripQuotes(stat.etag()));
            if (saveItem(taskDate, ReconcileItemType.CONTENT_MISMATCH, file.getFileId(), file.getAppId(),
                    file.getFileId(), file.getObjectKey(), detail, ReconcileItemStatus.PENDING)) {
                count++;
            }
        }
        return count;
    }

    private int checkOrphanSessions(LocalDate taskDate) {
        Set<String> activeUploadIds = new HashSet<>();
        for (OsUploadSession session : uploadSessionService.listActive()) {
            activeUploadIds.add(session.getUploadId());
        }
        int count = 0;
        List<String> buckets = List.of(bucketResolver.of(false), bucketResolver.of(true));
        for (String bucket : buckets) {
            for (Upload upload : minioGateway.listIncompleteUploadsAll(bucket, "")) {
                if (activeUploadIds.contains(upload.uploadId())) {
                    continue;
                }
                boolean aborted = abortQuietly(upload, bucket);
                Map<String, Object> detail = new LinkedHashMap<>();
                detail.put("uploadId", upload.uploadId());
                detail.put("bucket", bucket);
                detail.put("aborted", aborted);
                int status = aborted ? ReconcileItemStatus.HANDLED : ReconcileItemStatus.PENDING;
                if (saveItem(taskDate, ReconcileItemType.ORPHAN_SESSION, upload.uploadId(),
                        appIdOf(upload.objectName()), null, upload.objectName(), detail, status)) {
                    count++;
                }
            }
        }
        return count;
    }

    private boolean abortQuietly(Upload upload, String bucket) {
        try {
            minioGateway.abortMultipart(bucket, upload.objectName(), upload.uploadId());
            return true;
        } catch (BizException ex) {
            log.warn("无主会话 Abort 失败，待人工处置 uploadId={}", upload.uploadId(), ex);
            return false;
        }
    }

    private int checkStuckCompleting(LocalDate taskDate) {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(STUCK_MINUTES);
        int count = 0;
        for (OsFile file : fileService.findStuckCompleting(cutoff, RECONCILE_BATCH)) {
            Map<String, Object> detail = recoverStuckFile(file);
            if (detail == null) {
                continue;
            }
            if (saveItem(taskDate, ReconcileItemType.STUCK_COMPLETING, file.getFileId(), file.getAppId(),
                    file.getFileId(), file.getObjectKey(), detail, ReconcileItemStatus.HANDLED)) {
                count++;
            }
        }
        return count;
    }

    private Map<String, Object> recoverStuckFile(OsFile file) {
        OsUploadSession session = uploadSessionService.getByFileId(file.getFileId());
        StatObjectResponse stat;
        try {
            stat = minioGateway.stat(bucketOf(file), file.getObjectKey());
        } catch (BizException ex) {
            return rollbackCompleting(file, "HEAD 失败: " + ex.getMessage());
        }
        if (stat.size() != file.getSize()) {
            return rollbackCompleting(file, "对象大小不一致");
        }
        try {
            transactionTemplate.executeWithoutResult(status -> {
                if (!fileService.transitionStatus(file.getFileId(), FileStatus.COMPLETING, FileStatus.AVAILABLE)) {
                    throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "状态已变更");
                }
                if (session != null) {
                    uploadSessionService.transitionStatus(session.getId(),
                            SessionStatus.ACTIVE, SessionStatus.COMPLETED);
                }
                quotaService.convertReserved(file.getAppId(), file.getSize(), FILES_PER_UPLOAD);
                if (objectService.getByObjectKey(bucketOf(file), file.getObjectKey()) == null) {
                    objectService.createObject(bucketOf(file), file.getObjectKey(), file.getSha256(),
                            file.getSize(), stripQuotes(stat.etag()), file.getContentType());
                }
                auditService.recordAppAction(file.getAppId(), file.getFileId(), AuditAction.COMPLETE);
            });
        } catch (RuntimeException ex) {
            log.warn("COMPLETING 对账兜底失败 fileId={}", file.getFileId(), ex);
            return null;
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("resolution", "AVAILABLE");
        return detail;
    }

    private Map<String, Object> rollbackCompleting(OsFile file, String reason) {
        fileService.transitionStatus(file.getFileId(), FileStatus.COMPLETING, FileStatus.UPLOADING);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("resolution", "UPLOADING");
        detail.put("reason", reason);
        return detail;
    }

    private int checkRefCountAbnormal(LocalDate taskDate) {
        int count = 0;
        for (OsObject object : objectService.findRefCountZeroReferenced(RECONCILE_BATCH)) {
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("refCount", object.getRefCount());
            if (saveItem(taskDate, ReconcileItemType.REF_COUNT_ABNORMAL, object.getObjectKey(),
                    appIdOf(object.getObjectKey()), null, object.getObjectKey(), detail,
                    ReconcileItemStatus.PENDING)) {
                count++;
            }
        }
        return count;
    }

    private boolean saveItem(LocalDate taskDate, int itemType, String itemKey, Long appId, String fileId,
                             String objectKey, Map<String, Object> detail, int status) {
        OsReconcileItem item = new OsReconcileItem();
        item.setTaskDate(taskDate);
        item.setItemType(itemType);
        item.setItemKey(itemKey);
        item.setAppId(appId);
        item.setFileId(fileId);
        item.setObjectKey(objectKey);
        item.setDetail(toJson(detail));
        item.setStatus(status);
        try {
            return reconcileItemService.save(item);
        } catch (DuplicateKeyException ex) {
            return false;
        }
    }

    private String toJson(Map<String, Object> detail) {
        try {
            return objectMapper.writeValueAsString(detail);
        } catch (JsonProcessingException ex) {
            log.warn("对账明细序列化失败，使用空对象", ex);
            return "{}";
        }
    }

    private Long appIdOf(String objectKey) {
        String[] parts = objectKey.split("/");
        if (parts.length != 3) {
            return null;
        }
        try {
            return Long.valueOf(parts[0]);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void requireType(OsReconcileItem item, int expectedType) {
        if (!Integer.valueOf(expectedType).equals(item.getItemType())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "处置动作与条目类型不匹配");
        }
    }

    private void deleteOrphanObject(OsReconcileItem item) {
        String bucket = bucketOf(item);
        OsObject object = objectService.getByObjectKey(bucket, item.getObjectKey());
        if (object != null && Integer.valueOf(OBJECT_ACTIVE).equals(object.getStatus())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "对象已被纳管，不能按孤儿删除");
        }
        minioGateway.remove(bucket, item.getObjectKey());
    }

    private String bucketOf(OsFile file) {
        return bucketResolver.of(FileVisibility.isPublic(file.getVisibility()));
    }

    /**
     * 对账条目未落库桶名：私有对象键为 {appId}/{...}，公开对象键不含 appId。
     */
    private String bucketOf(OsReconcileItem item) {
        String objectKey = item.getObjectKey();
        if (item.getAppId() == null || objectKey == null
                || !objectKey.startsWith(item.getAppId() + "/")) {
            return bucketResolver.of(true);
        }
        return bucketResolver.of(false);
    }

    private void markHandled(OsReconcileItem item, int status) {
        OsReconcileItem update = new OsReconcileItem();
        update.setId(item.getId());
        update.setStatus(status);
        update.setHandleUserId(resolveHandleUserId());
        update.setHandleTime(LocalDateTime.now());
        reconcileItemService.updateById(update);
    }

    private Long resolveHandleUserId() {
        String username = currentUserProvider.getUserId();
        if (username == null) {
            return null;
        }
        SysUser user = sysUserService.lambdaQuery().eq(SysUser::getUsername, username).one();
        return user == null ? null : user.getId();
    }

    private String stripQuotes(String etag) {
        if (etag == null || etag.length() < 2) {
            return etag;
        }
        if (etag.startsWith("\"") && etag.endsWith("\"")) {
            return etag.substring(1, etag.length() - 1);
        }
        return etag;
    }
}
