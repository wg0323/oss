package com.osplatform.client;

/**
 * 上传结果；instant=true 表示无需上传（秒传或 bizKey 命中已有可用文件）。
 *
 * @author os-platform
 */
public final class UploadResult {

    private final String fileId;

    private final boolean instant;

    private final long size;

    private final String sha256;

    public UploadResult(String fileId, boolean instant, long size, String sha256) {
        this.fileId = fileId;
        this.instant = instant;
        this.size = size;
        this.sha256 = sha256;
    }

    public String getFileId() {
        return fileId;
    }

    public boolean isInstant() {
        return instant;
    }

    public long getSize() {
        return size;
    }

    public String getSha256() {
        return sha256;
    }

    @Override
    public String toString() {
        return "UploadResult{fileId='" + fileId + '\''
                + ", instant=" + instant
                + ", size=" + size
                + ", sha256='" + sha256 + '\''
                + '}';
    }
}
