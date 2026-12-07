package com.osplatform.platform.upload.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.osplatform.platform.upload.entity.OsUploadPart;
import org.apache.ibatis.annotations.Mapper;

/**
 * 分片审计 Mapper。
 *
 * @author os-platform
 */
@Mapper
public interface UploadPartMapper extends BaseMapper<OsUploadPart> {
}
