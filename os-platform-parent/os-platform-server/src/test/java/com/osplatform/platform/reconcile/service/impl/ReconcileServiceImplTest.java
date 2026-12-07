package com.osplatform.platform.reconcile.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.service.AppService;
import com.osplatform.platform.audit.constant.AuditAction;
import com.osplatform.platform.audit.service.AuditService;
import com.osplatform.platform.auth.service.SysUserService;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.framework.idempotent.CurrentUserProvider;
import com.osplatform.platform.file.constant.FileStatus;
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
import com.osplatform.platform.reconcile.dto.ReconcileHandleDTO;
import com.osplatform.platform.reconcile.entity.OsReconcileItem;
import com.osplatform.platform.reconcile.entity.ReconcileStat;
import com.osplatform.platform.reconcile.service.ReconcileItemService;
import com.osplatform.platform.reconcile.vo.ReconcileSummaryVO;
import com.osplatform.platform.upload.entity.OsUploadSession;
import com.osplatform.platform.upload.service.UploadSessionService;
import io.minio.StatObjectResponse;
import io.minio.messages.Item;
import io.minio.messages.Upload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 每日对账：六类检查、条目去重、COMPLETING 兜底、汇总与四类处置。
 *
 * @author os-platform
 */
class ReconcileServiceImplTest {

    private static final long APP_ID = 1L;

    private static final String FILE_ID = "f-1";

    private static final String OBJECT_KEY = "1/f-/f-1";

    private static final String PRIVATE_BUCKET = "os-platform";

    private AppService appService;

    private FileService fileService;

    private ObjectService objectService;

    private UploadSessionService uploadSessionService;

    private QuotaService quotaService;

    private AuditService auditService;

    private ReconcileItemService reconcileItemService;

    private SysUserService sysUserService;

    private MinioGateway minioGateway;

    private BucketResolver bucketResolver;

    private CurrentUserProvider currentUserProvider;

    private ReconcileServiceImpl reconcileService;

