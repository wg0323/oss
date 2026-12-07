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
import com.osplatform.platform.file.entity.OsFile;
import com.osplatform.platform.file.service.FileService;
import com.osplatform.platform.file.service.ObjectService;
import com.osplatform.platform.file.vo.FileVO;
import com.osplatform.platform.framework.infra.storage.BucketResolver;
import com.osplatform.platform.framework.infra.storage.MinioGateway;
import com.osplatform.platform.quota.service.QuotaService;
import com.osplatform.platform.upload.constant.SessionStatus;
import com.osplatform.platform.upload.dto.CompleteDTO;
import com.osplatform.platform.upload.dto.MultipartInitDTO;
import com.osplatform.platform.upload.dto.PartETagDTO;
import com.osplatform.platform.upload.dto.PartsPresignDTO;
import com.osplatform.platform.upload.entity.OsUploadSession;
import com.osplatform.platform.upload.entity.PartInfo;
import com.osplatform.platform.upload.service.UploadPartService;
import com.osplatform.platform.upload.service.UploadSessionService;
import com.osplatform.platform.upload.vo.InitVO;
import com.osplatform.platform.upload.vo.PartUrlVO;
import com.osplatform.platform.upload.vo.PartsViewVO;
import io.minio.StatObjectResponse;
import io.minio.messages.Part;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 分片上传编排：通道校验、requestId 幂等、bizKey 分支、秒传、分片签发、
 * ListParts 差异核对、complete 状态机与 abort/清理。
 *
 * @author os-platform
 */
class UploadServiceImplTest {

    private static final long MIB = 1024L * 1024;

    private static final long GIB = 1024L * MIB;

    private static final long APP_ID = 1L;

    private static final String FILE_ID = "f-1";

    private static final String OBJECT_KEY = "1/f-/f-1";

    private static final String PRIVATE_BUCKET = "os-platform";

    private static final String SHA = "415c6f4fdf8e3634c9135f53d81b907b7db16e0e19bd34df6ddb61e5ede7b5ac";

    private AppService appService;

    private FileService fileService;

    private UploadSessionService sessionService;

    private UploadPartService partService;

    private QuotaService quotaService;

    private ObjectService objectService;

    private AuditService auditService;

    private MinioGateway minioGateway;

    private BucketResolver bucketResolver;

    private UploadServiceImpl uploadService;

