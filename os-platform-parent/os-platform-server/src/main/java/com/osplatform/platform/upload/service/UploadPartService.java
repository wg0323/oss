package com.osplatform.platform.upload.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.osplatform.platform.upload.entity.OsUploadPart;
import com.osplatform.platform.upload.entity.PartInfo;

import java.util.List;

/**
 * 分片审计 Service，正确性以 MinIO ListParts 为准。
 *
 * @author os-platform
 */
public interface UploadPartService extends IService<OsUploadPart> {

    /**
     * 以最新分片清单覆盖审计记录（complete 成功时调用）。
     *
     * @param fileId 文件ID
     * @param parts  分片清单
     */
    void replaceAll(String fileId, List<PartInfo> parts);
}
