package com.osplatform.client.internal;

/**
 * OpenAPI 路径常量与路径拼装。
 *
 * @author os-platform
 */
public final class ApiPaths {

    public static final String APP_CONFIG = "/openapi/v1/app/config";

    public static final String PRESIGN_UPLOAD = "/openapi/v1/files/presign-upload";

    public static final String DOWNLOAD_URLS = "/openapi/v1/files/download-urls";

    public static final String MULTIPART_INIT = "/openapi/v1/files/multipart/init";

    private ApiPaths() {
    }

    public static String file(String fileId) {
        return "/openapi/v1/files/" + Signer.encode(fileId);
    }

    public static String confirm(String fileId) {
        return file(fileId) + "/confirm";
    }

    public static String byBizKey(String bizKey) {
        return "/openapi/v1/files/by-biz-key/" + Signer.encode(bizKey);
    }

    public static String downloadUrl(String fileId) {
        return file(fileId) + "/download-url";
    }

    public static String restore(String fileId) {
        return file(fileId) + "/restore";
    }

    public static String multipartParts(String fileId) {
        return multipart(fileId) + "/parts";
    }

    public static String multipartPartPresign(String fileId) {
        return multipart(fileId) + "/parts/presign";
    }

    public static String multipartComplete(String fileId) {
        return multipart(fileId) + "/complete";
    }

    public static String multipartAbort(String fileId) {
        return multipart(fileId) + "/abort";
    }

    private static String multipart(String fileId) {
        return "/openapi/v1/files/multipart/" + Signer.encode(fileId);
    }
}
