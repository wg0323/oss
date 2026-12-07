package com.osplatform.platform.file.service.impl;

import com.osplatform.platform.audit.service.AuditService;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.file.constant.FileVisibility;
import com.osplatform.platform.file.converter.FileConverter;
import com.osplatform.platform.file.entity.OsFile;
import com.osplatform.platform.file.entity.OsObject;
import com.osplatform.platform.file.service.FileDetailService;
import com.osplatform.platform.file.service.FileService;
import com.osplatform.platform.file.service.ObjectService;
import com.osplatform.platform.file.vo.FileAdminDetailVO;
import com.osplatform.platform.framework.infra.storage.BucketResolver;
import com.osplatform.platform.reconcile.converter.ReconcileConverter;
import com.osplatform.platform.reconcile.service.ReconcileItemService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 管理端文件详情实现。
 *
 * @author os-platform
 */
@Service
@RequiredArgsConstructor
public class FileDetailServiceImpl implements FileDetailService {

    private static final int RECENT_AUDIT_LIMIT = 20;

    private final FileService fileService;

    private final ObjectService objectService;

    private final AuditService auditService;

    private final ReconcileItemService reconcileItemService;

    private final BucketResolver bucketResolver;

    @Override
    public FileAdminDetailVO getDetail(String fileId) {
        OsFile file = fileService.getByFileId(fileId);
        if (file == null) {
            throw new BizException(ErrorCode.FILE_NOT_FOUND);
        }
        FileAdminDetailVO vo = new FileAdminDetailVO();
        vo.setFile(FileConverter.toAdminVO(file, bucketResolver));
        OsObject object = objectService.getByObjectKey(bucketOf(file), file.getObjectKey());
        vo.setObject(object == null ? null : FileConverter.toObjectInfoVO(object));
        vo.setAudits(auditService.listRecentByFileId(fileId, RECENT_AUDIT_LIMIT));
        vo.setReconcileItems(reconcileItemService.listByFileId(fileId).stream()
                .map(ReconcileConverter::toVO).toList());
        return vo;
    }

    private String bucketOf(OsFile file) {
        return bucketResolver.of(FileVisibility.isPublic(file.getVisibility()));
    }
}
