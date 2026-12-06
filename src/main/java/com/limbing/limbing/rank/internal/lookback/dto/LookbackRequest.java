package com.limbing.limbing.rank.internal.lookback.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * [INTERNAL] 톺아보기 목록 조회 요청 (RANK-004 ⑥).
 *
 * <p>기간·범위를 enum 이 아니라 문자열로 받는다. enum 바인딩이 실패하면 스프링이 타입 변환 예외를 먼저 던져
 * {@code RANK_INVALID_FILTER} 를 낼 기회가 사라진다 — 값 판정은 비즈니스 검증이라 서비스가 한다(convention §1).
 */
@Schema(description = "톺아보기 목록 조회 요청")
public record LookbackRequest(
        @Schema(description = "기간. 생략하면 ALL. ALL=하한 없음, YEAR=올해, MONTH=year·month 의 달. 올해·미래 달 판정은 내 timezone 기준",
                example = "MONTH", allowableValues = {"ALL", "YEAR", "MONTH"})
        String period,

        @Schema(description = "period=MONTH 일 때 연도(필수)", example = "2026")
        Integer year,

        @Schema(description = "period=MONTH 일 때 월 1~12(필수). 이번 달 이후는 400 RANK_FUTURE_PERIOD", example = "8")
        Integer month,

        @Schema(description = "범위. 생략하면 ALL. CREW=crewId 크루의 현재 멤버, FOLLOWING=내가 팔로우하는 사용자 + 나",
                example = "ALL", allowableValues = {"ALL", "CREW", "FOLLOWING"})
        String scope,

        @Schema(description = "scope=CREW 일 때 크루 ID(필수). 내가 그 크루의 활동 멤버가 아니면 403", example = "7")
        Long crewId,

        @Schema(description = "성별 조건 코드(GET /ranks/lookback/filters 의 gender)", example = "MALE")
        String gender,

        @Schema(description = "나이대 조건 코드", example = "AGE_20S")
        String ageBand,

        @Schema(description = "체중 조건 코드", example = "WEIGHT_66_75")
        String weightBand,

        @Schema(description = "키 조건 코드", example = "HEIGHT_176_185")
        String heightBand,

        @Schema(description = "리치(에이프 인덱스) 조건 코드", example = "REACH_PLUS")
        String reachBand,

        @Schema(description = "이전 응답의 nextCursor. 생략하면 첫 페이지")
        String cursor,

        @Schema(description = "페이지 크기. 기본 20. 1~50 밖이면 가까운 끝으로 맞춘다", example = "20")
        Integer size
) implements LookbackFilterParams {
}
