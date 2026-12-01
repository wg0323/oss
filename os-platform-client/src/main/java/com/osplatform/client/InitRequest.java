package com.osplatform.client;

/**
 * 分片上传初始化请求（低层方法）；requestId 为空时由 SDK 生成。
 *
 * @author os-platform
 */
public final class InitRequest {

    private final String fileName;

    private final Long size;

    private final String contentType;

    private final String sha256;

    private final String bizKey;

    private final String requestId;

    private final String visibility;

    private InitRequest(Builder builder) {
        this.fileName = builder.fileName;
        this.size = builder.size;
        this.contentType = builder.contentType;
        this.sha256 = builder.sha256;
        this.bizKey = builder.bizKey;
        this.requestId = builder.requestId;
        this.visibility = builder.visibility;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getFileName() {
        return fileName;
    }

    public Long getSize() {
        return size;
    }

    public String getContentType() {
        return contentType;
    }

    public String getSha256() {
        return sha256;
    }

    public String getBizKey() {
        return bizKey;
    }

    public String getRequestId() {
        return requestId;
    }

    public String getVisibility() {
        return visibility;
    }

    @Override
    public String toString() {
        return "InitRequest{fileName='" + fileName + '\''
                + ", size=" + size
                + ", contentType='" + contentType + '\''
                + ", sha256='" + sha256 + '\''
                + ", bizKey='" + bizKey + '\''
                + ", requestId='" + requestId + '\''
                + ", visibility='" + visibility + '\''
                + '}';
    }

    /**
     * 分片初始化请求构建器。
     */
    public static final class Builder {

        private String fileName;

        private Long size;

        private String contentType;

        private String sha256;

        private String bizKey;

        private String requestId;

        private String visibility;

        private Builder() {
        }

        public Builder fileName(String fileName) {
            this.fileName = fileName;
            return this;
        }

        public Builder size(Long size) {
            this.size = size;
            return this;
        }

        public Builder contentType(String contentType) {
            this.contentType = contentType;
            return this;
        }

        public Builder sha256(String sha256) {
            this.sha256 = sha256;
            return this;
        }

        public Builder bizKey(String bizKey) {
            this.bizKey = bizKey;
            return this;
        }

        public Builder requestId(String requestId) {
            this.requestId = requestId;
            return this;
        }

        /**
         * 可见性，取值见 {@link Visibility}；不设置则平台按 private 处理。
         */
        public Builder visibility(String visibility) {
            this.visibility = visibility;
            return this;
        }

        public InitRequest build() {
            return new InitRequest(this);
        }
    }
}
