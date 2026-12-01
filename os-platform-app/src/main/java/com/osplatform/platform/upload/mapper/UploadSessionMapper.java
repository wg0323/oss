package com.osplatform.platform.upload.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.osplatform.platform.upload.entity.OsUploadSession;
import org.apache.ibatis.annotations.Mapper;

/**
 * 上传会话 Mapper。
 *
 * @author os-platform
 */
@Mapper
public interface UploadSessionMapper extends BaseMapper<OsUploadSession> {
}
