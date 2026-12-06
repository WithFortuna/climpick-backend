package com.limbing.limbing.rank.internal.config;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import com.limbing.limbing.user.IntRange;

/**
 * [INTERNAL] 톺아보기 조건 구간 (RANK-004 ④).
 *
 * <p>구간 경계는 서버가 소유하고 클라이언트는 받은 목록을 그린다. 겹치는 구간은 한 사용자를 두 구간에
 * 동시에 넣고, 빈틈은 어느 구간에도 들지 않는 사용자를 만든다 — 둘 다 순위가 조용히 틀어지는 설정이라
 * 기동을 실패시킨다.
 */
@Validated
@ConfigurationProperties(prefix = "limbing.rank.lookback.bands")
public record LookbackBandProperties(
        List<GenderOption> gender,
        List<Band> ageBand,
        List<Band> weightBand,
        List<Band> heightBand,
        List<Band> reachBand
) {

    /** 성별 선택지. {@code code} 는 {@code users.gender} 값(MALE/FEMALE)이다. */
    public record GenderOption(String code, String label) {
    }

    /** 양 끝 포함 구간. {@code min}/{@code max} 가 null 이면 그쪽이 열려 있다. */
    public record Band(String code, String label, Integer min, Integer max) {

        public IntRange toRange() {
            return new IntRange(min, max);
        }
    }

    public enum Axis {
        AGE("age-band"),
        WEIGHT("weight-band"),
        HEIGHT("height-band"),
        REACH("reach-band");

        private final String propertyName;

        Axis(String propertyName) {
            this.propertyName = propertyName;
        }
    }

    private static final String PREFIX = "limbing.rank.lookback.bands.";

    public LookbackBandProperties {
        requireGenderOptions(gender);
        requireContiguousBands(Axis.AGE, ageBand);
        requireContiguousBands(Axis.WEIGHT, weightBand);
        requireContiguousBands(Axis.HEIGHT, heightBand);
        requireContiguousBands(Axis.REACH, reachBand);
        gender = List.copyOf(gender);
        ageBand = List.copyOf(ageBand);
        weightBand = List.copyOf(weightBand);
        heightBand = List.copyOf(heightBand);
        reachBand = List.copyOf(reachBand);
    }

    public List<Band> bandsOf(Axis axis) {
        return switch (axis) {
            case AGE -> ageBand;
            case WEIGHT -> weightBand;
            case HEIGHT -> heightBand;
            case REACH -> reachBand;
        };
    }

    public Optional<Band> findBand(Axis axis, String code) {
        return bandsOf(axis).stream().filter(band -> band.code().equals(code)).findFirst();
    }

    public Optional<GenderOption> findGender(String code) {
        return gender.stream().filter(option -> option.code().equals(code)).findFirst();
    }

    private static void requireGenderOptions(List<GenderOption> options) {
        if (options == null || options.isEmpty()) {
            throw new IllegalArgumentException(PREFIX + "gender must be configured");
        }
        Set<String> codes = new HashSet<>();
        for (GenderOption option : options) {
            if (option == null || isBlank(option.code()) || isBlank(option.label())) {
                throw new IllegalArgumentException(PREFIX + "gender requires a code and a label for every entry");
            }
            if (!codes.add(option.code())) {
                throw new IllegalArgumentException(PREFIX + "gender declares " + option.code() + " twice");
            }
        }
    }

    /**
     * 오름차순으로 빈틈·겹침 없이 이어져야 한다. 정수 입력이라 다음 구간의 하한은 앞 구간 상한 + 1 이다.
     * 열린 끝(null)은 첫 구간의 하한과 끝 구간의 상한에만 허용한다 — 가운데가 열리면 그 뒤 구간과 반드시 겹친다.
     */
    private static void requireContiguousBands(Axis axis, List<Band> bands) {
        String name = PREFIX + axis.propertyName;
        if (bands == null || bands.isEmpty()) {
            throw new IllegalArgumentException(name + " must be configured");
        }
        Set<String> codes = new HashSet<>();
        Band previous = null;
        for (int index = 0; index < bands.size(); index++) {
            Band band = bands.get(index);
            if (band == null || isBlank(band.code()) || isBlank(band.label())) {
                throw new IllegalArgumentException(name + " requires a code and a label for every band");
            }
            if (!codes.add(band.code())) {
                throw new IllegalArgumentException(name + " declares " + band.code() + " twice");
            }
            if (band.min() == null && index != 0) {
                throw new IllegalArgumentException(name + ": only the first band may have an open min, but "
                        + band.code() + " does");
            }
            if (band.max() == null && index != bands.size() - 1) {
                throw new IllegalArgumentException(name + ": only the last band may have an open max, but "
                        + band.code() + " does");
            }
            if (band.min() != null && band.max() != null && band.min() > band.max()) {
                throw new IllegalArgumentException(name + ": " + band.code() + " has min greater than max");
            }
            if (previous != null && band.min() != previous.max() + 1) {
                throw new IllegalArgumentException(name + ": " + band.code() + " must start right after "
                        + previous.code() + " (expected min " + (previous.max() + 1) + ", got " + band.min() + ")");
            }
            previous = band;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
