package com.osplatform.platform.app.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.osplatform.platform.app.entity.OsApp;
import org.apache.ibatis.annotations.Mapper;

/**
 * 应用表 Mapper。
 *
 * @author os-platform
 */
@Mapper
public interface AppMapper extends BaseMapper<OsApp> {
}
