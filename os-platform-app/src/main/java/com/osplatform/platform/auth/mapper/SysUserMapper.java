package com.osplatform.platform.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.osplatform.platform.auth.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * 管理端账号 Mapper。
 *
 * @author os-platform
 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {
}
