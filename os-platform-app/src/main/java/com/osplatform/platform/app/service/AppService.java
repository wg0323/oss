package com.osplatform.platform.app.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.osplatform.platform.app.dto.AppCreateDTO;
import com.osplatform.platform.app.dto.AppUpdateDTO;
import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.vo.AppConfigVO;
import com.osplatform.platform.app.vo.AppSecretVO;
import com.osplatform.platform.app.vo.AppVO;
import com.osplatform.platform.common.PageResult;

/**
 * 应用（租户）Service。
 *
 * @author os-platform
 */
public interface AppService extends IService<OsApp> {

    /**
     * 分页查询应用。
     *
     * @param appNamePrefix 应用名称前缀，可为空
     * @param status        状态：1-启用，0-禁用，可为空
     * @param pageNo        页码，从 1 起
     * @param pageSize      每页条数
     * @return 分页结果
     */
    PageResult<AppVO> pageApps(String appNamePrefix, Integer status, int pageNo, int pageSize);

    /**
     * 查询应用详情。
     *
     * @param id 应用ID
     * @return 应用信息
     */
    AppVO getApp(Long id);

    /**
     * 创建应用：生成 appKey/密钥并加密落库，初始化配额行，密钥仅本次返回。
     *
     * @param dto 创建请求
     * @return 应用ID、AppKey 与密钥明文
     */
    AppSecretVO createApp(AppCreateDTO dto);

    /**
     * 编辑应用：配额不得低于已用与预占之和，变更后失效凭据缓存。
     *
     * @param id  应用ID
     * @param dto 编辑请求
     * @return 更新后的应用信息
     */
    AppVO updateApp(Long id, AppUpdateDTO dto);

    /**
     * 启用/禁用应用，禁用后立即失效凭据缓存。
     *
     * @param id      应用ID
     * @param enabled true-启用，false-禁用
     */
    void changeStatus(Long id, boolean enabled);

    /**
     * 重置密钥：旧密钥立即失效，新密钥仅本次返回。
     *
     * @param id 应用ID
     * @return 应用ID、AppKey 与新密钥明文
     */
    AppSecretVO resetSecret(Long id);

    /**
     * OpenAPI 应用约束（阈值、上限、秒传开关、白名单）。
     *
     * @param appId 应用ID
     * @return 应用约束
     */
    AppConfigVO getOpenApiConfig(Long appId);

    /**
     * 判断 Content-Type 是否命中应用白名单（精确或 type/* 通配，忽略大小写与参数）。
     *
     * @param appId       应用ID
     * @param contentType 内容类型
     * @return true-允许
     */
    boolean isContentTypeAllowed(Long appId, String contentType);
}
