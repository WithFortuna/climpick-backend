package com.limbing.limbing.rank.internal.leaderboard.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리더보드(커서 기반 페이지네이션)")
public record LeaderboardResponse(

        @Schema(description = "내 카드. 매 페이지 같은 값이다")
        LeaderboardMeResponse me,

        @Schema(description = "순위 목록(레이팅 내림차순, 동점은 사용자 ID 오름차순)")
        List<LeaderboardRowResponse> rows,

        @Schema(description = "다음 페이지 커서. 다음 페이지가 없으면 null")
        String nextCursor,

        @Schema(description = "다음 페이지 존재 여부", example = "true")
        boolean hasNext,

        @Schema(description = "선택한 탭의 모집단 인원", example = "1532")
        long total
) {
}
