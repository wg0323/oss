package com.osplatform.platform.upload.converter;

import com.osplatform.platform.upload.constant.SessionStatus;
import com.osplatform.platform.upload.entity.OsUploadSession;
import com.osplatform.platform.upload.vo.UploadSessionVO;

/**
 * 上传会话实体到 VO 的转换（状态码转文案）。
 *
 * @author os-platform
 */
public final class UploadSessionConverter {

    private static final String UNKNOWN = "UNKNOWN";

    private UploadSessionConverter() {
    }

    public static UploadSessionVO toVO(OsUploadSession session) {
        UploadSessionVO vo = new UploadSessionVO();
        vo.setId(session.getId());
        vo.setAppId(session.getAppId());
        vo.setFileId(session.getFileId());
        vo.setUploadId(session.getUploadId());
        vo.setPartSize(session.getPartSize());
        vo.setPartCount(session.getPartCount());
        vo.setBizKey(session.getBizKey());
        vo.setStatus(session.getStatus());
        vo.setStatusText(statusText(session.getStatus()));
        vo.setExpireAt(session.getExpireAt());
        vo.setLastActivityTime(session.getLastActivityTime());
        vo.setCreateTime(session.getCreateTime());
        return vo;
    }

    private static String statusText(Integer status) {
        if (status == null) {
            return UNKNOWN;
        }
        switch (status) {
            case SessionStatus.ACTIVE:
                return "进行中";
            case SessionStatus.COMPLETED:
                return "已完成";
            case SessionStatus.ABORTED:
                return "已放弃";
            case SessionStatus.EXPIRED:
                return "已过期";
            default:
                return UNKNOWN;
        }
    }
}
