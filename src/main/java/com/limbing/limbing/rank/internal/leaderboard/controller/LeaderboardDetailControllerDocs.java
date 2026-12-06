package com.limbing.limbing.rank.internal.leaderboard.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardDetailResponse;

@Tag(name = "Rank", description = "랭크 보드 API")
interface LeaderboardDetailControllerDocs {

    @Operation(summary = "리더보드 내 점수 상세 조회",
            description = """
                    내 레이팅이 어떤 기록으로 만들어졌는지 보여 준다(RANK-003 ⑤). 본인 것만 조회할 수 있다.

                    **레이팅·순위** — `rating.value`·`rank`·`sameTierRank` 는 프로필·리더보드 목록과 같은 저장값이다.
                    `total`·`sameTierTotal` 은 각 탭의 모집단 인원이다.

                    **반영 기록** — 창은 사용자 타임존 기준 최근 6개월이고, 영상 있는 완등 중 통합 난이도가 매핑된 기록을
                    `score_value` 내림차순 → 등반일 내림차순 → 기록 ID 내림차순으로 세운 앞 200개다. 201번째부터·창 밖·
                    영상 없음·실패·미매핑 기록은 싣지 않는다. `rating.sampleCount` 는 반영 기록 수다.

                    **요약** — `highestDifficulty` 는 반영 기록 중 최고 통합 난이도다. `visitedGymCount` 는 200 절단 전
                    창 안 표본 전체의 고유 암장 수다.

                    **월별 추이** — `monthlyTrend` 는 6개월 창이 걸친 달력의 달 전부(보통 7칸, 오래된 달부터)이며, 칸마다 그 달
                    말일(이번 달은 오늘)로 끝나는 6개월 창으로 다시 계산한 레이팅 `rating` 이다. 헤더 레이팅과 같은 공식·스케일(소수 1자리)이고
                    마지막 칸은 오늘 기준 재계산값이라 저장값 갱신 전에는 `rating.value` 와 잠깐 다를 수 있다. 지금의 기록·난이도 매핑으로
                    계산하므로 지난 칸도 기록 수정에 따라 바뀐다. 그 창에 표본이 없던 달은 `rating: null` 이다.

                    **페이지네이션** — `records` 만 커서로 나뉜다. `nextCursor` 를 다음 요청의 `cursor` 로 넘긴다. `size` 는 1~50(기본 20)이며
                    범위 밖은 가까운 끝값으로 맞춘다. 나머지 필드는 페이지마다 같은 값이다.

                    **언랭크** — 레이팅이 없으면 200 으로 `rating.available: false`, 순위 null, 추이·기록 빈 배열이다.
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공(언랭크 포함)"),
        @ApiResponse(responseCode = "401", description = "인증되지 않은 사용자",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "UNAUTHORIZED", "message": "Unauthorized", "data": null}
                                """)))
    })
    LeaderboardDetailResponse getMyDetail(
            @Parameter(hidden = true) Long userId,
            @Parameter(description = "records 다음 페이지 커서. 첫 페이지는 생략") String cursor,
            @Parameter(description = "records 페이지 크기(1~50, 기본 20)") int size
    );
}
