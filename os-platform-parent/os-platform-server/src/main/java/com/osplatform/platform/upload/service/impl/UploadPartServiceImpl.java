package com.osplatform.platform.upload.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.osplatform.platform.upload.entity.OsUploadPart;
import com.osplatform.platform.upload.entity.PartInfo;
import com.osplatform.platform.upload.mapper.UploadPartMapper;
import com.osplatform.platform.upload.service.UploadPartService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 分片审计 Service 实现。
 *
 * @author os-platform
 */
@Service
public class UploadPartServiceImpl extends ServiceImpl<UploadPartMapper, OsUploadPart>
        implements UploadPartService {

    private static final int BATCH_SIZE = 500;

    @Override
    public void replaceAll(String fileId, List<PartInfo> parts) {
        getBaseMapper().delete(Wrappers.<OsUploadPart>lambdaQuery().eq(OsUploadPart::getFileId, fileId));
        if (parts == null || parts.isEmpty()) {
            return;
        }
        List<OsUploadPart> entities = new ArrayList<>(parts.size());
        for (PartInfo part : parts) {
            OsUploadPart entity = new OsUploadPart();
            entity.setFileId(fileId);
            entity.setPartNumber(part.partNumber());
            entity.setEtag(part.etag());
            entity.setSize(part.size());
            entities.add(entity);
        }
        saveBatch(entities, BATCH_SIZE);
    }
}
