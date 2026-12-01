package com.osplatform.platform.file.vo;

import com.osplatform.platform.audit.vo.AuditLogVO;
import com.osplatform.platform.reconcile.vo.ReconcileItemVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 管理端文件详情：元数据 + 对象信息 + 最近审计 + 相关对账条目。
 *
 * @author os-platform
 */
@Data
@Schema(description = "管理端文件详情")
public class FileAdminDetailVO {

    @Schema(description = "文件元数据")
    private FileAdminVO file;

    @Schema(description = "物理对象信息，对象记录缺失时为空")
    private ObjectInfoVO object;

    @Schema(description = "最近 20 条审计")
    private List<AuditLogVO> audits;

    @Schema(description = "相关对账条目")
    private List<ReconcileItemVO> reconcileItems;
}
