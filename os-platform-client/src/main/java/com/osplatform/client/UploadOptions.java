package com.osplatform.client;

/**
 * 上传选项；未显式设置的字段取默认值。
 *
 * @author os-platform
 */
public final class UploadOptions {

    public static final int DEFAULT_CONCURRENCY = 4;

    public static final int DEFAULT_PART_RETRY_MAX = 3;

    public static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    private final String fileName;

    private final String contentType;

    private final String bizKey;

    private final String sha256;

    private final String visibility;

    private final int concurrency;

    private final int partRetryMax;

    private final ProgressListener progressListener;

    private final boolean resume;

    private UploadOptions(Builder builder) {
        this.fileName = builder.fileName;
        this.contentType = builder.contentType;
        this.bizKey = builder.bizKey;
        this.sha256 = builder.sha256;
        this.visibility = builder.visibility;
        this.concurrency = builder.concurrency;
        this.partRetryMax = builder.partRetryMax;
        this.progressListener = builder.progressListener;
        this.resume = builder.resume;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public String getBizKey() {
        return bizKey;
    }

    public String getSha256() {
        return sha256;
    }

    /**
     * 可见性，取值见 {@link Visibility}；未设置时平台按 private 处理。
     */
    public String getVisibility() {
        return visibility;
    }

    public int getConcurrency() {
        return concurrency;
    }

    public int getPartRetryMax() {
        return partRetryMax;
    }

    public ProgressListener getProgressListener() {
        return progressListener;
    }

    public boolean isResume() {
        return resume;
    }

    @Override
    public String toString() {
        return "UploadOptions{fileName='" + fileName + '\''
                + ", contentType='" + contentType + '\''
                + ", bizKey='" + bizKey + '\''
                + ", sha256='" + sha256 + '\''
                + ", visibility='" + visibility + '\''
                + ", concurrency=" + concurrency
                + ", partRetryMax=" + partRetryMax
                + ", resume=" + resume
                + '}';
    }

    /**
     * 上传选项构建器。
     */
    public static final class Builder {

        private String fileName;

        private String contentType = DEFAULT_CONTENT_TYPE;

        private String bizKey;

        private String sha256;

        private String visibility;

        private int concurrency = DEFAULT_CONCURRENCY;

        private int partRetryMax = DEFAULT_PART_RETRY_MAX;

        private ProgressListener progressListener;

        private boolean resume = true;

        private Builder() {
        }

        public Builder fileName(String fileName) {
            this.fileName = fileName;
            return this;
        }

        public Builder contentType(String contentType) {
            this.contentType = contentType;
            return this;
        }

        public Builder bizKey(String bizKey) {
            this.bizKey = bizKey;
            return this;
        }

        public Builder sha256(String sha256) {
            this.sha256 = sha256;
            return this;
        }

        /**
         * 可见性，取值见 {@link Visibility}；需要直链时传 {@link Visibility#PUBLIC}。
         */
        public Builder visibility(String visibility) {
            this.visibility = visibility;
            return this;
        }

        public Builder concurrency(int concurrency) {
            this.concurrency = concurrency;
            return this;
        }

        public Builder partRetryMax(int partRetryMax) {
            this.partRetryMax = partRetryMax;
            return this;
        }

        public Builder progressListener(ProgressListener progressListener) {
            this.progressListener = progressListener;
            return this;
        }

        public Builder resume(boolean resume) {
            this.resume = resume;
            return this;
        }

        public UploadOptions build() {
            if (concurrency < 1 || concurrency > 8) {
                throw new IllegalArgumentException("concurrency 取值范围为 1~8");
            }
            if (partRetryMax < 1) {
                throw new IllegalArgumentException("partRetryMax 必须大于 0");
            }
            return new UploadOptions(this);
        }
    }
}
