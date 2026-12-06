package com.limbing.limbing.user;

/**
 * 양 끝 포함 정수 구간 PUBLIC DTO. {@code min}/{@code max} 가 null 이면 그쪽이 열려 있다.
 */
public record IntRange(Integer min, Integer max) {

    public IntRange {
        if (min != null && max != null && min > max) {
            throw new IllegalArgumentException("min must not exceed max: " + min + " > " + max);
        }
    }

    public boolean contains(int value) {
        return (min == null || value >= min) && (max == null || value <= max);
    }
}
