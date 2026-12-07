package com.osplatform.platform.file.converter;

import com.osplatform.platform.file.constant.FileStatus;
import com.osplatform.platform.file.constant.FileVisibility;
import com.osplatform.platform.file.entity.OsFile;
import com.osplatform.platform.file.entity.OsObject;
import com.osplatform.platform.file.vo.FileAdminVO;
import com.osplatform.platform.file.vo.FileVO;
import com.osplatform.platform.file.vo.ObjectInfoVO;
import com.osplatform.platform.framework.infra.storage.BucketResolver;
import org.springframework.beans.BeanUtils;

/**
 * 文件/对象实体到 VO 的转换（状态码转字符串）。
 *
 * @author os-platform
 */
public final class FileConverter {

    private static final String UNKNOWN_STATUS = "UNKNOWN";

    private FileConverter() {
    }

    public static FileVO toVO(OsFile file, BucketResolver bucketResolver) {
        FileVO vo = new FileVO();
        vo.setFileId(file.getFileId());
        vo.setFileName(file.getFileName());
        vo.setContentType(file.getContentType());
        vo.setSize(file.getSize());
        vo.setSha256(file.getSha256());
        vo.setBizKey(file.getBizKey());
        vo.setVisibility(FileVisibility.text(file.getVisibility()));
        vo.setPublicUrl(publicUrlOf(file, bucketResolver));
        vo.setStatus(statusText(file.getStatus()));
        vo.setCreateTime(file.getCreateTime());
        vo.setUpdateTime(file.getUpdateTime());
        return vo;
    }

    public static FileAdminVO toAdminVO(OsFile file, BucketResolver bucketResolver) {
        FileAdminVO vo = new FileAdminVO();
        vo.setFileId(file.getFileId());
        vo.setAppId(file.getAppId());
        vo.setFileName(file.getFileName());
        vo.setContentType(file.getContentType());
        vo.setSize(file.getSize());
        vo.setSha256(file.getSha256());
        vo.setBizKey(file.getBizKey());
        vo.setVisibility(FileVisibility.text(file.getVisibility()));
        vo.setPublicUrl(publicUrlOf(file, bucketResolver));
        vo.setStatus(statusText(file.getStatus()));
        vo.setCreateTime(file.getCreateTime());
        vo.setUpdateTime(file.getUpdateTime());
        return vo;
    }

    public static ObjectInfoVO toObjectInfoVO(OsObject object) {
        ObjectInfoVO vo = new ObjectInfoVO();
        BeanUtils.copyProperties(object, vo);
        return vo;
    }

    /**
     * 公开对象才有永久直链；私有对象返回 null，由下载接口另发预签名地址。
     */
    private static String publicUrlOf(OsFile file, BucketResolver bucketResolver) {
        return FileVisibility.isPublic(file.getVisibility())
                ? bucketResolver.publicUrlOf(file.getObjectKey()) : null;
    }

    private static String statusText(Integer status) {
        if (status == null) {
            return UNKNOWN_STATUS;
        }
        switch (status) {
            case FileStatus.PENDING:
                return "PENDING";
            case FileStatus.UPLOADING:
                return "UPLOADING";
            case FileStatus.COMPLETING:
                return "COMPLETING";
            case FileStatus.AVAILABLE:
                return "AVAILABLE";
            case FileStatus.DELETED:
                return "DELETED";
            case FileStatus.EXPIRED:
                return "EXPIRED";
            case FileStatus.ABORTED:
                return "ABORTED";
            case FileStatus.FAILED:
                return "FAILED";
            default:
                return UNKNOWN_STATUS;
        }
    }
}