    @BeforeEach
    void setUp() {
        appService = mock(AppService.class);
        fileService = mock(FileService.class);
        sessionService = mock(UploadSessionService.class);
        partService = mock(UploadPartService.class);
        quotaService = mock(QuotaService.class);
        objectService = mock(ObjectService.class);
        auditService = mock(AuditService.class);
        minioGateway = mock(MinioGateway.class);
        bucketResolver = mock(BucketResolver.class);
        when(bucketResolver.of(anyBoolean())).thenReturn(PRIVATE_BUCKET);
        PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);
        when(txManager.getTransaction(any(TransactionDefinition.class))).thenReturn(mock(TransactionStatus.class));
        uploadService = new UploadServiceImpl(appService, fileService, sessionService, partService,
                quotaService, objectService, auditService, minioGateway, bucketResolver, new OsProperties(),
                new TransactionTemplate(txManager));
        when(appService.getById(APP_ID)).thenReturn(app());
        when(appService.isContentTypeAllowed(eq(APP_ID), anyString())).thenReturn(true);
        when(fileService.objectKeyOf(eq(APP_ID), anyString(), any())).thenReturn("1/01/obj-key");
        when(fileService.save(any(OsFile.class))).thenReturn(true);
        when(sessionService.save(any(OsUploadSession.class))).thenReturn(true);
        when(minioGateway.createMultipart(anyString(), anyString(), anyString())).thenReturn("up-1");
    }

    @Test
    void initRejectsSizeNotAboveMultipartThreshold() {
        MultipartInitDTO dto = dto();
        dto.setSize(8 * MIB);

        assertThatThrownBy(() -> uploadService.init(APP_ID, dto))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SIZE_CHANNEL_MISMATCH);
    }

    @Test
    void initRejectsContentTypeNotAllowed() {
        when(appService.isContentTypeAllowed(eq(APP_ID), anyString())).thenReturn(false);

        assertThatThrownBy(() -> uploadService.init(APP_ID, dto()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TYPE_NOT_ALLOWED);
    }

    @Test
    void initRejectsSizeAboveMaxFileSize() {
        MultipartInitDTO dto = dto();
        dto.setSize(101 * MIB);

        assertThatThrownBy(() -> uploadService.init(APP_ID, dto))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FILE_TOO_LARGE);
    }

    @Test
    void initCreatesSessionAndReservesQuota() {
        InitVO vo = uploadService.init(APP_ID, dto());

        assertThat(vo.getFileId()).hasSize(36);
        assertThat(vo.getInstant()).isFalse();
        assertThat(vo.getUploadId()).isEqualTo("up-1");
        assertThat(vo.getPartSize()).isEqualTo((int) (8 * MIB));
        assertThat(vo.getPartCount()).isEqualTo(2);
        assertThat(vo.getExpireAt()).isNotNull();
        ArgumentCaptor<OsFile> fileCaptor = ArgumentCaptor.forClass(OsFile.class);
        verify(fileService).save(fileCaptor.capture());
        assertThat(fileCaptor.getValue().getStatus()).isEqualTo(2);
        assertThat(fileCaptor.getValue().getObjectKey()).isEqualTo("1/01/obj-key");
        ArgumentCaptor<OsUploadSession> sessionCaptor = ArgumentCaptor.forClass(OsUploadSession.class);
        verify(sessionService).save(sessionCaptor.capture());
        OsUploadSession session = sessionCaptor.getValue();
        assertThat(session.getUploadId()).isEqualTo("up-1");
        assertThat(session.getPartSize()).isEqualTo((int) (8 * MIB));
        assertThat(session.getPartCount()).isEqualTo(2);
        assertThat(session.getStatus()).isEqualTo(SessionStatus.ACTIVE);
        assertThat(session.getRequestId()).isEqualTo("req-1");
        verify(quotaService).reserve(APP_ID, 9 * MIB, 1);
        verify(auditService).recordAppAction(APP_ID, vo.getFileId(), AuditAction.MULTIPART_INIT);
    }

    @Test
    void initWithSameRequestIdAndParamsReturnsSameSession() {
        OsUploadSession session = activeSession("up-9", 2);
        when(sessionService.getByRequestId(APP_ID, "req-1")).thenReturn(session);
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 9 * MIB, null));
        Part firstPart = part(1, "e1", 8 * MIB);
        when(minioGateway.listPartsAll(anyString(), eq(OBJECT_KEY), eq("up-9"))).thenReturn(List.of(firstPart));

        InitVO vo = uploadService.init(APP_ID, dto());

        assertThat(vo.getFileId()).isEqualTo(FILE_ID);
        assertThat(vo.getUploadId()).isEqualTo("up-9");
        assertThat(vo.getUploadedParts()).hasSize(1);
        verify(minioGateway, never()).createMultipart(anyString(), anyString(), anyString());
        verify(sessionService).touch(eq(session.getId()), any(LocalDateTime.class));
    }

    @Test
    void initWithSameRequestIdButDifferentParamsConflicts() {
        OsUploadSession session = activeSession("up-9", 2);
        when(sessionService.getByRequestId(APP_ID, "req-1")).thenReturn(session);
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 10 * MIB, null));

        assertThatThrownBy(() -> uploadService.init(APP_ID, dto()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.IDEMPOTENCY_CONFLICT);
    }

    @Test
    void initWithBizKeyReusesActiveSession() {
        MultipartInitDTO dto = dto();
        dto.setBizKey("bk-1");
        OsUploadSession session = activeSession("up-9", 2);
        when(fileService.findAvailableByBizKey(APP_ID, "bk-1")).thenReturn(null);
        when(sessionService.getActiveByBizKey(APP_ID, "bk-1")).thenReturn(session);
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 9 * MIB, null));
        when(minioGateway.listPartsAll(anyString(), eq(OBJECT_KEY), eq("up-9"))).thenReturn(List.of());

        InitVO vo = uploadService.init(APP_ID, dto);

        assertThat(vo.getFileId()).isEqualTo(FILE_ID);
        assertThat(vo.getUploadId()).isEqualTo("up-9");
        verify(minioGateway, never()).createMultipart(anyString(), anyString(), anyString());
        verify(quotaService, never()).reserve(any(), anyLong(), anyLong());
    }

    @Test
    void initWithBizKeyMismatchAbortsOldSessionAndCreatesNew() {
        MultipartInitDTO dto = dto();
        dto.setBizKey("bk-1");
        OsUploadSession session = activeSession("up-9", 2);
        when(fileService.findAvailableByBizKey(APP_ID, "bk-1")).thenReturn(null);
        when(sessionService.getActiveByBizKey(APP_ID, "bk-1")).thenReturn(session);
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 10 * MIB, null));
        when(fileService.transitionStatus(FILE_ID, FileStatus.UPLOADING, FileStatus.ABORTED)).thenReturn(true);

        InitVO vo = uploadService.init(APP_ID, dto);

        verify(minioGateway).abortMultipart(anyString(), eq(OBJECT_KEY), eq("up-9"));
        verify(quotaService).releaseReserved(APP_ID, 10 * MIB, 1);
        verify(sessionService).transitionStatus(session.getId(), SessionStatus.ACTIVE, SessionStatus.ABORTED);
        verify(minioGateway).createMultipart(anyString(), anyString(), anyString());
        assertThat(vo.getUploadId()).isEqualTo("up-1");
    }

    @Test
    void initInstantHitCreatesAvailableFileAndCountsQuota() {
        when(appService.getById(APP_ID)).thenReturn(appWithInstant());
        MultipartInitDTO dto = dto();
        dto.setSha256(SHA);
        OsFile source = file(FileStatus.AVAILABLE, 9 * MIB, SHA);
        source.setObjectKey("1/00/source");
        when(fileService.findAvailableBySha256(eq(APP_ID), eq(SHA), eq(9 * MIB), any())).thenReturn(source);

        InitVO vo = uploadService.init(APP_ID, dto);

        assertThat(vo.getInstant()).isTrue();
        assertThat(vo.getUploadId()).isNull();
        verify(objectService).incrementRefCount(anyString(), eq("1/00/source"));
        verify(quotaService).occupyDirect(APP_ID, 9 * MIB, 1);
        verify(quotaService, never()).reserve(any(), anyLong(), anyLong());
        ArgumentCaptor<OsFile> captor = ArgumentCaptor.forClass(OsFile.class);
        verify(fileService).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(FileStatus.AVAILABLE);
        assertThat(captor.getValue().getObjectKey()).isEqualTo("1/00/source");
        verify(auditService).recordAppAction(APP_ID, vo.getFileId(), AuditAction.INSTANT_HIT);
        verify(minioGateway, never()).createMultipart(anyString(), anyString(), anyString());
    }

    @Test
    void presignPartsRejectsDuplicates() {
        stubActiveUpload();
        PartsPresignDTO dto = new PartsPresignDTO();
        dto.setPartNumbers(List.of(1, 1));

        assertThatThrownBy(() -> uploadService.presignParts(APP_ID, FILE_ID, dto))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
    }

    @Test
    void presignPartsRejectsOutOfRange() {
        stubActiveUpload();
        PartsPresignDTO dto = new PartsPresignDTO();
        dto.setPartNumbers(List.of(3));

        assertThatThrownBy(() -> uploadService.presignParts(APP_ID, FILE_ID, dto))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PART_RULE_VIOLATION);
    }

    @Test
    void presignPartsReturnsUrlsAndTouchesSession() {
        OsUploadSession session = stubActiveUpload();
        when(minioGateway.presignPart(anyString(), anyString(), anyString(), anyInt(), anyLong()))
                .thenReturn("http://part-url");
        PartsPresignDTO dto = new PartsPresignDTO();
        dto.setPartNumbers(List.of(1, 2));

        List<PartUrlVO> urls = uploadService.presignParts(APP_ID, FILE_ID, dto);

        assertThat(urls).hasSize(2);
        assertThat(urls.get(0).getUrl()).isEqualTo("http://part-url");
        verify(sessionService).touch(eq(session.getId()), any(LocalDateTime.class));
        verify(auditService).recordAppAction(APP_ID, FILE_ID, AuditAction.PARTS_PRESIGN);
    }

    @Test
    void listPartsComputesMissingNumbers() {
        OsUploadSession session = activeSession("up-9", 4);
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 9 * MIB, null));
        when(sessionService.getByFileId(FILE_ID)).thenReturn(session);
        Part firstPage = part(1, "e1", 8 * MIB);
        Part thirdPage = part(3, "e3", 8 * MIB);
        when(minioGateway.listPartsAll(anyString(), eq(OBJECT_KEY), eq("up-9"))).thenReturn(List.of(firstPage, thirdPage));

        PartsViewVO view = uploadService.listParts(APP_ID, FILE_ID);

        assertThat(view.getUploaded()).hasSize(2);
        assertThat(view.getUploaded().get(0).getEtag()).isEqualTo("e1");
        assertThat(view.getUploaded().get(1).getEtag()).isEqualTo("e3");
        assertThat(view.getMissing()).containsExactly(2, 4);
        assertThat(view.getPartCount()).isEqualTo(4);
    }

    @Test
    void completeReturnsAvailableFileIdempotently() {
        OsFile available = file(FileStatus.AVAILABLE, 9 * MIB, null);
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(available);

        FileVO vo = uploadService.complete(APP_ID, FILE_ID, completeDTO("e1", "e2"));

        assertThat(vo.getStatus()).isEqualTo("AVAILABLE");
        verifyNoInteractions(minioGateway);
    }

    @Test
    void completeRejectsWhenFileNotUploading() {
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.PENDING, 9 * MIB, null));
        when(sessionService.getByFileId(FILE_ID)).thenReturn(activeSession("up-9", 2));

        assertThatThrownBy(() -> uploadService.complete(APP_ID, FILE_ID, completeDTO("e1", "e2")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.STATUS_NOT_ALLOWED);
    }

    @Test
    void completeMismatchRollsBackAndReturnsDiffDetail() {
        stubUploadingFile();
        OsUploadSession session = activeSession("up-9", 2);
        when(sessionService.getByFileId(FILE_ID)).thenReturn(session);
        when(fileService.transitionStatus(FILE_ID, FileStatus.UPLOADING, FileStatus.COMPLETING)).thenReturn(true);
        when(fileService.transitionStatus(FILE_ID, FileStatus.COMPLETING, FileStatus.UPLOADING)).thenReturn(true);
        Part onlyPart = part(1, "e1", 8 * MIB);
        when(minioGateway.listPartsAll(anyString(), eq(OBJECT_KEY), eq("up-9"))).thenReturn(List.of(onlyPart));

        assertThatThrownBy(() -> uploadService.complete(APP_ID, FILE_ID, completeDTO("e1", "e2")))
                .isInstanceOf(BizException.class)
                .satisfies(ex -> {
                    BizException biz = (BizException) ex;
                    assertThat(biz.getErrorCode()).isEqualTo(ErrorCode.PART_MISMATCH);
                    Map<String, Object> data = (Map<String, Object>) biz.getData();
                    assertThat(data.get("unreported")).isEqualTo(List.of(2));
                    assertThat(data).doesNotContainKey("missing");
                });
        verify(fileService).transitionStatus(FILE_ID, FileStatus.COMPLETING, FileStatus.UPLOADING);
        verify(minioGateway, never()).completeMultipart(anyString(), anyString(), anyString(), any());
    }

    @Test
    void completeSuccessFinalizesFileQuotaAndObject() {
        stubUploadingFile();
        OsUploadSession session = activeSession("up-9", 2);
        when(sessionService.getByFileId(FILE_ID)).thenReturn(session);
        when(fileService.transitionStatus(FILE_ID, FileStatus.UPLOADING, FileStatus.COMPLETING)).thenReturn(true);
        when(fileService.transitionStatus(FILE_ID, FileStatus.COMPLETING, FileStatus.AVAILABLE)).thenReturn(true);
        List<Part> serverParts = List.of(part(1, "e1", 8 * MIB), part(2, "e2", MIB));
        when(minioGateway.listPartsAll(anyString(), eq(OBJECT_KEY), eq("up-9"))).thenReturn(serverParts);
        StatObjectResponse stat = mock(StatObjectResponse.class);
        when(stat.size()).thenReturn(9 * MIB);
        when(stat.etag()).thenReturn("\"final-etag\"");
        when(stat.contentType()).thenReturn("image/png");
        when(minioGateway.stat(anyString(), eq(OBJECT_KEY))).thenReturn(stat);
        OsFile available = file(FileStatus.AVAILABLE, 9 * MIB, null);
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 9 * MIB, null), available);

        FileVO vo = uploadService.complete(APP_ID, FILE_ID, completeDTO("e1", "e2"));

        assertThat(vo.getStatus()).isEqualTo("AVAILABLE");
        verify(minioGateway).completeMultipart(anyString(), eq(OBJECT_KEY), eq("up-9"), eq(serverParts));
        verify(sessionService).transitionStatus(session.getId(), SessionStatus.ACTIVE, SessionStatus.COMPLETED);
        verify(quotaService).convertReserved(APP_ID, 9 * MIB, 1);
        verify(objectService).createObject(anyString(), eq(OBJECT_KEY), any(), eq(9 * MIB),
                eq("final-etag"), eq("image/png"));
        ArgumentCaptor<List<PartInfo>> partsCaptor = ArgumentCaptor.forClass(List.class);
        verify(partService).replaceAll(eq(FILE_ID), partsCaptor.capture());
        assertThat(partsCaptor.getValue()).hasSize(2);
        verify(auditService).recordAppAction(APP_ID, FILE_ID, AuditAction.COMPLETE);
    }

    @Test
    void abortIsIdempotentWhenAlreadyAborted() {
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.ABORTED, 9 * MIB, null));

        uploadService.abort(APP_ID, FILE_ID, null);

        verifyNoInteractions(minioGateway);
        verify(quotaService, never()).releaseReserved(any(), anyLong(), anyLong());
    }

    @Test
    void abortTransitionsAndReleasesReservation() {
        stubUploadingFile();
        OsUploadSession session = activeSession("up-9", 2);
        when(sessionService.getByFileId(FILE_ID)).thenReturn(session);
        when(fileService.transitionStatus(FILE_ID, FileStatus.UPLOADING, FileStatus.ABORTED)).thenReturn(true);

        uploadService.abort(APP_ID, FILE_ID, null);

        verify(minioGateway).abortMultipart(anyString(), eq(OBJECT_KEY), eq("up-9"));
        verify(sessionService).transitionStatus(session.getId(), SessionStatus.ACTIVE, SessionStatus.ABORTED);
        verify(quotaService).releaseReserved(APP_ID, 9 * MIB, 1);
        verify(auditService).recordAppAction(APP_ID, FILE_ID, AuditAction.ABORT);
    }

    @Test
    void adminAbortReleasesReservationAndAudits() {
        OsUploadSession session = activeSession("up-9", 2);
        when(sessionService.getById(11L)).thenReturn(session);
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 9 * MIB, null));
        when(fileService.transitionStatus(FILE_ID, FileStatus.UPLOADING, FileStatus.ABORTED)).thenReturn(true);

        uploadService.adminAbort(11L, "confirm");

        verify(minioGateway).abortMultipart(anyString(), eq(OBJECT_KEY), eq("up-9"));
        verify(sessionService).transitionStatus(11L, SessionStatus.ACTIVE, SessionStatus.ABORTED);
        verify(quotaService).releaseReserved(APP_ID, 9 * MIB, 1);
        verify(auditService).recordAdminAction(APP_ID, AuditAction.ADMIN_SESSION_ABORT);
    }

    @Test
    void adminAbortIsIdempotentWhenSessionAlreadyAborted() {
        OsUploadSession session = activeSession("up-9", 2);
        session.setStatus(SessionStatus.ABORTED);
        when(sessionService.getById(11L)).thenReturn(session);
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 9 * MIB, null));

        uploadService.adminAbort(11L, "again");

        verifyNoInteractions(minioGateway);
        verify(quotaService, never()).releaseReserved(any(), anyLong(), anyLong());
    }

    @Test
    void adminAbortRejectsCompletedSession() {
        OsUploadSession session = activeSession("up-9", 2);
        session.setStatus(SessionStatus.COMPLETED);
        when(sessionService.getById(11L)).thenReturn(session);
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 9 * MIB, null));

        assertThatThrownBy(() -> uploadService.adminAbort(11L, "no"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.STATUS_NOT_ALLOWED);
    }

    @Test
    void adminAbortRejectsUnknownSession() {
        when(sessionService.getById(99L)).thenReturn(null);

        assertThatThrownBy(() -> uploadService.adminAbort(99L, "no"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.UPLOAD_SESSION_NOT_FOUND);
    }

    @Test
    void cleanupExpiresOverdueSession() {
        OsUploadSession session = activeSession("up-9", 2);
        session.setExpireAt(LocalDateTime.now().minusHours(1));
        when(fileService.findExpiredPending(any(LocalDateTime.class), eq(100))).thenReturn(List.of());
        when(sessionService.findExpired(any(LocalDateTime.class), eq(100))).thenReturn(List.of(session));
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 9 * MIB, null));
        when(fileService.transitionStatus(FILE_ID, FileStatus.UPLOADING, FileStatus.EXPIRED)).thenReturn(true);
        when(fileService.findStuckCompleting(any(LocalDateTime.class), eq(100))).thenReturn(List.of());

        uploadService.cleanupExpired();

        verify(minioGateway).abortMultipart(anyString(), eq(OBJECT_KEY), eq("up-9"));
        verify(sessionService).transitionStatus(session.getId(), SessionStatus.ACTIVE, SessionStatus.EXPIRED);
        verify(quotaService).releaseReserved(APP_ID, 9 * MIB, 1);
    }

    private OsUploadSession stubActiveUpload() {
        OsUploadSession session = activeSession("up-9", 2);
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 9 * MIB, null));
        when(sessionService.getByFileId(FILE_ID)).thenReturn(session);
        return session;
    }

    private void stubUploadingFile() {
        when(fileService.getByFileId(APP_ID, FILE_ID)).thenReturn(file(FileStatus.UPLOADING, 9 * MIB, null));
    }

    private OsApp app() {
        OsApp app = new OsApp();
        app.setId(APP_ID);
        app.setStatus(1);
        app.setQuotaBytes(10 * GIB);
        app.setQuotaFiles(1000L);
        app.setMaxFileSize(100 * MIB);
        app.setMultipartThreshold((int) (8 * MIB));
        app.setIsInstantUploadEnabled(0);
        app.setAllowedTypes("[\"image/*\"]");
        return app;
    }

    private OsApp appWithInstant() {
        OsApp app = app();
        app.setIsInstantUploadEnabled(1);
        return app;
    }

    private MultipartInitDTO dto() {
        MultipartInitDTO dto = new MultipartInitDTO();
        dto.setFileName("video.bin");
        dto.setSize(9 * MIB);
        dto.setContentType("image/png");
        dto.setRequestId("req-1");
        return dto;
    }

    private OsFile file(int status, long size, String sha256) {
        OsFile file = new OsFile();
        file.setFileId(FILE_ID);
        file.setAppId(APP_ID);
        file.setObjectKey(OBJECT_KEY);
        file.setFileName("video.bin");
        file.setContentType("image/png");
        file.setSize(size);
        file.setSha256(sha256);
        file.setVisibility(FileVisibility.PRIVATE);
        file.setStatus(status);
        return file;
    }

    private OsUploadSession activeSession(String uploadId, int partCount) {
        OsUploadSession session = new OsUploadSession();
        session.setId(11L);
        session.setAppId(APP_ID);
        session.setFileId(FILE_ID);
        session.setUploadId(uploadId);
        session.setPartSize((int) (8 * MIB));
        session.setPartCount(partCount);
        session.setStatus(SessionStatus.ACTIVE);
        session.setExpireAt(LocalDateTime.now().plusHours(24));
        session.setLastActivityTime(LocalDateTime.now());
        return session;
    }

    private Part part(int number, String etag, long size) {
        Part part = mock(Part.class);
        when(part.partNumber()).thenReturn(number);
        when(part.etag()).thenReturn(etag);
        when(part.partSize()).thenReturn(size);
        return part;
    }

    private CompleteDTO completeDTO(String etag1, String etag2) {
        CompleteDTO dto = new CompleteDTO();
        PartETagDTO first = new PartETagDTO();
        first.setPartNumber(1);
        first.setEtag(etag1);
        PartETagDTO second = new PartETagDTO();
        second.setPartNumber(2);
        second.setEtag(etag2);
        dto.setParts(List.of(first, second));
        return dto;
    }
}
