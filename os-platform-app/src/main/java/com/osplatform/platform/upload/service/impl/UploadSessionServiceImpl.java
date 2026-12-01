package com.osplatform.platform.upload.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.upload.constant.SessionStatus;
import com.osplatform.platform.upload.converter.UploadSessionConverter;
import com.osplatform.platform.upload.entity.OsUploadSession;
import com.osplatform.platform.upload.mapper.UploadSessionMapper;
import com.osplatform.platform.upload.service.UploadSessionService;
import com.osplatform.platform.upload.vo.UploadSessionVO;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 上传会话 Service 实现：状态迁移与刷新全部条件更新。
 *
 * @author os-platform
 */
@Service
public class UploadSessionServiceImpl extends ServiceImpl<UploadSessionMapper, OsUploadSession>
        implements UploadSessionService {

    @Override
    public OsUploadSession getByFileId(String fileId) {
        return getBaseMapper().selectOne(Wrappers.<OsUploadSession>lambdaQuery()
                .eq(OsUploadSession::getFileId, fileId));
    }

    @Override
    public OsUploadSession getByRequestId(Long appId, String requestId) {
        return getBaseMapper().selectOne(Wrappers.<OsUploadSession>lambdaQuery()
                .eq(OsUploadSession::getAppId, appId)
                .eq(OsUploadSession::getRequestId, requestId));
    }

    @Override
    public OsUploadSession getActiveByBizKey(Long appId, String bizKey) {
        return getBaseMapper().selectOne(Wrappers.<OsUploadSession>lambdaQuery()
                .eq(OsUploadSession::getAppId, appId)
                .eq(OsUploadSession::getBizKey, bizKey)
                .eq(OsUploadSession::getStatus, SessionStatus.ACTIVE));
    }

    @Override
    public boolean touch(Long id, LocalDateTime expireAt) {
        LocalDateTime now = LocalDateTime.now();
        return getBaseMapper().update(null, Wrappers.<OsUploadSession>lambdaUpdate()
                .eq(OsUploadSession::getId, id)
                .eq(OsUploadSession::getStatus, SessionStatus.ACTIVE)
                .set(OsUploadSession::getLastActivityTime, now)
                .set(OsUploadSession::getExpireAt, expireAt)) == 1;
    }

    @Override
    public boolean transitionStatus(Long id, int expectedStatus, int targetStatus) {
        return getBaseMapper().update(null, Wrappers.<OsUploadSession>lambdaUpdate()
                .eq(OsUploadSession::getId, id)
                .eq(OsUploadSession::getStatus, expectedStatus)
                .set(OsUploadSession::getStatus, targetStatus)) == 1;
    }

    @Override
    public List<OsUploadSession> findExpired(LocalDateTime now, int limit) {
        return getBaseMapper().selectList(Wrappers.<OsUploadSession>lambdaQuery()
                .eq(OsUploadSession::getStatus, SessionStatus.ACTIVE)
                .lt(OsUploadSession::getExpireAt, now)
                .orderByAsc(OsUploadSession::getExpireAt)
                .last("LIMIT " + limit));
    }

    @Override
    public List<OsUploadSession> listActive() {
        return getBaseMapper().selectList(Wrappers.<OsUploadSession>lambdaQuery()
                .eq(OsUploadSession::getStatus, SessionStatus.ACTIVE));
    }

    @Override
    public PageResult<UploadSessionVO> pageSessions(Long appId, Integer status, String fileId,
                                                    int pageNo, int pageSize) {
        Page<OsUploadSession> result = page(new Page<>(pageNo, pageSize),
                Wrappers.<OsUploadSession>lambdaQuery()
                        .eq(appId != null, OsUploadSession::getAppId, appId)
                        .eq(status != null, OsUploadSession::getStatus, status)
                        .eq(StringUtils.hasText(fileId), OsUploadSession::getFileId, fileId)
                        .orderByDesc(OsUploadSession::getCreateTime));
        List<UploadSessionVO> list = result.getRecords().stream().map(UploadSessionConverter::toVO).toList();
        return PageResult.of(list, result.getTotal(), pageNo, pageSize);
    }
}
