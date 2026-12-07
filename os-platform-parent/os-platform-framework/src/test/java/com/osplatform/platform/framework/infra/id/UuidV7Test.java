package com.osplatform.platform.framework.infra.id;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UUIDv7 格式、版本位、变体位、唯一性与时间有序。
 *
 * @author os-platform
 */
class UuidV7Test {

    private static final String UUID_V7_PATTERN =
            "^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$";

    @Test
    void generatesRfc9562Format() {
        String uuid = UuidV7.generate();

        assertThat(uuid).hasSize(36).matches(UUID_V7_PATTERN);
    }

    @Test
    void generatesUniqueValues() {
        Set<String> values = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            values.add(UuidV7.generate());
        }

        assertThat(values).hasSize(2000);
    }

    @Test
    void laterGenerationSortsAfterEarlier() throws InterruptedException {
        String first = UuidV7.generate();
        Thread.sleep(3);
        String second = UuidV7.generate();

        assertThat(second).isGreaterThan(first);
    }
}