    @BeforeEach
    void setUp() {
        appService = mock(AppService.class);
        fileService = mock(FileService.class);
        objectService = mock(ObjectService.class);
        uploadSessionService = mock(UploadSessionService.class);
        quotaService = mock(QuotaService.class);
        auditService = mock(AuditService.class);
        reconcileItemService = mock(ReconcileItemService.class);
        sysUserService = mock(SysUserService.class);
        minioGateway = mock(MinioGateway.class);
        bucketResolver = mock(BucketResolver.class);
        when(bucketResolver.of(anyBoolean())).thenReturn(PRIVATE_BUCKET);
        currentUserProvider = mock(CurrentUserProvider.class);
        PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);
        when(txManager.getTransaction(any(TransactionDefinition.class))).thenReturn(mock(TransactionStatus.class));
        reconcileService = new ReconcileServiceImpl(appService, fileService, objectService,
                uploadSessionService, quotaService, auditService, reconcileItemService, sysUserService,
                minioGateway, bucketResolver, currentUserProvider, new TransactionTemplate(txManager),
                new ObjectMapper());
        when(reconcileItemService.save(any(OsReconcileItem.class))).thenReturn(true);
        stubEmptyChecks();
    }

    @Test
    void runDailyDetectsOrphanObject() {
        OsApp app = new OsApp();
        app.setId(APP_ID);
        when(appService.list()).thenReturn(List.of(app));
        when(objectService.listByKeyPrefix(anyString(), eq("1/"))).thenReturn(List.of());
        Item item = mock(Item.class);
        when(item.objectName()).thenReturn(OBJECT_KEY);
        when(item.size()).thenReturn(100L);
        when(minioGateway.listObjectsAll(anyString(), eq("1/"))).thenReturn(List.of(item));

        reconcileService.runDaily();

        OsReconcileItem saved = capturedSingleItem();
        assertThat(saved.getItemType()).isEqualTo(ReconcileItemType.ORPHAN_OBJECT);
        assertThat(saved.getItemKey()).isEqualTo(OBJECT_KEY);
        assertThat(saved.getAppId()).isEqualTo(APP_ID);
        assertThat(saved.getStatus()).isEqualTo(ReconcileItemStatus.PENDING);
        assertThat(saved.getDetail()).contains("MISSING");
    }

    @Test
    void runDailyDetectsGhostFile() {
        OsFile file = availableFile();
        when(fileService.listAvailableAfter(anyLong(), anyInt()))
                .thenReturn(List.of(file))
                .thenReturn(List.of());
        when(minioGateway.stat(anyString(), eq(OBJECT_KEY)))
                .thenThrow(new BizException(ErrorCode.OBJECT_NOT_UPLOADED));

        reconcileService.runDaily();

        OsReconcileItem saved = capturedSingleItem();
        assertThat(saved.getItemType()).isEqualTo(ReconcileItemType.GHOST_FILE);
        assertThat(saved.getFileId()).isEqualTo(FILE_ID);
    }

    @Test
    void runDailyDetectsContentMismatch() {
        OsFile file = availableFile();
        when(fileService.sampleAvailable(anyInt())).thenReturn(List.of(file));
        OsObject object = object(100L, 1);
        when(objectService.getByObjectKey(anyString(), eq(OBJECT_KEY))).thenReturn(object);
        StatObjectResponse stat = mock(StatObjectResponse.class);
        when(stat.size()).thenReturn(200L);
        when(stat.etag()).thenReturn("\"etag-2\"");
        when(minioGateway.stat(anyString(), eq(OBJECT_KEY))).thenReturn(stat);

        reconcileService.runDaily();

        OsReconcileItem saved = capturedSingleItem();
        assertThat(saved.getItemType()).isEqualTo(ReconcileItemType.CONTENT_MISMATCH);
        assertThat(saved.getDetail()).contains("\"dbSize\":100", "\"serverSize\":200");
    }

    @Test
    void runDailyAbortsOrphanSessionAndMarksHandled() {
        Upload upload = mock(Upload.class);
        when(upload.objectName()).thenReturn(OBJECT_KEY);
        when(upload.uploadId()).thenReturn("up-9");
        when(minioGateway.listIncompleteUploadsAll(anyString(), eq("")))
                .thenReturn(List.of(upload))
                .thenReturn(List.of());

        reconcileService.runDaily();

        verify(minioGateway).abortMultipart(anyString(), eq(OBJECT_KEY), eq("up-9"));
        OsReconcileItem saved = capturedSingleItem();
        assertThat(saved.getItemType()).isEqualTo(ReconcileItemType.ORPHAN_SESSION);
        assertThat(saved.getItemKey()).isEqualTo("up-9");
        assertThat(saved.getStatus()).isEqualTo(ReconcileItemStatus.HANDLED);
    }

    @Test
    void runDailyRecoversStuckCompleting() {
        OsFile file = availableFile();
        file.setStatus(FileStatus.COMPLETING);
        when(fileService.findStuckCompleting(any(LocalDateTime.class), anyInt())).thenReturn(List.of(file));
        when(uploadSessionService.getByFileId(FILE_ID)).thenReturn(null);
        StatObjectResponse stat = mock(StatObjectResponse.class);
        when(stat.size()).thenReturn(1024L);
        when(stat.etag()).thenReturn("\"etag-1\"");
        when(minioGateway.stat(anyString(), eq(OBJECT_KEY))).thenReturn(stat);
        when(fileService.transitionStatus(FILE_ID, FileStatus.COMPLETING, FileStatus.AVAILABLE)).thenReturn(true);
        when(objectService.getByObjectKey(anyString(), eq(OBJECT_KEY))).thenReturn(null);

        reconcileService.runDaily();

        verify(quotaService).convertReserved(APP_ID, 1024L, 1);
        OsReconcileItem saved = capturedSingleItem();
        assertThat(saved.getItemType()).isEqualTo(ReconcileItemType.STUCK_COMPLETING);
        assertThat(saved.getStatus()).isEqualTo(ReconcileItemStatus.HANDLED);
        assertThat(saved.getDetail()).contains("AVAILABLE");
    }

    @Test
    void runDailyDetectsRefCountAbnormal() {
        OsObject object = object(1024L, 0);
        when(objectService.findRefCountZeroReferenced(anyInt())).thenReturn(List.of(object));

        reconcileService.runDaily();

        OsReconcileItem saved = capturedSingleItem();
        assertThat(saved.getItemType()).isEqualTo(ReconcileItemType.REF_COUNT_ABNORMAL);
        assertThat(saved.getItemKey()).isEqualTo(OBJECT_KEY);
    }

    @Test
    void runDailyIgnoresDuplicateItems() {
        OsApp app = new OsApp();
        app.setId(APP_ID);
        when(appService.list()).thenReturn(List.of(app));
        Item item = mock(Item.class);
        when(item.objectName()).thenReturn(OBJECT_KEY);
        when(minioGateway.listObjectsAll(anyString(), eq("1/"))).thenReturn(List.of(item));
        doThrow(new DuplicateKeyException("dup")).when(reconcileItemService).save(any(OsReconcileItem.class));

        reconcileService.runDaily();

        verify(reconcileItemService).save(any(OsReconcileItem.class));
    }

    @Test
    void summarizeAggregatesTypesAndStatuses() {
        LocalDate date = LocalDate.now();
        when(reconcileItemService.countByTypeAndStatus(date)).thenReturn(List.of(
                stat(ReconcileItemType.ORPHAN_OBJECT, ReconcileItemStatus.PENDING, 2),
                stat(ReconcileItemType.GHOST_FILE, ReconcileItemStatus.HANDLED, 1)));

        ReconcileSummaryVO vo = reconcileService.summarize(date);

        assertThat(vo.getOrphanObject()).isEqualTo(2);
        assertThat(vo.getGhostFile()).isEqualTo(1);
        assertThat(vo.getPending()).isEqualTo(2);
        assertThat(vo.getHandled()).isEqualTo(1);
        assertThat(vo.getIgnored()).isZero();
    }

    @Test
    void handleIgnoreMarksIgnored() {
        OsReconcileItem item = pendingItem(ReconcileItemType.GHOST_FILE);
        when(reconcileItemService.getById(1L)).thenReturn(item);
        when(currentUserProvider.getUserId()).thenReturn(null);

        reconcileService.handle(1L, handleDto(ReconcileHandleAction.IGNORE));

        OsReconcileItem update = capturedUpdate();
        assertThat(update.getStatus()).isEqualTo(ReconcileItemStatus.IGNORED);
        verify(auditService).recordAdminAction(APP_ID, AuditAction.ADMIN_RECONCILE_HANDLE);
    }

    @Test
    void handleDeleteOrphanRemovesObject() {
        OsReconcileItem item = pendingItem(ReconcileItemType.ORPHAN_OBJECT);
        item.setObjectKey(OBJECT_KEY);
        when(reconcileItemService.getById(1L)).thenReturn(item);
        when(objectService.getByObjectKey(anyString(), eq(OBJECT_KEY))).thenReturn(object(100L, 2));

        reconcileService.handle(1L, handleDto(ReconcileHandleAction.DELETE_ORPHAN));

        verify(minioGateway).remove(anyString(), eq(OBJECT_KEY));
        assertThat(capturedUpdate().getStatus()).isEqualTo(ReconcileItemStatus.HANDLED);
    }

    @Test
    void handleDeleteOrphanRejectsManagedObject() {
        OsReconcileItem item = pendingItem(ReconcileItemType.ORPHAN_OBJECT);
        item.setObjectKey(OBJECT_KEY);
        when(reconcileItemService.getById(1L)).thenReturn(item);
        when(objectService.getByObjectKey(anyString(), eq(OBJECT_KEY))).thenReturn(object(100L, 1));

        assertThatThrownBy(() -> reconcileService.handle(1L, handleDto(ReconcileHandleAction.DELETE_ORPHAN)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.STATUS_NOT_ALLOWED);
        verify(minioGateway, never()).remove(anyString(), anyString());
    }

    @Test
    void handleAbortSessionAbortsUpload() {
        OsReconcileItem item = pendingItem(ReconcileItemType.ORPHAN_SESSION);
        item.setObjectKey(OBJECT_KEY);
        item.setItemKey("up-9");
        when(reconcileItemService.getById(1L)).thenReturn(item);

        reconcileService.handle(1L, handleDto(ReconcileHandleAction.ABORT_SESSION));

        verify(minioGateway).abortMultipart(anyString(), eq(OBJECT_KEY), eq("up-9"));
        assertThat(capturedUpdate().getStatus()).isEqualTo(ReconcileItemStatus.HANDLED);
    }

    @Test
    void handleRejectsActionTypeMismatch() {
        when(reconcileItemService.getById(1L)).thenReturn(pendingItem(ReconcileItemType.GHOST_FILE));

        assertThatThrownBy(() -> reconcileService.handle(1L, handleDto(ReconcileHandleAction.DELETE_ORPHAN)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.STATUS_NOT_ALLOWED);
    }

    @Test
    void handleRejectsAlreadyHandledItem() {
        OsReconcileItem item = pendingItem(ReconcileItemType.GHOST_FILE);
        item.setStatus(ReconcileItemStatus.HANDLED);
        when(reconcileItemService.getById(1L)).thenReturn(item);

        assertThatThrownBy(() -> reconcileService.handle(1L, handleDto(ReconcileHandleAction.IGNORE)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.STATUS_NOT_ALLOWED);
    }

    @Test
    void handleRejectsMissingItem() {
        when(reconcileItemService.getById(9L)).thenReturn(null);

        assertThatThrownBy(() -> reconcileService.handle(9L, handleDto(ReconcileHandleAction.IGNORE)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.RECONCILE_ITEM_NOT_FOUND);
    }

    private void stubEmptyChecks() {
        when(appService.list()).thenReturn(List.of());
        when(fileService.listAvailableAfter(anyLong(), anyInt())).thenReturn(List.of());
        when(fileService.sampleAvailable(anyInt())).thenReturn(List.of());
        when(uploadSessionService.listActive()).thenReturn(List.of());
        when(minioGateway.listIncompleteUploadsAll(anyString(), anyString())).thenReturn(List.of());
        when(minioGateway.listObjectsAll(anyString(), anyString())).thenReturn(List.of());
        when(objectService.listByKeyPrefix(anyString(), anyString())).thenReturn(List.of());
        when(fileService.findStuckCompleting(any(LocalDateTime.class), anyInt())).thenReturn(List.of());
        when(objectService.findRefCountZeroReferenced(anyInt())).thenReturn(List.of());
    }

    private OsReconcileItem capturedSingleItem() {
        ArgumentCaptor<OsReconcileItem> captor = ArgumentCaptor.forClass(OsReconcileItem.class);
        verify(reconcileItemService).save(captor.capture());
        return captor.getValue();
    }

    private OsReconcileItem capturedUpdate() {
        ArgumentCaptor<OsReconcileItem> captor = ArgumentCaptor.forClass(OsReconcileItem.class);
        verify(reconcileItemService).updateById(captor.capture());
        return captor.getValue();
    }

    private OsFile availableFile() {
        OsFile file = new OsFile();
        file.setId(11L);
        file.setFileId(FILE_ID);
        file.setAppId(APP_ID);
        file.setObjectKey(OBJECT_KEY);
        file.setSize(1024L);
        file.setStatus(FileStatus.AVAILABLE);
        file.setContentType("image/png");
        file.setFileName("f.bin");
        return file;
    }

    private OsObject object(long size, int status) {
        OsObject object = new OsObject();
        object.setObjectKey(OBJECT_KEY);
        object.setSize(size);
        object.setStatus(status);
        object.setRefCount(0);
        object.setEtag("etag-1");
        return object;
    }

    private OsReconcileItem pendingItem(int itemType) {
        OsReconcileItem item = new OsReconcileItem();
        item.setId(1L);
        item.setTaskDate(LocalDate.now());
        item.setItemType(itemType);
        item.setItemKey(FILE_ID);
        item.setAppId(APP_ID);
        item.setFileId(FILE_ID);
        item.setStatus(ReconcileItemStatus.PENDING);
        return item;
    }

    private ReconcileHandleDTO handleDto(String action) {
        ReconcileHandleDTO dto = new ReconcileHandleDTO();
        dto.setAction(action);
        return dto;
    }

    private ReconcileStat stat(int itemType, int status, int total) {
        ReconcileStat stat = new ReconcileStat();
        stat.setItemType(itemType);
        stat.setStatus(status);
        stat.setTotal(total);
        return stat;
    }
}
