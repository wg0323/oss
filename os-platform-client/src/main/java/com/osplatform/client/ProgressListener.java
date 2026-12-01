package com.osplatform.client;

/**
 * 上传进度回调；分片并发上传时报告的是聚合进度。
 *
 * @author os-platform
 */
public interface ProgressListener {

    /**
     * @param transferredBytes 已传输字节
     * @param totalBytes       文件总字节
     */
    void onProgress(long transferredBytes, long totalBytes);
}
