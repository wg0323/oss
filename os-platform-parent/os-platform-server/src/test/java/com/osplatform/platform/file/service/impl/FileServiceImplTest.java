package com.osplatform.platform.file.service.impl;

import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.service.AppService;
import com.osplatform.platform.audit.constant.AuditAction;
import com.osplatform.platform.audit.service.AuditService;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.framework.config.OsProperties;
import com.osplatform.platform.file.constant.FileVisibility;
import com.osplatform.platform.file.dto.BatchDownloadUrlDTO;
import com.osplatform.platform.file.dto.DownloadUrlQueryDTO;
import com.osplatform.platform.file.dto.FileQueryDTO;
import com.osplatform.platform.file.dto.PresignUploadDTO;
import com.osplatform.platform.file.entity.OsFile;
import com.osplatform.platform.file.mapper.FileMapper;
import com.osplatform.platform.file.service.ObjectService;
import com.osplatform.platform.file.vo.BatchDownloadUrlVO;
import com.osplatform.platform.file.vo.DownloadUrlItemVO;
import com.osplatform.platform.file.vo.DownloadUrlVO;
import com.osplatform.platform.file.vo.FileAdminVO;
import com.osplatform.platform.file.vo.FileVO;
import com.osplatform.platform.file.vo.PresignUploadVO;
import com.osplatform.platform.framework.infra.storage.BucketResolver;
import com.osplatform.platform.framework.infra.storage.MinioGateway;
import com.osplatform.platform.quota.service.QuotaService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.minio.StatObjectResponse;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 普通上传通道：校验、bizKey 四分支、秒传引用计数、confirm 状态机与幂等。
 *
 * @author os-platform
 */
@SuppressWarnings({"unchecked", "rawtypes"})
class FileServiceImplTest {

    private static final long MIB = 1024L * 1024;

    private static final long GIB = 1024L * 1024 * 1024;

    private static final long APP_ID = 1L;

    private static final String SHA = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08";

    private FileMapper mapper;

    private MinioGateway minioGateway;

    private QuotaService quotaService;

    private ObjectService objectService;

    private AppService appService;

    private AuditService auditService;

    private BucketResolver bucketResolver;

    private FileServiceImpl fileService;

