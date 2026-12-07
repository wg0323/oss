package com.osplatform.platform.file.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.service.AppService;
import com.osplatform.platform.audit.constant.AuditAction;
import com.osplatform.platform.audit.service.AuditService;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.framework.config.OsProperties;
import com.osplatform.platform.file.constant.FileStatus;
import com.osplatform.platform.file.constant.FileVisibility;
import com.osplatform.platform.file.converter.FileConverter;
import com.osplatform.platform.file.dto.BatchDownloadUrlDTO;
import com.osplatform.platform.file.dto.DownloadUrlQueryDTO;
import com.osplatform.platform.file.dto.FileQueryDTO;
import com.osplatform.platform.file.dto.PresignUploadDTO;
import com.osplatform.platform.file.entity.OsFile;
import com.osplatform.platform.file.mapper.FileMapper;
import com.osplatform.platform.file.service.FileService;
import com.osplatform.platform.file.service.ObjectService;
import com.osplatform.platform.file.vo.BatchDownloadUrlVO;
import com.osplatform.platform.file.vo.DownloadUrlItemVO;
import com.osplatform.platform.file.vo.DownloadUrlVO;
import com.osplatform.platform.file.vo.FileAdminVO;
import com.osplatform.platform.file.vo.FileVO;
import com.osplatform.platform.file.vo.PresignUploadVO;
import com.osplatform.platform.framework.infra.id.UuidV7;
import com.osplatform.platform.framework.infra.storage.BucketResolver;
import com.osplatform.platform.framework.infra.storage.MinioGateway;
import com.osplatform.platform.quota.service.QuotaService;
import io.minio.StatObjectResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 文件记录 Service 实现：普通上传通道的预签名、bizKey 分支、秒传与确认。
 *
 * @author os-platform
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileServiceImpl extends ServiceImpl<FileMapper, OsFile> implements FileService {

    private static final long MAX_FILE_SIZE_LIMIT_BYTES = 5L * 1024 * 1024 * 1024 * 1024;

    private static final long FILES_PER_UPLOAD = 1L;

    private static final int INSTANT_ENABLED = 1;

    private static final String HEADER_CONTENT_TYPE = "Content-Type";

    private static final String DISPOSITION_INLINE = "inline";

    private static final String DISPOSITION_ATTACHMENT = "attachment";

    private static final String ATTACHMENT_PREFIX = "; filename*=UTF-8''";

    private final MinioGateway minioGateway;

    private final BucketResolver bucketResolver;

    private final QuotaService quotaService;

    private final ObjectService objectService;

    private final AppService appService;

    private final AuditService auditService;

    private final OsProperties osProperties;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PresignUploadVO presignUpload(Long appId, PresignUploadDTO dto) {
        OsApp app = appService.getById(appId);
        if (app == null) {
            throw new BizException(ErrorCode.APP_NOT_FOUND);
        }
        validateRequest(app, dto);
        int visibility = FileVisibility.parse(dto.getVisibility());
        String sha256 = dto.getSha256();
        String bizKey = dto.getBizKey();
        if (bizKey != null) {
            PresignUploadVO reused = reuseByBizKey(app, dto, sha256, visibility);
            if (reused != null) {
                return reused;
            }
        }
        if (sha256 != null && Integer.valueOf(INSTANT_ENABLED).equals(app.getIsInstantUploadEnabled())) {
            PresignUploadVO instant = instantHit(app, dto, sha256, visibility);
            if (instant != null) {
                return instant;
            }
        }
        return createPendingUpload(app, dto, sha256, visibility);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileVO confirm(Long appId, String fileId) {
        OsFile file = getBaseMapper().selectOne(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getFileId, fileId)
                .eq(OsFile::getAppId, appId));
        if (file == null) {
            throw new BizException(ErrorCode.FILE_NOT_FOUND);
        }
        if (Integer.valueOf(FileStatus.AVAILABLE).equals(file.getStatus())) {
            return FileConverter.toVO(file, bucketResolver);
        }
        if (!Integer.valueOf(FileStatus.PENDING).equals(file.getStatus())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "当前状态不允许确认上传");
        }
        StatObjectResponse stat = minioGateway.stat(bucketOf(file), file.getObjectKey());
        if (stat.size() != file.getSize()) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "对象大小与声明不一致");
        }
        if (!contentTypeCompatible(file.getContentType(), stat.contentType())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "对象 Content-Type 与声明不一致");
        }
        int updated = getBaseMapper().update(null, Wrappers.<OsFile>lambdaUpdate()
                .eq(OsFile::getId, file.getId())
                .eq(OsFile::getStatus, FileStatus.PENDING)
                .set(OsFile::getStatus, FileStatus.AVAILABLE));
        if (updated != 1) {
            OsFile current = getById(file.getId());
            if (current != null && Integer.valueOf(FileStatus.AVAILABLE).equals(current.getStatus())) {
                return FileConverter.toVO(current, bucketResolver);
            }
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "当前状态不允许确认上传");
        }
        objectService.createObject(bucketOf(file), file.getObjectKey(), file.getSha256(), file.getSize(),
                stripQuotes(stat.etag()), file.getContentType());
        quotaService.convertReserved(appId, file.getSize(), FILES_PER_UPLOAD);
        auditService.recordAppAction(appId, fileId, AuditAction.CONFIRM);
        log.info("普通上传确认成功 appId={} fileId={} size={}", appId, fileId, file.getSize());
        return FileConverter.toVO(getById(file.getId()), bucketResolver);
    }

    @Override
    public FileVO getFile(Long appId, String fileId) {
        OsFile file = getByFileId(appId, fileId);
        if (file == null) {
            throw new BizException(ErrorCode.FILE_NOT_FOUND);
        }
        return FileConverter.toVO(file, bucketResolver);
    }

    @Override
    public FileVO getByBizKey(Long appId, String bizKey) {
        OsFile file = findAvailableByBizKey(appId, bizKey);
        if (file == null) {
            throw new BizException(ErrorCode.FILE_NOT_FOUND);
        }
        return FileConverter.toVO(file, bucketResolver);
    }

    @Override
    public DownloadUrlVO downloadUrl(Long appId, String fileId, DownloadUrlQueryDTO query) {
        OsFile file = requireAvailable(appId, fileId);
        DownloadUrlVO vo = new DownloadUrlVO();
        if (FileVisibility.isPublic(file.getVisibility())) {
            vo.setUrl(bucketResolver.publicUrlOf(file.getObjectKey()));
            vo.setExpiresAt(null);
        } else {
            long ttl = resolveTtl(query.getExpires());
            vo.setUrl(minioGateway.presignGet(bucketOf(file), file.getObjectKey(),
                    contentDisposition(query.getDisposition(), file.getFileName()), ttl));
            vo.setExpiresAt(LocalDateTime.now().plusSeconds(ttl));
        }
        auditService.recordAppAction(appId, fileId, AuditAction.DOWNLOAD_URL,
                query.getOperator(), query.getBizTraceId());
        log.info("下载 URL 已签发 appId={} fileId={} public={}", appId, fileId,
                FileVisibility.isPublic(file.getVisibility()));
        return vo;
    }

    @Override
    public BatchDownloadUrlVO downloadUrls(Long appId, BatchDownloadUrlDTO dto) {
        List<OsFile> found = list(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getAppId, appId)
                .in(OsFile::getFileId, dto.getFileIds()));
        Map<String, OsFile> byFileId = new HashMap<>(found.size());
        for (OsFile file : found) {
            byFileId.put(file.getFileId(), file);
        }
        for (String fileId : dto.getFileIds()) {
            requireAvailable(byFileId.get(fileId));
        }
        long ttl = resolveTtl(dto.getExpires());
        LocalDateTime expiresAt = LocalDateTime.now().plusSeconds(ttl);
        List<DownloadUrlItemVO> items = new ArrayList<>(dto.getFileIds().size());
        for (String fileId : dto.getFileIds()) {
            OsFile file = byFileId.get(fileId);
            DownloadUrlItemVO item = new DownloadUrlItemVO();
            item.setFileId(fileId);
            if (FileVisibility.isPublic(file.getVisibility())) {
                item.setUrl(bucketResolver.publicUrlOf(file.getObjectKey()));
                item.setExpiresAt(null);
            } else {
                item.setUrl(minioGateway.presignGet(bucketOf(file), file.getObjectKey(),
                        contentDisposition(dto.getDisposition(), file.getFileName()), ttl));
                item.setExpiresAt(expiresAt);
            }
            items.add(item);
        }
        auditService.recordAppAction(appId, null, AuditAction.BATCH_DOWNLOAD_URL,
                dto.getOperator(), dto.getBizTraceId());
        BatchDownloadUrlVO vo = new BatchDownloadUrlVO();
        vo.setItems(items);
        log.info("批量下载 URL 已签发 appId={} count={}", appId, items.size());
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long appId, String fileId) {
        OsFile file = getByFileId(appId, fileId);
        if (file == null) {
            throw new BizException(ErrorCode.FILE_NOT_FOUND);
        }
        if (Integer.valueOf(FileStatus.DELETED).equals(file.getStatus())) {
            return;
        }
        if (!Integer.valueOf(FileStatus.AVAILABLE).equals(file.getStatus())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "当前状态不允许删除");
        }
        int updated = getBaseMapper().update(null, Wrappers.<OsFile>lambdaUpdate()
                .eq(OsFile::getId, file.getId())
                .eq(OsFile::getStatus, FileStatus.AVAILABLE)
                .set(OsFile::getStatus, FileStatus.DELETED)
                .set(OsFile::getDeleteTime, LocalDateTime.now()));
        if (updated != 1) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "当前状态不允许删除");
        }
        quotaService.releaseUsed(appId, file.getSize(), FILES_PER_UPLOAD);
        objectService.decrementRefCount(bucketOf(file), file.getObjectKey());
        if (FileVisibility.isPublic(file.getVisibility())) {
            objectService.purgeIfUnreferenced(bucketOf(file), file.getObjectKey());
        }
        auditService.recordAppAction(appId, fileId, AuditAction.DELETE);
        log.info("文件已软删 appId={} fileId={}", appId, fileId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileVO restore(Long appId, String fileId) {
        OsFile file = getByFileId(appId, fileId);
        if (file == null) {
            throw new BizException(ErrorCode.FILE_NOT_FOUND);
        }
        if (Integer.valueOf(FileStatus.AVAILABLE).equals(file.getStatus())) {
            return FileConverter.toVO(file, bucketResolver);
        }
        if (!Integer.valueOf(FileStatus.DELETED).equals(file.getStatus())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "当前状态不允许恢复");
        }
        if (FileVisibility.isPublic(file.getVisibility())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "公开文件删除后对象已回收，无法恢复");
        }
        LocalDateTime deleteTime = file.getDeleteTime();
        LocalDateTime deadline = LocalDateTime.now().minusDays(osProperties.getRecycle().getRetentionDays());
        if (deleteTime == null || deleteTime.isBefore(deadline)) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "已超过回收站保留期，无法恢复");
        }
        quotaService.occupyDirect(appId, file.getSize(), FILES_PER_UPLOAD);
        int updated;
        try {
            updated = getBaseMapper().update(null, Wrappers.<OsFile>lambdaUpdate()
                    .eq(OsFile::getId, file.getId())
                    .eq(OsFile::getStatus, FileStatus.DELETED)
                    .set(OsFile::getStatus, FileStatus.AVAILABLE)
                    .set(OsFile::getDeleteTime, null));
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "bizKey 已被其他文件占用，无法恢复");
        }
        if (updated != 1) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "文件状态已变更，请重试");
        }
        objectService.incrementRefCount(bucketOf(file), file.getObjectKey());
        auditService.recordAppAction(appId, fileId, AuditAction.RESTORE);
        log.info("文件已恢复 appId={} fileId={}", appId, fileId);
        return FileConverter.toVO(getById(file.getId()), bucketResolver);
    }

    @Override
    public OsFile getByFileId(Long appId, String fileId) {
        return getBaseMapper().selectOne(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getFileId, fileId)
                .eq(OsFile::getAppId, appId));
    }

    @Override
    public OsFile getByFileId(String fileId) {
        return getBaseMapper().selectOne(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getFileId, fileId));
    }

    @Override
    public PageResult<FileAdminVO> pageFiles(FileQueryDTO query) {
        Page<OsFile> result = page(new Page<>(query.getPageNo(), query.getPageSize()),
                Wrappers.<OsFile>lambdaQuery()
                        .eq(query.getAppId() != null, OsFile::getAppId, query.getAppId())
                        .eq(query.getStatus() != null, OsFile::getStatus, query.getStatus())
                        .eq(StringUtils.hasText(query.getFileId()), OsFile::getFileId, query.getFileId())
                        .eq(StringUtils.hasText(query.getBizKey()), OsFile::getBizKey, query.getBizKey())
                        .likeRight(StringUtils.hasText(query.getFileNamePrefix()),
                                OsFile::getFileName, query.getFileNamePrefix())
                        .ge(query.getStartTime() != null, OsFile::getCreateTime, query.getStartTime())
                        .le(query.getEndTime() != null, OsFile::getCreateTime, query.getEndTime())
                        .orderByDesc(OsFile::getCreateTime));
        List<FileAdminVO> list = result.getRecords().stream()
                .map(file -> FileConverter.toAdminVO(file, bucketResolver)).toList();
        return PageResult.of(list, result.getTotal(), query.getPageNo(), query.getPageSize());
    }

    @Override
    public OsFile findAvailableByBizKey(Long appId, String bizKey) {
        return getBaseMapper().selectOne(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getAppId, appId)
                .eq(OsFile::getBizKey, bizKey)
                .eq(OsFile::getStatus, FileStatus.AVAILABLE));
    }

    @Override
    public OsFile findAvailableBySha256(Long appId, String sha256, Long size, Integer visibility) {
        return getBaseMapper().selectOne(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getAppId, appId)
                .eq(OsFile::getStatus, FileStatus.AVAILABLE)
                .eq(OsFile::getVisibility, visibility)
                .eq(OsFile::getSha256, sha256)
                .eq(OsFile::getSize, size)
                .last("LIMIT 1"));
    }

    @Override
    public boolean transitionStatus(String fileId, int expectedStatus, int targetStatus) {
        return getBaseMapper().update(null, Wrappers.<OsFile>lambdaUpdate()
                .eq(OsFile::getFileId, fileId)
                .eq(OsFile::getStatus, expectedStatus)
                .set(OsFile::getStatus, targetStatus)) == 1;
    }

    @Override
    public List<OsFile> findExpiredPending(LocalDateTime cutoff, int limit) {
        return getBaseMapper().selectList(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getStatus, FileStatus.PENDING)
                .lt(OsFile::getUpdateTime, cutoff)
                .orderByAsc(OsFile::getUpdateTime)
                .last("LIMIT " + limit));
    }

    @Override
    public List<OsFile> findStuckCompleting(LocalDateTime cutoff, int limit) {
        return getBaseMapper().selectList(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getStatus, FileStatus.COMPLETING)
                .lt(OsFile::getUpdateTime, cutoff)
                .orderByAsc(OsFile::getUpdateTime)
                .last("LIMIT " + limit));
    }

    @Override
    public List<OsFile> listAvailableAfter(Long lastId, int limit) {
        return getBaseMapper().selectList(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getStatus, FileStatus.AVAILABLE)
                .gt(OsFile::getId, lastId)
                .orderByAsc(OsFile::getId)
                .last("LIMIT " + limit));
    }

    @Override
    public List<OsFile> sampleAvailable(int limit) {
        return getBaseMapper().selectList(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getStatus, FileStatus.AVAILABLE)
                .last("ORDER BY RAND() LIMIT " + limit));
    }

    @Override
    public String objectKeyOf(Long appId, String fileId, Integer visibility) {
        return buildObjectKey(appId, fileId, FileVisibility.normalize(visibility));
    }

    private void validateRequest(OsApp app, PresignUploadDTO dto) {
        if (dto.getSize() > app.getMaxFileSize() || dto.getSize() > MAX_FILE_SIZE_LIMIT_BYTES) {
            throw new BizException(ErrorCode.FILE_TOO_LARGE);
        }
        if (!appService.isContentTypeAllowed(app.getId(), dto.getContentType())) {
            throw new BizException(ErrorCode.TYPE_NOT_ALLOWED);
        }
        if (dto.getSize() > app.getMultipartThreshold()) {
            throw new BizException(ErrorCode.SIZE_CHANNEL_MISMATCH, "文件超过普通上传阈值，请使用分片上传");
        }
    }

    private PresignUploadVO reuseByBizKey(OsApp app, PresignUploadDTO dto, String sha256, int visibility) {
        OsFile existing = getBaseMapper().selectOne(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getAppId, app.getId())
                .eq(OsFile::getBizKey, dto.getBizKey())
                .notIn(OsFile::getStatus, FileStatus.DELETED, FileStatus.EXPIRED,
                        FileStatus.ABORTED, FileStatus.FAILED));
        if (existing == null) {
            return null;
        }
        if (!Integer.valueOf(visibility).equals(existing.getVisibility())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "bizKey 已存在其他可见性的文件，须先删除后再上传");
        }
        if (Integer.valueOf(FileStatus.AVAILABLE).equals(existing.getStatus())) {
            if (sizeAndSha256Match(existing, dto.getSize(), sha256)) {
                return buildVO(existing.getFileId(), false, null, null);
            }
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "bizKey 已存在可用文件，须先删除后再上传");
        }
        if (!Integer.valueOf(FileStatus.PENDING).equals(existing.getStatus())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "bizKey 存在进行中的上传会话，请使用分片接口续传");
        }
        if (sizeAndSha256Match(existing, dto.getSize(), sha256)) {
            String url = minioGateway.presignPut(bucketOf(existing), existing.getObjectKey(),
                    existing.getContentType(), putTtlSeconds());
            auditService.recordAppAction(app.getId(), existing.getFileId(), AuditAction.PRESIGN_UPLOAD);
            return buildVO(existing.getFileId(), false, url, existing.getContentType());
        }
        int aborted = getBaseMapper().update(null, Wrappers.<OsFile>lambdaUpdate()
                .eq(OsFile::getId, existing.getId())
                .eq(OsFile::getStatus, FileStatus.PENDING)
                .set(OsFile::getStatus, FileStatus.ABORTED));
        if (aborted != 1) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "bizKey 状态已变更，请重试");
        }
        quotaService.releaseReserved(app.getId(), existing.getSize(), FILES_PER_UPLOAD);
        log.info("bizKey 旧会话已废止 appId={} fileId={}", app.getId(), existing.getFileId());
        return null;
    }

    private PresignUploadVO instantHit(OsApp app, PresignUploadDTO dto, String sha256, int visibility) {
        OsFile source = getBaseMapper().selectOne(Wrappers.<OsFile>lambdaQuery()
                .eq(OsFile::getAppId, app.getId())
                .eq(OsFile::getStatus, FileStatus.AVAILABLE)
                .eq(OsFile::getVisibility, visibility)
                .eq(OsFile::getSha256, sha256)
                .eq(OsFile::getSize, dto.getSize())
                .last("LIMIT 1"));
        if (source == null) {
            return null;
        }
        String fileId = UuidV7.generate();
        objectService.incrementRefCount(bucketOf(source), source.getObjectKey());
        quotaService.occupyDirect(app.getId(), dto.getSize(), FILES_PER_UPLOAD);
        OsFile file = buildFile(app, fileId, dto, sha256, FileStatus.AVAILABLE, source.getObjectKey(), visibility);
        save(file);
        auditService.recordAppAction(app.getId(), fileId, AuditAction.INSTANT_HIT);
        log.info("秒传命中 appId={} fileId={} sourceObject={}", app.getId(), fileId, source.getObjectKey());
        return buildVO(fileId, true, null, null);
    }

    private PresignUploadVO createPendingUpload(OsApp app, PresignUploadDTO dto, String sha256, int visibility) {
        String fileId = UuidV7.generate();
        String objectKey = buildObjectKey(app.getId(), fileId, visibility);
        quotaService.reserve(app.getId(), dto.getSize(), FILES_PER_UPLOAD);
        OsFile file = buildFile(app, fileId, dto, sha256, FileStatus.PENDING, objectKey, visibility);
        try {
            save(file);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "bizKey 并发冲突，请重试");
        }
        String url = minioGateway.presignPut(bucketResolver.of(FileVisibility.PUBLIC == visibility), objectKey,
                dto.getContentType(), putTtlSeconds());
        auditService.recordAppAction(app.getId(), fileId, AuditAction.PRESIGN_UPLOAD);
        log.info("普通上传预签名 appId={} fileId={} size={}", app.getId(), fileId, dto.getSize());
        return buildVO(fileId, false, url, dto.getContentType());
    }

    private OsFile buildFile(OsApp app, String fileId, PresignUploadDTO dto, String sha256,
                             int status, String objectKey, int visibility) {
        OsFile file = new OsFile();
        file.setFileId(fileId);
        file.setAppId(app.getId());
        file.setBizKey(dto.getBizKey());
        file.setObjectKey(objectKey);
        file.setFileName(dto.getFileName().trim());
        file.setContentType(dto.getContentType().trim());
        file.setSize(dto.getSize());
        file.setSha256(sha256);
        file.setVisibility(visibility);
        file.setStatus(status);
        return file;
    }

    private String buildObjectKey(Long appId, String fileId, int visibility) {
        String shard = fileId.substring(0, 2);
        return FileVisibility.PUBLIC == visibility
                ? shard + "/" + fileId
                : appId + "/" + shard + "/" + fileId;
    }

    private PresignUploadVO buildVO(String fileId, boolean instant, String uploadUrl, String contentType) {
        PresignUploadVO vo = new PresignUploadVO();
        vo.setFileId(fileId);
        vo.setInstant(instant);
        vo.setUploadUrl(uploadUrl);
        if (uploadUrl == null) {
            vo.setHeaders(Map.of());
            vo.setExpiresAt(null);
        } else {
            vo.setHeaders(Map.of(HEADER_CONTENT_TYPE, contentType));
            vo.setExpiresAt(LocalDateTime.now().plusSeconds(putTtlSeconds()));
        }
        return vo;
    }

    private boolean sizeAndSha256Match(OsFile existing, Long size, String sha256) {
        if (!existing.getSize().equals(size)) {
            return false;
        }
        return existing.getSha256() == null || sha256 == null || existing.getSha256().equals(sha256);
    }

    private boolean contentTypeCompatible(String declared, String actual) {
        if (actual == null || actual.isBlank()) {
            return true;
        }
        return baseType(actual).equalsIgnoreCase(baseType(declared));
    }

    private String baseType(String contentType) {
        int index = contentType.indexOf(';');
        return (index < 0 ? contentType : contentType.substring(0, index)).trim();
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

    private long putTtlSeconds() {
        return osProperties.getPresign().getPutTtlSeconds();
    }

    private long resolveTtl(Integer expires) {
        return expires == null ? osProperties.getPresign().getGetTtlSeconds() : expires;
    }

    private OsFile requireAvailable(Long appId, String fileId) {
        OsFile file = getByFileId(appId, fileId);
        return requireAvailable(file);
    }

    private String bucketOf(OsFile file) {
        return bucketResolver.of(FileVisibility.isPublic(file.getVisibility()));
    }

    private OsFile requireAvailable(OsFile file) {
        if (file == null) {
            throw new BizException(ErrorCode.FILE_NOT_FOUND);
        }
        if (!Integer.valueOf(FileStatus.AVAILABLE).equals(file.getStatus())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "文件当前状态不允许该操作");
        }
        return file;
    }

    private String contentDisposition(String disposition, String fileName) {
        if (DISPOSITION_ATTACHMENT.equals(disposition)) {
            return DISPOSITION_ATTACHMENT + ATTACHMENT_PREFIX + encodeRfc5987(fileName);
        }
        return DISPOSITION_INLINE;
    }

    private String encodeRfc5987(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
