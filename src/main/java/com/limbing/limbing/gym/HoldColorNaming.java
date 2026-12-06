package com.limbing.limbing.gym;

/**
 * 암장 홀드 색의 표기 PUBLIC DTO.
 *
 * <p>{@code name} 은 색 코드(RED 등), {@code hexCode} 는 그 암장이 실제로 쓰는 색이다.
 * 아직 검수되지 않아 색 코드가 정해지지 않은 색은 {@code name} 이 null 이다 —
 * 클라이언트는 {@code hexCode} 로 그린다.
 */
public record HoldColorNaming(
        String name,
        String hexCode
) {
}
