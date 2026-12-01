package com.osplatform.client;

/**
 * 普通上传预签名请求（低层方法）。
 *
 * @author os-platform
 */
public final class PresignRequest {

    private final String fileName;

    private final Long size;

    private final String contentType;

    private final String sha256;

    private final String bizKey;

    private final String visibility;

    private PresignRequest(Builder builder) {
        this.fileName = builder.fileName;
        this.size = builder.size;
        this.contentType = builder.contentType;
        this.sha256 = builder.sha256;
        this.bizKey = builder.bizKey;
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

    public String getVisibility() {
        return visibility;
    }

    @Override
    public String toString() {
        return "PresignRequest{fileName='" + fileName + '\''
                + ", size=" + size
                + ", contentType='" + contentType + '\''
                + ", sha256='" + sha256 + '\''
                + ", bizKey='" + bizKey + '\''
                + ", visibility='" + visibility + '\''
                + '}';
    }

    /**
     * 普通上传请求构建器。
     */
    public static final class Builder {

        private String fileName;

        private Long size;

        private String contentType;

        private String sha256;

        private String bizKey;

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

        /**
         * 可见性，取值见 {@link Visibility}；不设置则平台按 private 处理。
         */
        public Builder visibility(String visibility) {
            this.visibility = visibility;
            return this;
        }

        public PresignRequest build() {
            return new PresignRequest(this);
        }
    }
}
