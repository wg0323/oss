package com.osplatform.platform.app.service.impl;

import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.service.AppService;
import com.osplatform.platform.framework.security.AppCredential;
import com.osplatform.platform.framework.security.AppCredentialSource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 应用凭据来源实现：按 appKey 查询业务表。
 *
 * @author os-platform
 */
@Service
@RequiredArgsConstructor
public class AppCredentialSourceImpl implements AppCredentialSource {

    private final AppService appService;

    @Override
    public AppCredential findByAppKey(String appKey) {
        OsApp app = appService.lambdaQuery().eq(OsApp::getAppKey, appKey).one();
        if (app == null) {
            return null;
        }
        return new AppCredential(app.getId(), app.getAppSecretEnc(), app.getStatus());
    }
}
