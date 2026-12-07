package com.osplatform.platform.upload.service.impl;

import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.service.AppService;
import com.osplatform.platform.audit.constant.AuditAction;
import com.osplatform.platform.audit.service.AuditService;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.framework.config.OsProperties;
import com.osplatform.platform.file.constant.FileStatus;
import com.osplatform.platform.file.constant.FileVisibility;
import com.osplatform.platform.file.converter.FileConverter;
import com.osplatform.platform.file.entity.OsFile;
import com.osplatform.platform.file.service.FileService;
import com.osplatform.platform.file.service.ObjectService;
import com.osplatform.platform.file.vo.FileVO;
import com.osplatform.platform.framework.infra.id.UuidV7;
import com.osplatform.platform.framework.infra.storage.BucketResolver;
import com.osplatform.platform.framework.infra.storage.MinioGateway;
import com.osplatform.platform.quota.service.QuotaService;
import com.osplatform.platform.upload.constant.SessionStatus;
import com.osplatform.platform.upload.dto.AbortDTO;
import com.osplatform.platform.upload.dto.CompleteDTO;
import com.osplatform.platform.upload.dto.MultipartInitDTO;
import com.osplatform.platform.upload.dto.PartETagDTO;
import com.osplatform.platform.upload.dto.PartsPresignDTO;
import com.osplatform.platform.upload.entity.OsUploadSession;
import com.osplatform.platform.upload.entity.PartInfo;
import com.osplatform.platform.upload.service.UploadPartService;
import com.osplatform.platform.upload.service.UploadService;
import com.osplatform.platform.upload.service.UploadSessionService;
import com.osplatform.platform.upload.support.PartSizePolicy;
import com.osplatform.platform.upload.vo.InitVO;
import com.osplatform.platform.upload.vo.PartUrlVO;
import com.osplatform.platform.upload.vo.PartsViewVO;
import com.osplatform.platform.upload.vo.UploadedPartVO;
import io.minio.StatObjectResponse;
import io.minio.messages.Part;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * 分片上传编排实现：事务边界按设计 §4.9，MinIO 调用在事务外，状态迁移全部条件更新。
 *
 * @author os-platform
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UploadServiceImpl implements UploadService {

    private static final long MIB = 1024L * 1024;

    private static final long GIB = 1024L * MIB;

    private static final long MAX_FILE_SIZE_LIMIT_BYTES = 5L * 1024 * GIB;

    private static final long MIN_PART_SIZE_BYTES = 5L * MIB;

    private static final long FILES_PER_UPLOAD = 1L;

    private static final int INSTANT_ENABLED = 1;

    private static final int CLEANUP_BATCH = 100;

    private static final long PENDING_GRACE_SECONDS = 300L;

    private static final long COMPLETING_STUCK_MINUTES = 60L;

    private final AppService appService;

    private final FileService fileService;

    private final UploadSessionService uploadSessionService;

    private final UploadPartService uploadPartService;

    private final QuotaService quotaService;

    private final ObjectService objectService;

    private final AuditService auditService;

    private final MinioGateway minioGateway;

    private final BucketResolver bucketResolver;

    private final OsProperties osProperties;

    private final TransactionTemplate transactionTemplate;

    @Override
    public InitVO init(Long appId, MultipartInitDTO dto) {
        OsApp app = appService.getById(appId);
        if (app == null) {
            throw new BizException(ErrorCode.APP_NOT_FOUND);
        }
        validateInitRequest(app, dto);
        int visibility = FileVisibility.parse(dto.getVisibility());
        String sha256 = dto.getSha256();
        OsUploadSession byRequest = uploadSessionService.getByRequestId(appId, dto.getRequestId());
        if (byRequest != null) {
            OsFile file = fileService.getByFileId(appId, byRequest.getFileId());
            if (file != null && sameParams(file, dto)) {
                return buildReuse(byRequest, file);
            }
            throw new BizException(ErrorCode.IDEMPOTENCY_CONFLICT, "requestId 已用于不同参数的请求");
        }
        if (dto.getBizKey() != null) {
            InitVO reused = reuseByBizKey(app, dto, sha256, visibility);
            if (reused != null) {
                return reused;
            }
        }
        if (sha256 != null && Integer.valueOf(INSTANT_ENABLED).equals(app.getIsInstantUploadEnabled())) {
            InitVO instant = instantHit(app, dto, sha256, visibility);
            if (instant != null) {
                return instant;
            }
        }
        return createSession(app, dto, sha256, visibility);
    }

    @Override
    public List<PartUrlVO> presignParts(Long appId, String fileId, PartsPresignDTO dto) {
        OsFile file = fileService.getByFileId(appId, fileId);
        if (file == null) {
            throw new BizException(ErrorCode.FILE_NOT_FOUND);
        }
        OsUploadSession session = requireActiveSession(fileId);
        List<Integer> numbers = dto.getPartNumbers();
        Set<Integer> distinct = new HashSet<>(numbers);
        if (distinct.size() != numbers.size()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "partNumbers 不能重复");
        }
        for (Integer number : numbers) {
            if (number < 1 || number > session.getPartCount()) {
                throw new BizException(ErrorCode.PART_RULE_VIOLATION, "分片号超出范围: " + number);
            }
        }
        long ttl = osProperties.getPresign().getPartTtlSeconds();
        LocalDateTime expiresAt = LocalDateTime.now().plusSeconds(ttl);
        List<PartUrlVO> result = new ArrayList<>(numbers.size());
        for (Integer number : numbers) {
            String url = minioGateway.presignPart(bucketOf(file), file.getObjectKey(),
                    session.getUploadId(), number, ttl);
            PartUrlVO vo = new PartUrlVO();
            vo.setPartNumber(number);
            vo.setUrl(url);
            vo.setExpiresAt(expiresAt);
            result.add(vo);
        }
        uploadSessionService.touch(session.getId(), sessionExpireAt());
        auditService.recordAppAction(appId, fileId, AuditAction.PARTS_PRESIGN);
        return result;
    }

    @Override
    public PartsViewVO listParts(Long appId, String fileId) {
        OsFile file = fileService.getByFileId(appId, fileId);
        if (file == null) {
            throw new BizException(ErrorCode.FILE_NOT_FOUND);
        }
        OsUploadSession session = requireActiveSession(fileId);
        List<Part> serverParts = minioGateway.listPartsAll(bucketOf(file), file.getObjectKey(),
                session.getUploadId());
        PartsViewVO vo = new PartsViewVO();
        vo.setUploadId(session.getUploadId());
        vo.setPartSize(session.getPartSize());
        vo.setPartCount(session.getPartCount());
        vo.setUploaded(toUploadedParts(serverParts));
        vo.setMissing(computeMissing(session.getPartCount(), serverParts));
        return vo;
    }

    @Override
    public FileVO complete(Long appId, String fileId, CompleteDTO dto) {
        OsFile file = fileService.getByFileId(appId, fileId);
        if (file == null) {
            throw new BizException(ErrorCode.FILE_NOT_FOUND);
        }
        if (Integer.valueOf(FileStatus.AVAILABLE).equals(file.getStatus())) {
            return FileConverter.toVO(file, bucketResolver);
        }
        OsUploadSession session = uploadSessionService.getByFileId(fileId);
        if (session == null) {
            throw new BizException(ErrorCode.UPLOAD_SESSION_NOT_FOUND);
        }
        if (!Integer.valueOf(FileStatus.UPLOADING).equals(file.getStatus())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "当前状态不允许完成上传");
        }
        validateClientParts(session, dto);
        if (!fileService.transitionStatus(fileId, FileStatus.UPLOADING, FileStatus.COMPLETING)) {
            OsFile current = fileService.getByFileId(appId, fileId);
            if (current != null && Integer.valueOf(FileStatus.AVAILABLE).equals(current.getStatus())) {
                return FileConverter.toVO(current, bucketResolver);
            }
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "上传正在处理中，请稍后确认");
        }
        List<Part> serverParts;
        try {
            serverParts = minioGateway.listPartsAll(bucketOf(file), file.getObjectKey(), session.getUploadId());
        } catch (BizException ex) {
            rollbackCompleting(fileId);
            throw ex;
        }
        Map<String, Object> diff = diffParts(session, dto, serverParts);
        if (!diff.isEmpty()) {
            rollbackCompleting(fileId);
            throw new BizException(ErrorCode.PART_MISMATCH, "分片核对不一致", diff);
        }
        try {
            minioGateway.completeMultipart(bucketOf(file), file.getObjectKey(), session.getUploadId(), serverParts);
        } catch (BizException ex) {
            rollbackCompleting(fileId);
            throw ex;
        }
        StatObjectResponse stat = minioGateway.stat(bucketOf(file), file.getObjectKey());
        if (stat.size() != file.getSize() || !contentTypeCompatible(file.getContentType(), stat.contentType())) {
            throw new BizException(ErrorCode.MINIO_ERROR, "Complete 后 HEAD 校验未通过，已交由对账兜底");
        }
        finalizeAvailable(file, session, serverParts, stat);
        OsFile latest = fileService.getByFileId(appId, fileId);
        return FileConverter.toVO(latest == null ? file : latest, bucketResolver);
    }

    @Override
    public void abort(Long appId, String fileId, AbortDTO dto) {
        OsFile file = fileService.getByFileId(appId, fileId);
        if (file == null) {
            throw new BizException(ErrorCode.FILE_NOT_FOUND);
        }
        OsUploadSession session = uploadSessionService.getByFileId(fileId);
        boolean alreadyAborted = Integer.valueOf(FileStatus.ABORTED).equals(file.getStatus())
                || (session != null && Integer.valueOf(SessionStatus.ABORTED).equals(session.getStatus()));
        if (alreadyAborted) {
            return;
        }
        if (session == null) {
            throw new BizException(ErrorCode.UPLOAD_SESSION_NOT_FOUND);
        }
        if (!Integer.valueOf(FileStatus.UPLOADING).equals(file.getStatus())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "当前状态不允许放弃上传");
        }
        abortMinioQuietly(bucketOf(file), file.getObjectKey(), session.getUploadId());
        transactionTemplate.executeWithoutResult(status -> {
            if (!fileService.transitionStatus(fileId, FileStatus.UPLOADING, FileStatus.ABORTED)) {
                throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "当前状态不允许放弃上传");
            }
            uploadSessionService.transitionStatus(session.getId(), SessionStatus.ACTIVE, SessionStatus.ABORTED);
            quotaService.releaseReserved(appId, file.getSize(), FILES_PER_UPLOAD);
            auditService.recordAppAction(appId, fileId, AuditAction.ABORT);
        });
        log.info("分片上传已放弃 appId={} fileId={} reason={}", appId, fileId, dto == null ? null : dto.getReason());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminAbort(Long sessionId, String reason) {
        OsUploadSession session = uploadSessionService.getById(sessionId);
        if (session == null) {
            throw new BizException(ErrorCode.UPLOAD_SESSION_NOT_FOUND);
        }
        OsFile file = fileService.getByFileId(session.getAppId(), session.getFileId());
        boolean alreadyAborted = Integer.valueOf(SessionStatus.ABORTED).equals(session.getStatus())
                || (file != null && Integer.valueOf(FileStatus.ABORTED).equals(file.getStatus()));
        if (alreadyAborted) {
            return;
        }
        if (!Integer.valueOf(SessionStatus.ACTIVE).equals(session.getStatus())) {
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "仅进行中会话可放弃");
        }
        if (file != null) {
            abortMinioQuietly(bucketOf(file), file.getObjectKey(), session.getUploadId());
        }
        uploadSessionService.transitionStatus(sessionId, SessionStatus.ACTIVE, SessionStatus.ABORTED);
        if (file != null && fileService.transitionStatus(file.getFileId(), FileStatus.UPLOADING, FileStatus.ABORTED)) {
            quotaService.releaseReserved(session.getAppId(), file.getSize(), FILES_PER_UPLOAD);
        }
        auditService.recordAdminAction(session.getAppId(), AuditAction.ADMIN_SESSION_ABORT);
        log.info("管理端放弃上传会话 sessionId={} fileId={} reason={}", sessionId, session.getFileId(), reason);
    }

    @Override
    public void cleanupExpired() {
        int pending = expirePendingFiles();
        int sessions = expireSessions();
        int completing = recoverStuckCompleting();
        log.info("超时上传清理完成 pendingExpired={} sessionExpired={} completingRecovered={}",
                pending, sessions, completing);
    }

    private void validateInitRequest(OsApp app, MultipartInitDTO dto) {
        if (dto.getSize() > app.getMaxFileSize() || dto.getSize() > MAX_FILE_SIZE_LIMIT_BYTES) {
            throw new BizException(ErrorCode.FILE_TOO_LARGE);
        }
        if (!appService.isContentTypeAllowed(app.getId(), dto.getContentType())) {
            throw new BizException(ErrorCode.TYPE_NOT_ALLOWED);
        }
        if (dto.getSize() <= app.getMultipartThreshold()) {
            throw new BizException(ErrorCode.SIZE_CHANNEL_MISMATCH, "文件未超过普通上传阈值，请使用普通上传");
        }
    }

    private InitVO reuseByBizKey(OsApp app, MultipartInitDTO dto, String sha256, int visibility) {
        OsFile available = fileService.findAvailableByBizKey(app.getId(), dto.getBizKey());
        if (available != null) {
            if (!Integer.valueOf(visibility).equals(available.getVisibility())) {
                throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "bizKey 已存在其他可见性的文件，须先删除后再上传");
            }
            if (sizeAndSha256Match(available, dto.getSize(), sha256)) {
                return buildAvailableInit(app.getId(), available.getFileId());
            }
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "bizKey 已存在可用文件，须先删除后再上传");
        }
        OsUploadSession active = uploadSessionService.getActiveByBizKey(app.getId(), dto.getBizKey());
        if (active == null) {
            return null;
        }
        OsFile file = fileService.getByFileId(app.getId(), active.getFileId());
        if (file == null) {
            return null;
        }
        if (sizeAndSha256Match(file, dto.getSize(), sha256)) {
            return buildReuse(active, file);
        }
        abortOldSession(active, file, "bizKey 参数变更");
        return null;
    }

    private InitVO instantHit(OsApp app, MultipartInitDTO dto, String sha256, int visibility) {
        OsFile source = fileService.findAvailableBySha256(app.getId(), sha256, dto.getSize(), visibility);
        if (source == null) {
            return null;
        }
        String fileId = UuidV7.generate();
        String bucket = bucketOf(source);
        transactionTemplate.executeWithoutResult(status -> {
            objectService.incrementRefCount(bucket, source.getObjectKey());
            quotaService.occupyDirect(app.getId(), dto.getSize(), FILES_PER_UPLOAD);
            fileService.save(buildFile(app, fileId, dto, sha256, FileStatus.AVAILABLE, source.getObjectKey(), visibility));
            auditService.recordAppAction(app.getId(), fileId, AuditAction.INSTANT_HIT);
        });
        log.info("分片通道秒传命中 appId={} fileId={} sourceObject={}", app.getId(), fileId, source.getObjectKey());
        InitVO vo = new InitVO();
        vo.setFileId(fileId);
        vo.setInstant(true);
        vo.setUploadedParts(new ArrayList<>());
        return vo;
    }

    private InitVO createSession(OsApp app, MultipartInitDTO dto, String sha256, int visibility) {
        PartSizePolicy.PartSizeOption option = PartSizePolicy.compute(dto.getSize());
        String fileId = UuidV7.generate();
        String objectKey = fileService.objectKeyOf(app.getId(), fileId, visibility);
        String bucket = bucketResolver.of(FileVisibility.PUBLIC == visibility);
        String uploadId = minioGateway.createMultipart(bucket, objectKey, dto.getContentType());
        LocalDateTime expireAt = sessionExpireAt();
        try {
            transactionTemplate.executeWithoutResult(status -> {
                quotaService.reserve(app.getId(), dto.getSize(), FILES_PER_UPLOAD);
                fileService.save(buildFile(app, fileId, dto, sha256, FileStatus.UPLOADING, objectKey, visibility));
                OsUploadSession session = new OsUploadSession();
                session.setAppId(app.getId());
                session.setFileId(fileId);
                session.setUploadId(uploadId);
                session.setPartSize(option.partSizeBytes());
                session.setPartCount(option.partCount());
                session.setBizKey(dto.getBizKey());
                session.setRequestId(dto.getRequestId());
                session.setStatus(SessionStatus.ACTIVE);
                session.setExpireAt(expireAt);
                session.setLastActivityTime(LocalDateTime.now());
                uploadSessionService.save(session);
                auditService.recordAppAction(app.getId(), fileId, AuditAction.MULTIPART_INIT);
            });
        } catch (DuplicateKeyException ex) {
            abortMinioQuietly(bucket, objectKey, uploadId);
            throw new BizException(ErrorCode.IDEMPOTENCY_CONFLICT, "requestId 或 bizKey 并发冲突，请重试");
        } catch (RuntimeException ex) {
            abortMinioQuietly(bucket, objectKey, uploadId);
            throw ex;
        }
        log.info("分片上传已初始化 appId={} fileId={} partSize={} partCount={}",
                app.getId(), fileId, option.partSizeBytes(), option.partCount());
        InitVO vo = new InitVO();
        vo.setFileId(fileId);
        vo.setInstant(false);
        vo.setUploadId(uploadId);
        vo.setPartSize(option.partSizeBytes());
        vo.setPartCount(option.partCount());
        vo.setExpireAt(expireAt);
        vo.setUploadedParts(new ArrayList<>());
        return vo;
    }

    private InitVO buildReuse(OsUploadSession session, OsFile file) {
        if (!Integer.valueOf(SessionStatus.ACTIVE).equals(session.getStatus())) {
            if (Integer.valueOf(FileStatus.AVAILABLE).equals(file.getStatus())) {
                return buildAvailableInit(session.getAppId(), file.getFileId());
            }
            throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "requestId 对应会话已结束，请更换 requestId 重试");
        }
        List<Part> serverParts = minioGateway.listPartsAll(bucketOf(file), file.getObjectKey(),
                session.getUploadId());
        uploadSessionService.touch(session.getId(), sessionExpireAt());
        auditService.recordAppAction(session.getAppId(), session.getFileId(), AuditAction.MULTIPART_INIT);
        InitVO vo = new InitVO();
        vo.setFileId(session.getFileId());
        vo.setInstant(false);
        vo.setUploadId(session.getUploadId());
        vo.setPartSize(session.getPartSize());
        vo.setPartCount(session.getPartCount());
        vo.setExpireAt(sessionExpireAt());
        vo.setUploadedParts(toUploadedParts(serverParts));
        return vo;
    }

    private InitVO buildAvailableInit(Long appId, String fileId) {
        auditService.recordAppAction(appId, fileId, AuditAction.MULTIPART_INIT);
        InitVO vo = new InitVO();
        vo.setFileId(fileId);
        vo.setInstant(false);
        vo.setUploadedParts(new ArrayList<>());
        return vo;
    }

    private void abortOldSession(OsUploadSession session, OsFile file, String reason) {
        abortMinioQuietly(bucketOf(file), file.getObjectKey(), session.getUploadId());
        boolean migrated = fileService.transitionStatus(file.getFileId(), FileStatus.UPLOADING, FileStatus.ABORTED);
        uploadSessionService.transitionStatus(session.getId(), SessionStatus.ACTIVE, SessionStatus.ABORTED);
        if (migrated) {
            quotaService.releaseReserved(session.getAppId(), file.getSize(), FILES_PER_UPLOAD);
        }
        log.info("旧分片会话已废止 fileId={} reason={}", file.getFileId(), reason);
    }

    private OsUploadSession requireActiveSession(String fileId) {
        OsUploadSession session = uploadSessionService.getByFileId(fileId);
        if (session == null || !Integer.valueOf(SessionStatus.ACTIVE).equals(session.getStatus())) {
            throw new BizException(ErrorCode.UPLOAD_SESSION_NOT_FOUND);
        }
        return session;
    }

    private void validateClientParts(OsUploadSession session, CompleteDTO dto) {
        Set<Integer> seen = new HashSet<>();
        for (PartETagDTO part : dto.getParts()) {
            if (part.getPartNumber() > session.getPartCount()) {
                throw new BizException(ErrorCode.PART_RULE_VIOLATION, "分片号超出范围: " + part.getPartNumber());
            }
            if (!seen.add(part.getPartNumber())) {
                throw new BizException(ErrorCode.PARAM_INVALID, "parts 中存在重复 partNumber");
            }
        }
    }

    private Map<String, Object> diffParts(OsUploadSession session, CompleteDTO dto, List<Part> serverParts) {
        Map<String, Object> diff = new LinkedHashMap<>();
        Map<Integer, String> clientByNumber = new TreeMap<>();
        for (PartETagDTO part : dto.getParts()) {
            clientByNumber.put(part.getPartNumber(), stripQuotes(part.getEtag()));
        }
        if (clientByNumber.size() != session.getPartCount()) {
            diff.put("expectedPartCount", session.getPartCount());
            diff.put("reportedPartCount", clientByNumber.size());
        }
        Map<Integer, Part> serverByNumber = new HashMap<>();
        for (Part part : serverParts) {
            serverByNumber.put(part.partNumber(), part);
        }
        List<Integer> missing = new ArrayList<>();
        List<Integer> unreported = new ArrayList<>();
        List<Integer> tooSmall = new ArrayList<>();
        List<Map<String, Object>> etagMismatch = new ArrayList<>();
        for (Part server : serverParts) {
            int number = server.partNumber();
            String clientEtag = clientByNumber.get(number);
            if (clientEtag == null) {
                missing.add(number);
                continue;
            }
            if (!stripQuotes(server.etag()).equalsIgnoreCase(clientEtag)) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("partNumber", number);
                item.put("client", clientEtag);
                item.put("server", stripQuotes(server.etag()));
                etagMismatch.add(item);
            }
            if (number < session.getPartCount() && server.partSize() < MIN_PART_SIZE_BYTES) {
                tooSmall.add(number);
            }
        }
        for (Integer number : clientByNumber.keySet()) {
            if (!serverByNumber.containsKey(number)) {
                unreported.add(number);
            }
        }
        if (!missing.isEmpty()) {
            diff.put("missing", missing);
        }
        if (!unreported.isEmpty()) {
            diff.put("unreported", unreported);
        }
        if (!etagMismatch.isEmpty()) {
            diff.put("etagMismatch", etagMismatch);
        }
        if (!tooSmall.isEmpty()) {
            diff.put("tooSmall", tooSmall);
        }
        return diff;
    }

    private void finalizeAvailable(OsFile file, OsUploadSession session, List<Part> serverParts,
                                   StatObjectResponse stat) {
        transactionTemplate.executeWithoutResult(status -> {
            if (!fileService.transitionStatus(file.getFileId(), FileStatus.COMPLETING, FileStatus.AVAILABLE)) {
                throw new BizException(ErrorCode.STATUS_NOT_ALLOWED, "完成状态迁移失败");
            }
            uploadSessionService.transitionStatus(session.getId(), SessionStatus.ACTIVE, SessionStatus.COMPLETED);
            quotaService.convertReserved(file.getAppId(), file.getSize(), FILES_PER_UPLOAD);
            objectService.createObject(bucketOf(file), file.getObjectKey(), file.getSha256(), file.getSize(),
                    stripQuotes(stat.etag()), file.getContentType());
            uploadPartService.replaceAll(file.getFileId(), toPartInfos(serverParts));
            auditService.recordAppAction(file.getAppId(), file.getFileId(), AuditAction.COMPLETE);
        });
        log.info("分片上传完成 appId={} fileId={} size={}", file.getAppId(), file.getFileId(), file.getSize());
    }

    private void rollbackCompleting(String fileId) {
        if (!fileService.transitionStatus(fileId, FileStatus.COMPLETING, FileStatus.UPLOADING)) {
            log.warn("COMPLETING 回退 UPLOADING 未生效 fileId={}", fileId);
        }
    }

    private int expirePendingFiles() {
        long graceSeconds = osProperties.getPresign().getPutTtlSeconds() + PENDING_GRACE_SECONDS;
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(graceSeconds);
        int count = 0;
        for (OsFile file : fileService.findExpiredPending(cutoff, CLEANUP_BATCH)) {
            if (!fileService.transitionStatus(file.getFileId(), FileStatus.PENDING, FileStatus.EXPIRED)) {
                continue;
            }
            quotaService.releaseReserved(file.getAppId(), file.getSize(), FILES_PER_UPLOAD);
            count++;
        }
        return count;
    }

    private int expireSessions() {
        int count = 0;
        for (OsUploadSession session : uploadSessionService.findExpired(LocalDateTime.now(), CLEANUP_BATCH)) {
            OsFile file = fileService.getByFileId(session.getAppId(), session.getFileId());
            if (file == null) {
                uploadSessionService.transitionStatus(session.getId(), SessionStatus.ACTIVE, SessionStatus.EXPIRED);
                count++;
                continue;
            }
            abortMinioQuietly(bucketOf(file), file.getObjectKey(), session.getUploadId());
            boolean migrated = fileService.transitionStatus(file.getFileId(), FileStatus.UPLOADING, FileStatus.EXPIRED);
            uploadSessionService.transitionStatus(session.getId(), SessionStatus.ACTIVE, SessionStatus.EXPIRED);
            if (migrated) {
                quotaService.releaseReserved(session.getAppId(), file.getSize(), FILES_PER_UPLOAD);
            }
            count++;
        }
        return count;
    }

    private int recoverStuckCompleting() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(COMPLETING_STUCK_MINUTES);
        int count = 0;
        for (OsFile file : fileService.findStuckCompleting(cutoff, CLEANUP_BATCH)) {
            OsUploadSession session = uploadSessionService.getByFileId(file.getFileId());
            StatObjectResponse stat;
            try {
                stat = minioGateway.stat(bucketOf(file), file.getObjectKey());
            } catch (BizException ex) {
                fileService.transitionStatus(file.getFileId(), FileStatus.COMPLETING, FileStatus.UPLOADING);
                count++;
                continue;
            }
            if (stat.size() != file.getSize()) {
                fileService.transitionStatus(file.getFileId(), FileStatus.COMPLETING, FileStatus.UPLOADING);
                count++;
                continue;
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
                count++;
            } catch (RuntimeException ex) {
                log.warn("COMPLETING 兜底处理失败 fileId={}", file.getFileId(), ex);
            }
        }
        return count;
    }

    private OsFile buildFile(OsApp app, String fileId, MultipartInitDTO dto, String sha256,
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

    private List<UploadedPartVO> toUploadedParts(List<Part> serverParts) {
        List<Part> sorted = new ArrayList<>(serverParts);
        sorted.sort(Comparator.comparingInt(Part::partNumber));
        List<UploadedPartVO> uploaded = new ArrayList<>(sorted.size());
        for (Part part : sorted) {
            UploadedPartVO vo = new UploadedPartVO();
            vo.setPartNumber(part.partNumber());
            vo.setSize(part.partSize());
            vo.setEtag(stripQuotes(part.etag()));
            uploaded.add(vo);
        }
        return uploaded;
    }

    private List<Integer> computeMissing(Integer partCount, List<Part> serverParts) {
        Set<Integer> uploaded = new HashSet<>();
        for (Part part : serverParts) {
            uploaded.add(part.partNumber());
        }
        List<Integer> missing = new ArrayList<>();
        for (int number = 1; number <= partCount; number++) {
            if (!uploaded.contains(number)) {
                missing.add(number);
            }
        }
        return missing;
    }

    private List<PartInfo> toPartInfos(List<Part> serverParts) {
        List<PartInfo> infos = new ArrayList<>(serverParts.size());
        for (Part part : serverParts) {
            infos.add(new PartInfo(part.partNumber(), stripQuotes(part.etag()), part.partSize()));
        }
        return infos;
    }

    private boolean sameParams(OsFile file, MultipartInitDTO dto) {
        return file.getSize().equals(dto.getSize())
                && file.getFileName().equals(dto.getFileName().trim())
                && file.getContentType().equals(dto.getContentType().trim())
                && Integer.valueOf(FileVisibility.parse(dto.getVisibility())).equals(file.getVisibility())
                && Objects.equals(file.getSha256(), dto.getSha256());
    }

    private boolean sizeAndSha256Match(OsFile file, Long size, String sha256) {
        if (!file.getSize().equals(size)) {
            return false;
        }
        return file.getSha256() == null || sha256 == null || file.getSha256().equals(sha256);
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

    private LocalDateTime sessionExpireAt() {
        return LocalDateTime.now().plusHours(osProperties.getUpload().getSessionIdleHours());
    }

    private void abortMinioQuietly(String bucket, String objectKey, String uploadId) {
        try {
            minioGateway.abortMultipart(bucket, objectKey, uploadId);
        } catch (BizException ex) {
            log.warn("MinIO Abort 失败（由桶 ILM 兜底回收） bucket={} objectKey={}", bucket, objectKey, ex);
        }
    }

    private String bucketOf(OsFile file) {
        return bucketResolver.of(FileVisibility.isPublic(file.getVisibility()));
    }
}
