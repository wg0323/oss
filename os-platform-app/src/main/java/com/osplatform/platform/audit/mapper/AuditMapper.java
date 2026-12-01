package com.osplatform.platform.audit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.osplatform.platform.audit.entity.OsAuditLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 操作审计 Mapper。
 *
 * @author os-platform
 */
@Mapper
public interface AuditMapper extends BaseMapper<OsAuditLog> {
}
