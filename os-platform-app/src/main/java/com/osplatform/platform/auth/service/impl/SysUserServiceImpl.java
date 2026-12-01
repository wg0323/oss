package com.osplatform.platform.auth.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.osplatform.platform.auth.entity.SysUser;
import com.osplatform.platform.auth.mapper.SysUserMapper;
import com.osplatform.platform.auth.service.SysUserService;
import org.springframework.stereotype.Service;

/**
 * 管理端账号 Service 实现。
 *
 * @author os-platform
 */
@Service
public class SysUserServiceImpl extends ServiceImpl<SysUserMapper, SysUser> implements SysUserService {
}
