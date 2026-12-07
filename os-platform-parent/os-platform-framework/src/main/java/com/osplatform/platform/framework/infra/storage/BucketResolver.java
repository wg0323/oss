package com.osplatform.platform.framework.infra.storage;

import com.osplatform.platform.framework.config.MinioProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 桶与公开访问地址解析：私有对象进私有桶，公开对象进公开桶。
 *
 * <p>公开 URL 由公开桶对外前缀拼接对象键得到，不参与签名、不设过期时间；
 * 因此必须按对象键拼装，不能按 fileId 拼装——秒传会让多条文件记录共享同一对象键。</p>
 *
 * @author os-platform
 */
@Component
@RequiredArgsConstructor
public class BucketResolver {

    private final MinioProperties properties;

    public String of(boolean isPublic) {
        return isPublic ? properties.getPublicBucket() : properties.getBucket();
    }

    /**
     * 公开对象的永久直链，调用方必须已确认为公开可见性。
     */
    public String publicUrlOf(String objectKey) {
        String base = StringUtils.trimTrailingCharacter(properties.getPublicUrl(), '/');
        return base + "/" + objectKey;
    }
}
