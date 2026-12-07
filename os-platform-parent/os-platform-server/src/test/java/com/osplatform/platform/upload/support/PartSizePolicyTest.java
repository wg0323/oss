package com.osplatform.platform.upload.support;

import com.osplatform.platform.common.BizException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * partSize 策略：档位与片数规则（详细设计 §3.3）。
 *
 * <p>注意：设计示例“5TiB→4096MiB×1280”与规则文字不一致；本实现按规则文字
 * （先取满足 ≤1000 片的最小档位，否则取满足 ≤10000 片的最小档位）。</p>
 *
 * @author os-platform
 */
class PartSizePolicyTest {

    private static final int MIB = 1024 * 1024;

    private static final long GIB = 1024L * MIB;

    @Test
    void oneGibUsesEightMibWith128Parts() {
        PartSizePolicy.PartSizeOption option = PartSizePolicy.compute(GIB);

        assertThat(option.partSizeBytes()).isEqualTo(8 * MIB);
        assertThat(option.partCount()).isEqualTo(128);
    }

    @Test
    void hundredGibUses128MibWith800Parts() {
        PartSizePolicy.PartSizeOption option = PartSizePolicy.compute(100 * GIB);

        assertThat(option.partSizeBytes()).isEqualTo(128 * MIB);
        assertThat(option.partCount()).isEqualTo(800);
    }

    @Test
    void smallFileUsesSingleEightMibPart() {
        PartSizePolicy.PartSizeOption option = PartSizePolicy.compute(2L * MIB);

        assertThat(option.partSizeBytes()).isEqualTo(8 * MIB);
        assertThat(option.partCount()).isEqualTo(1);
    }

    @Test
    void exactlySoftLimitStaysOnEightMib() {
        PartSizePolicy.PartSizeOption option = PartSizePolicy.compute(1000L * 8 * MIB);

        assertThat(option.partSizeBytes()).isEqualTo(8 * MIB);
        assertThat(option.partCount()).isEqualTo(1000);
    }

    @Test
    void oneByteOverSoftLimitMovesToNextTier() {
        PartSizePolicy.PartSizeOption option = PartSizePolicy.compute(1000L * 8 * MIB + 1);

        assertThat(option.partSizeBytes()).isEqualTo(16 * MIB);
        assertThat(option.partCount()).isEqualTo(501);
    }

    @Test
    void fiveTibFallsBackToHardLimitWithinTenThousandParts() {
        PartSizePolicy.PartSizeOption option = PartSizePolicy.compute(5L * 1024 * GIB);

        assertThat(option.partSizeBytes()).isEqualTo(1024 * MIB);
        assertThat(option.partCount()).isEqualTo(5120);
        assertThat(option.partCount()).isLessThanOrEqualTo(10000);
    }

    @Test
    void oversizedInputFailsRule() {
        assertThatThrownBy(() -> PartSizePolicy.compute(6000L * 1024 * GIB))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无法在上限片数内分片");
    }
}
