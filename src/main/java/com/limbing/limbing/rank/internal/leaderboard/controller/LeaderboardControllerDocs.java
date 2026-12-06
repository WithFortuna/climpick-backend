package com.limbing.limbing.rank.internal.leaderboard.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardResponse;

@Tag(name = "Rank", description = "랭크 보드 API")
interface LeaderboardControllerDocs {

    @Operation(summary = "리더보드 목록 조회",
            description = """
                    전체 암장 · 최근 6개월 레이팅으로 매긴 전역 랭킹이다(RANK-003). 정렬 키는 프로필 레이팅과 같은 저장값이며
                    리더보드가 따로 계산하지 않는다.

                    **탭(scope)**
                    - `ALL`(기본): 레이팅이 산출된(`rating.available = true`) ACTIVE 사용자 전원.
                    - `SAME_TIER`: 내 티어 구간 `[티어 하한, 다음 티어 하한)` 안의 사용자(디비전 무관).
                      내가 언랭크면 400 `RANK_UNRANKED` 다.

                    **순위** — 동점은 같은 순위이고 다음 순위는 인원만큼 건너뛴다(1, 2, 2, 4). 동점 안의 나열은
                    사용자 ID 오름차순이며 우열을 뜻하지 않는다. 순위는 페이지와 무관하게 모집단 전체 기준이다.

                    **내 카드(me)** — 페이지·탭과 무관하게 항상 같은 값이다. 언랭크면 `tier`·`rank`·`sameTierRank` 가 null 이고
                    `rating.available` 이 false 다. `homeGym` 은 프로필 홈짐과 같은 규칙이다 — 지정 홈짐이 활성이면 그것,
                    아니면 완등 기록이 가장 많은 활성 암장, 둘 다 없으면 null.

                    **차단** — 내가 차단했거나 나를 차단한 사용자의 행은 모집단에서 빠지지 않고 `blocked: true` 로
                    닉네임·프로필 이미지·홈짐·티어를 null 로 가린다. 순위·레이팅은 그대로다.

                    **페이지네이션** — `nextCursor` 를 다음 요청의 `cursor` 로 넘긴다. `size` 는 1~50(기본 20)이며 범위 밖은 가까운 끝값으로 맞춘다.
                    해석할 수 없는 커서는 첫 페이지로 취급한다.

                    **갱신** — 레이팅 저장값이 바뀌는 주기를 따른다. 첫 페이지는 최대 10분 캐시될 수 있다(`me` 는 캐시하지 않는다).
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공"),
        @ApiResponse(responseCode = "400", description = "언랭크 사용자의 SAME_TIER 요청, 또는 알 수 없는 scope",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = {
                            @ExampleObject(name = "RANK_UNRANKED", value = """
                                    {"success": false, "code": "RANK_UNRANKED", "message": "Unranked users cannot view the same-tier leaderboard", "data": null}
                                    """),
                            @ExampleObject(name = "RANK_INVALID_FILTER", value = """
                                    {"success": false, "code": "RANK_INVALID_FILTER", "message": "Unknown or inconsistent rank filter", "data": null}
                                    """)
                        })),
        @ApiResponse(responseCode = "401", description = "인증되지 않은 사용자",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "UNAUTHORIZED", "message": "Unauthorized", "data": null}
                                """)))
    })
    LeaderboardResponse getLeaderboard(
            @Parameter(hidden = true) Long viewerId,
            @Parameter(description = "탭. ALL(기본) 또는 SAME_TIER", example = "ALL") String scope,
            @Parameter(description = "다음 페이지 커서. 첫 페이지는 생략") String cursor,
            @Parameter(description = "페이지 크기(1~50, 기본 20)") int size
    );
}
