package com.osplatform.platform.file.service;

import com.osplatform.platform.file.vo.FileAdminDetailVO;

/**
 * 管理端文件详情（业务编排型）：元数据 + 对象信息 + 最近审计 + 相关对账条目。
 *
 * @author os-platform
 */
public interface FileDetailService {

    /**
     * 文件详情；文件不存在统一 40401。
     *
     * @param fileId 文件ID
     * @return 详情
     */
    FileAdminDetailVO getDetail(String fileId);
}
