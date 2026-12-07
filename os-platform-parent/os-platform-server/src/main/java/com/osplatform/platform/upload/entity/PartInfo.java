package com.osplatform.platform.upload.entity;

/**
 * 分片元数据（审计落库用），正确性以 MinIO ListParts 为准。
 *
 * @param partNumber 分片号（1 起）
 * @param etag       MinIO 返回的 ETag（去引号）
 * @param size       分片大小（字节）
 * @author os-platform
 */
public record PartInfo(int partNumber, String etag, long size) {
}
