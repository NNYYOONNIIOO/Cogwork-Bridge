package com.cogwork.cogworkbridge.util;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collector;
import java.util.stream.Collectors;

public final class MoreCollectors {
    private MoreCollectors() { }

    /** Like Stream.toList(): encounter order, unmodifiable result, null elements allowed. */
    public static <T> Collector<T, ?, List<T>> toUnmodifiableList() {
        return Collectors.collectingAndThen(Collectors.toList(), Collections::unmodifiableList);
    }
}
