package com.osplatform.platform.upload.support;

import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;

/**
 * partSize 策略：档位 8~4096 MiB，优先满足 ≤1000 片，其次 ≤10000 片（设计 §5.2）。
 *
 * @author os-platform
 */
public final class PartSizePolicy {

    private static final int MIB = 1024 * 1024;

    private static final int[] TIERS_MIB = {8, 16, 32, 64, 128, 256, 512, 1024, 2048, 4096};

    private static final int SOFT_PART_LIMIT = 1000;

    private static final int HARD_PART_LIMIT = 10000;

    private PartSizePolicy() {
    }

    public static PartSizeOption compute(long size) {
        for (int tier : TIERS_MIB) {
            long partSize = (long) tier * MIB;
            long partCount = (size + partSize - 1) / partSize;
            if (partCount <= SOFT_PART_LIMIT) {
                return new PartSizeOption((int) partSize, (int) partCount);
            }
        }
        for (int tier : TIERS_MIB) {
            long partSize = (long) tier * MIB;
            long partCount = (size + partSize - 1) / partSize;
            if (partCount <= HARD_PART_LIMIT) {
                return new PartSizeOption((int) partSize, (int) partCount);
            }
        }
        throw new BizException(ErrorCode.PART_RULE_VIOLATION, "文件过大，无法在上限片数内分片");
    }

    /**
     * 计算结果：分片大小（字节）与分片数。
     *
     * @param partSizeBytes 分片大小（字节）
     * @param partCount     分片数
     */
    public record PartSizeOption(int partSizeBytes, int partCount) {
    }
}
