package com.limbing.limbing.user;

/**
 * 톺아보기 조건 필터 PUBLIC DTO (RANK-004 ④⑤). 각 조건은 null 이면 적용하지 않는다.
 *
 * <p>{@code gender} 는 enum 이름 문자열(MALE/FEMALE)이다 — 성별 enum 이 user 모듈 내부 타입이라 공개 타입에
 * 실을 수 없다({@link UserTierInfo} 의 tier 와 같은 이유).
 *
 * @param age      나이 구간. 나이 = {@code YEAR(now, UTC) − birth_year}
 * @param apeIndex 에이프 인덱스 구간. {@code reach_cm − height_cm} 이라 두 값이 모두 있어야 판정된다
 */
public record UserAttributeFilter(
        String gender,
        IntRange age,
        IntRange weightKg,
        IntRange heightCm,
        IntRange apeIndex
) {

    public static UserAttributeFilter none() {
        return new UserAttributeFilter(null, null, null, null, null);
    }

    public boolean isEmpty() {
        return gender == null && age == null && weightKg == null && heightCm == null && apeIndex == null;
    }
}
