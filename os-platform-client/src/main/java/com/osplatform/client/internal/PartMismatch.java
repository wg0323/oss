package com.osplatform.client.internal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 40905 差异明细：驱动最多两轮补传/重传。
 *
 * @author os-platform
 */
final class PartMismatch {

    private final List<Integer> missing;

    private final List<Integer> unreported;

    private final List<Integer> tooSmall;

    private final List<Integer> etagMismatch;

    private PartMismatch(List<Integer> missing, List<Integer> unreported, List<Integer> tooSmall,
                         List<Integer> etagMismatch) {
        this.missing = missing;
        this.unreported = unreported;
        this.tooSmall = tooSmall;
        this.etagMismatch = etagMismatch;
    }

    static PartMismatch from(Object data) {
        if (!(data instanceof Map)) {
            return new PartMismatch(Collections.<Integer>emptyList(), Collections.<Integer>emptyList(),
                    Collections.<Integer>emptyList(), Collections.<Integer>emptyList());
        }
        Map<?, ?> map = (Map<?, ?>) data;
        List<Integer> etagMismatchNumbers = new ArrayList<>();
        Object mismatch = map.get("etagMismatch");
        if (mismatch instanceof List) {
            for (Object item : (List<?>) mismatch) {
                if (item instanceof Map) {
                    Integer number = toInteger(((Map<?, ?>) item).get("partNumber"));
                    if (number != null) {
                        etagMismatchNumbers.add(number);
                    }
                }
            }
        }
        return new PartMismatch(toIntegers(map.get("missing")), toIntegers(map.get("unreported")),
                toIntegers(map.get("tooSmall")), etagMismatchNumbers);
    }

    /**
     * 需要重传的分片号：缺失、服务端未收到、ETag 不一致与非末片过小。
     */
    List<Integer> affectedPartNumbers() {
        List<Integer> numbers = new ArrayList<>();
        numbers.addAll(missing);
        numbers.addAll(unreported);
        numbers.addAll(tooSmall);
        numbers.addAll(etagMismatch);
        Collections.sort(numbers);
        return numbers;
    }

    private static List<Integer> toIntegers(Object value) {
        List<Integer> numbers = new ArrayList<>();
        if (value instanceof List) {
            for (Object item : (List<?>) value) {
                Integer number = toInteger(item);
                if (number != null) {
                    numbers.add(number);
                }
            }
        }
        Collections.sort(numbers);
        return numbers;
    }

    private static Integer toInteger(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value instanceof String) {
            try {
                return Integer.valueOf((String) value);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }
}
