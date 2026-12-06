package com.limbing.limbing.crew;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Crew 모듈이 외부에 노출하는 DTO.
 *
 * [핵심 개념] 엔티티(Crew)는 internal 패키지에 숨기고,
 * 다른 모듈에는 이 record(DTO)만 공유한다.
 * → 엔티티 변경이 다른 모듈에 전파되지 않음
 */
@Schema(description = "크루 정보 응답")
public record CrewResponse(
        @Schema(description = "크루 ID", example = "1")
        Long id,

        @Schema(description = "크루 이름", example = "클라이밍 초보 모임")
        String name,

        @Schema(description = "크루 소개", example = "주말마다 함께 클라이밍 즐겨요!")
        String bio,

        @Schema(description = "크루 프로필 이미지 URL", example = "https://cdn.example.com/crew/1.png")
        String profileUrl,

        @Schema(description = "크루장(리더) 사용자 ID", example = "42")
        Long leaderId,

        @Schema(description = "가입 방식", example = "APPROVAL", allowableValues = {"OPEN", "APPROVAL"})
        String joinType,

        @Schema(description = "크루 정원", example = "20")
        int capacity,

        @Schema(description = "현재 가입 인원 수(ACTIVE 멤버)", example = "12")
        int memberCount,

        @Schema(description = "크루 상태", example = "ACTIVE", allowableValues = {"ACTIVE", "DISBANDED"})
        String status,

        @Schema(description = "생성 시각", example = "2026-07-02T10:15:30Z")
        Instant createdAt,

        @Schema(description = "활동 정보 (주 활동 암장·요일·시간대·난이도). 도입 전 크루는 null", nullable = true)
        CrewActivityResponse activity,

        @Schema(description = "요청자와 크루의 관계. ACTIVE=내 크루, PENDING=가입 신청 중, NONE=관계 없음(거절·추방·탈퇴 포함). "
                + "요청자 컨텍스트가 없는 조회(모듈 간 호출)에서는 null",
                example = "NONE", allowableValues = {"ACTIVE", "PENDING", "NONE"}, nullable = true)
        String myMembershipStatus,

        @Schema(description = "이번 주 활동 요약(등반 인증 기준). 상세 조회에서만 채워지고 목록·탐색·모듈 간 호출에서는 null",
                nullable = true)
        CrewWeeklyActivityResponse weeklyActivity,

        @Schema(description = "오늘(조회자 타임존 기준) 등반 인증을 남긴 크루원 수. 내 크루 목록(GET /crews/my)에서만 채워지고 그 외에는 null",
                example = "3", nullable = true)
        Long todayCheckedInMemberCount
) {

    public CrewResponse withWeeklyActivity(CrewWeeklyActivityResponse weeklyActivity) {
        return new CrewResponse(id, name, bio, profileUrl, leaderId, joinType, capacity, memberCount, status,
                createdAt, activity, myMembershipStatus, weeklyActivity, todayCheckedInMemberCount);
    }

    public CrewResponse withTodayCheckedInMemberCount(long todayCheckedInMemberCount) {
        return new CrewResponse(id, name, bio, profileUrl, leaderId, joinType, capacity, memberCount, status,
                createdAt, activity, myMembershipStatus, weeklyActivity, todayCheckedInMemberCount);
    }
}
