package com.limbing.limbing.gym;

/**
 * 암장 난이도의 표기 PUBLIC DTO.
 *
 * <p>{@code type} 이 {@code COLOR} 면 {@code name} 은 색 코드(RED 등), {@code hexCode} 는 그 암장이
 * 실제로 쓰는 색이다. {@code LABEL} 이면 {@code name} 은 자유 표기(V3 등)이고 {@code hexCode} 는 null 이다.
 *
 * <p>아직 검수되지 않아 색 코드가 정해지지 않은 항목은 {@code name} 이 null 이다 — 클라이언트는
 * {@code hexCode} 로 그린다.
 */
public record DifficultyNaming(
        String type,
        String name,
        String hexCode
) {
}
