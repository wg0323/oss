package com.osplatform.platform.file.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.osplatform.platform.file.entity.OsFile;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文件记录 Mapper。
 *
 * @author os-platform
 */
@Mapper
public interface FileMapper extends BaseMapper<OsFile> {
}