    @BeforeEach
    void setUp() {
        mapper = mock(FileMapper.class);
        minioGateway = mock(MinioGateway.class);
        quotaService = mock(QuotaService.class);
        objectService = mock(ObjectService.class);
        appService = mock(AppService.class);
        auditService = mock(AuditService.class);
        bucketResolver = mock(BucketResolver.class);
        when(bucketResolver.of(anyBoolean())).thenReturn("os-platform");
        fileService = new FileServiceImpl(minioGateway, bucketResolver, quotaService, objectService, appService,
                auditService, new OsProperties());
        ReflectionTestUtils.setField(fileService, "baseMapper", mapper);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "unit-test"),
                OsFile.class);
        when(appService.getById(APP_ID)).thenReturn(app());
        when(appService.isContentTypeAllowed(eq(APP_ID), anyString())).thenReturn(true);
        when(mapper.insert(any(OsFile.class))).thenReturn(1);
    }

    @Test
    void presignCreatesPendingFileReservesQuotaAndSignsUrl() {
        when(minioGateway.presignPut(anyString(), anyString(), eq("image/png"), anyLong()))
                .thenReturn("http://put-url");

        PresignUploadVO vo = fileService.presignUpload(APP_ID, dto());

        ArgumentCaptor<OsFile> captor = ArgumentCaptor.forClass(OsFile.class);
        verify(mapper).insert(captor.capture());
        OsFile saved = captor.getValue();
        assertThat(saved.getFileId()).hasSize(36);
        assertThat(saved.getStatus()).isEqualTo(1);
        assertThat(saved.getAppId()).isEqualTo(APP_ID);
        assertThat(saved.getObjectKey()).startsWith("1/" + saved.getFileId().substring(0, 2) + "/");
        verify(quotaService).reserve(APP_ID, dto().getSize(), 1);
        verify(auditService).recordAppAction(APP_ID, saved.getFileId(), AuditAction.PRESIGN_UPLOAD);
        assertThat(vo.getFileId()).isEqualTo(saved.getFileId());
        assertThat(vo.getInstant()).isFalse();
        assertThat(vo.getUploadUrl()).isEqualTo("http://put-url");
        assertThat(vo.getHeaders()).containsEntry("Content-Type", "image/png");
        assertThat(vo.getExpiresAt()).isNotNull();
    }

    @Test
    void presignRejectsSizeAboveMaxFileSize() {
        PresignUploadDTO dto = dto();
        dto.setSize(101 * GIB);

        assertThatThrownBy(() -> fileService.presignUpload(APP_ID, dto))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FILE_TOO_LARGE);
        verify(quotaService, never()).reserve(any(), anyLong(), anyLong());
    }

    @Test
    void presignRejectsContentTypeNotAllowed() {
        when(appService.isContentTypeAllowed(eq(APP_ID), anyString())).thenReturn(false);

        assertThatThrownBy(() -> fileService.presignUpload(APP_ID, dto()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TYPE_NOT_ALLOWED);
    }

    @Test
    void presignRejectsSizeAboveMultipartThreshold() {
        PresignUploadDTO dto = dto();
        dto.setSize(9 * MIB);

        assertThatThrownBy(() -> fileService.presignUpload(APP_ID, dto))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SIZE_CHANNEL_MISMATCH);
    }

    @Test
    void instantHitCreatesAvailableFileAndIncrementsReference() {
        when(appService.getById(APP_ID)).thenReturn(appWithInstant());
        OsFile source = availableFile("f-source", "1/f-/f-source", 1024L, SHA);
        when(mapper.selectOne(any())).thenReturn(source);
        PresignUploadDTO dto = dto();
        dto.setSha256(SHA);

        PresignUploadVO vo = fileService.presignUpload(APP_ID, dto);

        ArgumentCaptor<OsFile> captor = ArgumentCaptor.forClass(OsFile.class);
        verify(mapper).insert(captor.capture());
        OsFile saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(4);
        assertThat(saved.getObjectKey()).isEqualTo("1/f-/f-source");
        assertThat(saved.getFileId()).isNotEqualTo("f-source");
        assertThat(saved.getSha256()).isEqualTo(SHA);
        verify(objectService).incrementRefCount(anyString(), eq("1/f-/f-source"));
        verify(quotaService).occupyDirect(APP_ID, 1024L, 1);
        verify(quotaService, never()).reserve(any(), anyLong(), anyLong());
        verify(auditService).recordAppAction(APP_ID, saved.getFileId(), AuditAction.INSTANT_HIT);
        assertThat(vo.getInstant()).isTrue();
        assertThat(vo.getUploadUrl()).isNull();
    }

    @Test
    void bizKeyAvailableWithSameSizeReturnsExistingFile() {
        OsFile existing = availableFile("f-existing", "1/f-/f-existing", 1024L, null);
        when(mapper.selectOne(any())).thenReturn(existing);
        PresignUploadDTO dto = dto();
        dto.setBizKey("order-1001");

        PresignUploadVO vo = fileService.presignUpload(APP_ID, dto);

        assertThat(vo.getFileId()).isEqualTo("f-existing");
        assertThat(vo.getUploadUrl()).isNull();
        verify(mapper, never()).insert(any(OsFile.class));
        verify(quotaService, never()).reserve(any(), anyLong(), anyLong());
    }

    @Test
    void bizKeyAvailableWithDifferentSizeConflicts() {
        when(mapper.selectOne(any())).thenReturn(availableFile("f-existing", "1/f-/f-existing", 2048L, null));
        PresignUploadDTO dto = dto();
        dto.setBizKey("order-1001");

        assertThatThrownBy(() -> fileService.presignUpload(APP_ID, dto))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已存在可用文件");
    }

    @Test
    void bizKeyPendingWithSameSizeReissuesUrlWithoutNewReserve() {
        OsFile pending = pendingFile("f-pending", "1/f-/f-pending", 1024L);
        when(mapper.selectOne(any())).thenReturn(pending);
        when(minioGateway.presignPut(anyString(), anyString(), eq("image/png"), anyLong())).thenReturn("http://put-renewed");
        PresignUploadDTO dto = dto();
        dto.setBizKey("order-1001");

        PresignUploadVO vo = fileService.presignUpload(APP_ID, dto);

        assertThat(vo.getFileId()).isEqualTo("f-pending");
        assertThat(vo.getUploadUrl()).isEqualTo("http://put-renewed");
        verify(mapper, never()).insert(any(OsFile.class));
        verify(quotaService, never()).reserve(any(), anyLong(), anyLong());
        verify(auditService).recordAppAction(APP_ID, "f-pending", AuditAction.PRESIGN_UPLOAD);
    }

    @Test
    void bizKeyPendingWithDifferentSizeAbortsOldAndCreatesNew() {
        OsFile pending = pendingFile("f-pending", "1/f-/f-pending", 2048L);
        when(mapper.selectOne(any())).thenReturn(pending);
        when(mapper.update(any(), any())).thenReturn(1);
        when(minioGateway.presignPut(anyString(), anyString(), eq("image/png"), anyLong())).thenReturn("http://put-new");
        PresignUploadDTO dto = dto();
        dto.setBizKey("order-1001");

        PresignUploadVO vo = fileService.presignUpload(APP_ID, dto);

        verify(mapper).update(any(), any());
        verify(quotaService).releaseReserved(APP_ID, 2048L, 1);
        verify(quotaService).reserve(APP_ID, 1024L, 1);
        verify(mapper).insert(any(OsFile.class));
        assertThat(vo.getFileId()).isNotEqualTo("f-pending");
    }

    @Test
    void confirmReturnsNotFoundForUnknownFile() {
        when(mapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> fileService.confirm(APP_ID, "f-missing"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FILE_NOT_FOUND);
    }

    @Test
    void confirmIsIdempotentWhenAlreadyAvailable() {
        when(mapper.selectOne(any())).thenReturn(availableFile("f-1", "1/f-/f-1", 1024L, null));

        FileVO vo = fileService.confirm(APP_ID, "f-1");

        assertThat(vo.getStatus()).isEqualTo("AVAILABLE");
        verifyNoInteractions(minioGateway);
        verify(quotaService, never()).convertReserved(any(), anyLong(), anyLong());
    }

    @Test
    void confirmKeepsPendingWhenObjectMissing() {
        when(mapper.selectOne(any())).thenReturn(pendingFile("f-1", "1/f-/f-1", 1024L));
        when(minioGateway.stat(anyString(), eq("1/f-/f-1"))).thenThrow(new BizException(ErrorCode.OBJECT_NOT_UPLOADED));

        assertThatThrownBy(() -> fileService.confirm(APP_ID, "f-1"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.OBJECT_NOT_UPLOADED);
        verify(mapper, never()).update(any(), any());
        verify(auditService, never()).recordAppAction(any(), any(), any());
    }

    @Test
    void confirmRejectsSizeMismatch() {
        OsFile pending = pendingFile("f-1", "1/f-/f-1", 1024L);
        when(mapper.selectOne(any())).thenReturn(pending);
        StatObjectResponse stat = mock(StatObjectResponse.class);
        when(stat.size()).thenReturn(2048L);
        when(minioGateway.stat(anyString(), eq("1/f-/f-1"))).thenReturn(stat);

        assertThatThrownBy(() -> fileService.confirm(APP_ID, "f-1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("对象大小与声明不一致");
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void confirmTransitionsToAvailableAndConvertsQuota() {
        OsFile pending = pendingFile("f-1", "1/f-/f-1", 1024L);
        when(mapper.selectOne(any())).thenReturn(pending);
        StatObjectResponse stat = mock(StatObjectResponse.class);
        when(stat.size()).thenReturn(1024L);
        when(stat.etag()).thenReturn("\"etag-123\"");
        when(stat.contentType()).thenReturn("image/png");
        when(minioGateway.stat(anyString(), eq("1/f-/f-1"))).thenReturn(stat);
        when(mapper.update(any(), any())).thenReturn(1);
        OsFile available = pendingFile("f-1", "1/f-/f-1", 1024L);
        available.setId(11L);
        available.setStatus(4);
        when(mapper.selectById(11L)).thenReturn(available);

        FileVO vo = fileService.confirm(APP_ID, "f-1");

        verify(objectService).createObject(anyString(), eq("1/f-/f-1"), any(), eq(1024L),
                eq("etag-123"), eq("image/png"));
        verify(quotaService).convertReserved(APP_ID, 1024L, 1);
        verify(auditService).recordAppAction(APP_ID, "f-1", AuditAction.CONFIRM);
        assertThat(vo.getStatus()).isEqualTo("AVAILABLE");
    }

    @Test
    void getFileReturnsNotFoundForUnknownOrForeignFile() {
        when(mapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> fileService.getFile(APP_ID, "f-other"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FILE_NOT_FOUND);
    }

    @Test
    void getByBizKeyReturnsAvailableFileOnly() {
        when(mapper.selectOne(any())).thenReturn(availableFile("f-1", "1/f-/f-1", 1024L, null));

        FileVO vo = fileService.getByBizKey(APP_ID, "order-1001");

        assertThat(vo.getFileId()).isEqualTo("f-1");
        assertThat(vo.getStatus()).isEqualTo("AVAILABLE");
    }

    @Test
    void getByBizKeyReturnsNotFoundWhenMissing() {
        when(mapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> fileService.getByBizKey(APP_ID, "order-404"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FILE_NOT_FOUND);
    }

    @Test
    void downloadUrlRejectsNonAvailableFile() {
        when(mapper.selectOne(any())).thenReturn(pendingFile("f-1", "1/f-/f-1", 1024L));

        assertThatThrownBy(() -> fileService.downloadUrl(APP_ID, "f-1", downloadQuery("inline")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.STATUS_NOT_ALLOWED);
        verify(minioGateway, never()).presignGet(anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    void downloadUrlWithAttachmentEncodesRfc5987FileName() {
        OsFile file = availableFile("f-1", "1/f-/f-1", 1024L, null);
        file.setFileName("发票 2026.pdf");
        when(mapper.selectOne(any())).thenReturn(file);
        when(minioGateway.presignGet(anyString(), anyString(), anyString(), anyLong())).thenReturn("http://get-url");

        DownloadUrlVO vo = fileService.downloadUrl(APP_ID, "f-1", downloadQuery("attachment"));

        ArgumentCaptor<String> disposition = ArgumentCaptor.forClass(String.class);
        verify(minioGateway).presignGet(anyString(), eq("1/f-/f-1"), disposition.capture(), eq(300L));
        assertThat(disposition.getValue())
                .isEqualTo("attachment; filename*=UTF-8''%E5%8F%91%E7%A5%A8%202026.pdf");
        assertThat(vo.getUrl()).isEqualTo("http://get-url");
        assertThat(vo.getExpiresAt()).isNotNull();
        verify(auditService).recordAppAction(APP_ID, "f-1", AuditAction.DOWNLOAD_URL, "user-1", "trace-1");
    }

    @Test
    void downloadUrlsFailsAllWhenAnyFileMissing() {
        when(mapper.selectList(any())).thenReturn(List.of(availableFile("f-1", "1/f-/f-1", 1024L, null)));
        BatchDownloadUrlDTO dto = batchDownloadDto(List.of("f-1", "f-missing"));

        assertThatThrownBy(() -> fileService.downloadUrls(APP_ID, dto))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FILE_NOT_FOUND);
        verify(minioGateway, never()).presignGet(anyString(), anyString(), anyString(), anyLong());
        verify(auditService, never()).recordAppAction(any(), any(), any(), any(), any());
    }

    @Test
    void downloadUrlsPreservesRequestOrderAndAuditsOnce() {
        OsFile first = availableFile("f-1", "1/f-/f-1", 1024L, null);
        OsFile second = availableFile("f-2", "1/f-/f-2", 2048L, null);
        when(mapper.selectList(any())).thenReturn(List.of(second, first));
        when(minioGateway.presignGet(anyString(), anyString(), anyString(), anyLong())).thenReturn("http://url");
        BatchDownloadUrlDTO dto = batchDownloadDto(List.of("f-1", "f-2"));

        BatchDownloadUrlVO vo = fileService.downloadUrls(APP_ID, dto);

        assertThat(vo.getItems()).extracting(DownloadUrlItemVO::getFileId).containsExactly("f-1", "f-2");
        assertThat(vo.getItems()).extracting(DownloadUrlItemVO::getUrl).containsOnly("http://url");
        verify(auditService).recordAppAction(eq(APP_ID), isNull(), eq(AuditAction.BATCH_DOWNLOAD_URL),
                eq("user-1"), eq("trace-1"));
    }

    @Test
    void deleteTransitionsAndReleasesQuotaAndReference() {
        OsFile file = availableFile("f-1", "1/f-/f-1", 1024L, null);
        file.setId(11L);
        when(mapper.selectOne(any())).thenReturn(file);
        when(mapper.update(any(), any())).thenReturn(1);

        fileService.delete(APP_ID, "f-1");

        verify(mapper).update(any(), any());
        verify(quotaService).releaseUsed(APP_ID, 1024L, 1);
        verify(objectService).decrementRefCount(anyString(), eq("1/f-/f-1"));
        verify(auditService).recordAppAction(APP_ID, "f-1", AuditAction.DELETE);
    }

    @Test
    void deleteIsIdempotentWhenAlreadyDeleted() {
        when(mapper.selectOne(any())).thenReturn(deletedFile("f-1", "1/f-/f-1", 1024L,
                LocalDateTime.now().minusDays(1)));

        fileService.delete(APP_ID, "f-1");

        verify(mapper, never()).update(any(), any());
        verify(quotaService, never()).releaseUsed(any(), anyLong(), anyLong());
    }

    @Test
    void deleteRejectsPendingFile() {
        when(mapper.selectOne(any())).thenReturn(pendingFile("f-1", "1/f-/f-1", 1024L));

        assertThatThrownBy(() -> fileService.delete(APP_ID, "f-1"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.STATUS_NOT_ALLOWED);
    }

    @Test
    void restoreWithinRetentionReoccupiesQuotaAndReference() {
        when(mapper.selectOne(any())).thenReturn(deletedFile("f-1", "1/f-/f-1", 1024L,
                LocalDateTime.now().minusDays(1)));
        when(mapper.update(any(), any())).thenReturn(1);
        OsFile restored = availableFile("f-1", "1/f-/f-1", 1024L, null);
        restored.setId(11L);
        when(mapper.selectById(11L)).thenReturn(restored);

        FileVO vo = fileService.restore(APP_ID, "f-1");

        verify(quotaService).occupyDirect(APP_ID, 1024L, 1);
        verify(objectService).incrementRefCount(anyString(), eq("1/f-/f-1"));
        verify(auditService).recordAppAction(APP_ID, "f-1", AuditAction.RESTORE);
        assertThat(vo.getStatus()).isEqualTo("AVAILABLE");
    }

    @Test
    void restoreRejectsExpiredDeletion() {
        when(mapper.selectOne(any())).thenReturn(deletedFile("f-1", "1/f-/f-1", 1024L,
                LocalDateTime.now().minusDays(8)));

        assertThatThrownBy(() -> fileService.restore(APP_ID, "f-1"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.STATUS_NOT_ALLOWED);
        verify(quotaService, never()).occupyDirect(any(), anyLong(), anyLong());
    }

    @Test
    void restoreRejectsWhenQuotaExceeded() {
        when(mapper.selectOne(any())).thenReturn(deletedFile("f-1", "1/f-/f-1", 1024L,
                LocalDateTime.now().minusDays(1)));
        doThrow(new BizException(ErrorCode.QUOTA_BYTES_EXCEEDED))
                .when(quotaService).occupyDirect(APP_ID, 1024L, 1);

        assertThatThrownBy(() -> fileService.restore(APP_ID, "f-1"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.QUOTA_BYTES_EXCEEDED);
        verify(mapper, never()).update(any(), any());
        verify(objectService, never()).incrementRefCount(anyString(), anyString());
    }

    @Test
    void restoreIsIdempotentWhenAlreadyAvailable() {
        when(mapper.selectOne(any())).thenReturn(availableFile("f-1", "1/f-/f-1", 1024L, null));

        FileVO vo = fileService.restore(APP_ID, "f-1");

        assertThat(vo.getStatus()).isEqualTo("AVAILABLE");
        verify(quotaService, never()).occupyDirect(any(), anyLong(), anyLong());
    }

    @Test
    void downloadUrlsSupportsFiftyFilesInOneBatch() {
        List<OsFile> files = new ArrayList<>();
        List<String> fileIds = new ArrayList<>();
        for (int index = 0; index < 50; index++) {
            files.add(availableFile("f-" + index, "1/f-/f-" + index, 1024L, null));
            fileIds.add("f-" + index);
        }
        when(mapper.selectList(any())).thenReturn(files);
        when(minioGateway.presignGet(anyString(), anyString(), anyString(), anyLong())).thenReturn("http://url");

        BatchDownloadUrlVO vo = fileService.downloadUrls(APP_ID, batchDownloadDto(fileIds));

        assertThat(vo.getItems()).hasSize(50);
    }

    @Test
    void pageFilesMapsRecordsAndPagination() {
        Page<OsFile> page = new Page<>(1, 20, 1);
        page.setRecords(List.of(availableFile("f-1", "1/f-/f-1", 1024L, null)));
        when(mapper.selectPage(any(Page.class), any())).thenReturn(page);

        PageResult<FileAdminVO> result = fileService.pageFiles(new FileQueryDTO());

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getList()).extracting(FileAdminVO::getFileId).containsExactly("f-1");
        assertThat(result.getPageNo()).isEqualTo(1);
    }

    @Test
    void pageFilesReturnsEmptyPageWhenNoMatch() {
        Page<OsFile> page = new Page<>(1, 20, 0);
        page.setRecords(List.of());
        when(mapper.selectPage(any(Page.class), any())).thenReturn(page);

        PageResult<FileAdminVO> result = fileService.pageFiles(new FileQueryDTO());

        assertThat(result.getTotal()).isZero();
        assertThat(result.getList()).isEmpty();
    }

    private DownloadUrlQueryDTO downloadQuery(String disposition) {
        DownloadUrlQueryDTO query = new DownloadUrlQueryDTO();
        query.setDisposition(disposition);
        query.setOperator("user-1");
        query.setBizTraceId("trace-1");
        return query;
    }

    private BatchDownloadUrlDTO batchDownloadDto(List<String> fileIds) {
        BatchDownloadUrlDTO dto = new BatchDownloadUrlDTO();
        dto.setFileIds(fileIds);
        dto.setOperator("user-1");
        dto.setBizTraceId("trace-1");
        return dto;
    }

    private OsFile deletedFile(String fileId, String objectKey, long size, LocalDateTime deleteTime) {
        OsFile file = availableFile(fileId, objectKey, size, null);
        file.setId(11L);
        file.setAppId(APP_ID);
        file.setStatus(5);
        file.setDeleteTime(deleteTime);
        return file;
    }

    private OsApp app() {
        OsApp app = new OsApp();
        app.setId(APP_ID);
        app.setStatus(1);
        app.setQuotaBytes(10 * GIB);
        app.setQuotaFiles(1000L);
        app.setMaxFileSize(100 * GIB);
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

    private PresignUploadDTO dto() {
        PresignUploadDTO dto = new PresignUploadDTO();
        dto.setFileName("receipt.png");
        dto.setSize(1024L);
        dto.setContentType("image/png");
        dto.setVisibility("private");
        return dto;
    }

    private OsFile availableFile(String fileId, String objectKey, long size, String sha256) {
        OsFile file = new OsFile();
        file.setFileId(fileId);
        file.setObjectKey(objectKey);
        file.setSize(size);
        file.setSha256(sha256);
        file.setVisibility(FileVisibility.PRIVATE);
        file.setStatus(4);
        file.setContentType("image/png");
        file.setFileName("old.png");
        return file;
    }

    private OsFile pendingFile(String fileId, String objectKey, long size) {
        OsFile file = new OsFile();
        file.setId(11L);
        file.setFileId(fileId);
        file.setAppId(APP_ID);
        file.setObjectKey(objectKey);
        file.setSize(size);
        file.setVisibility(FileVisibility.PRIVATE);
        file.setStatus(1);
        file.setContentType("image/png");
        file.setFileName("receipt.png");
        return file;
    }
}
