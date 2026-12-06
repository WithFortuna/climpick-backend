package com.limbing.limbing.rank.internal.segment.controller;

import com.limbing.limbing.rank.internal.segment.dto.ChampionBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.KogBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.PacePusherBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.SegmentSummaryResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Segment Board", description = "암장별 세그먼트 보드(KOG · Pace Pusher · Champion) API (RANK-005)")
interface SegmentBoardControllerDocs {

    String COMMON_RULES = """

            **공통 규칙**
            - 활성 암장 1개 × 기간(`MONTH` = 이번 달, `YEAR` = 올해, 내 `timezone` 기준). 지난 달·해로 이동하지 않는다.
              비활성 암장은 없는 암장과 같이 404 다.
            - 세는 기록은 전부 **영상 있는** 기록이다(`COMPLETED`, 미삭제, 영상 URL 있음). 완등 = `SUCCESS`.
            - 탈퇴자는 모집단에서 빠진다. 차단 관계(어느 방향이든)는 순위·점수를 두고 `blocked=true`,
              `nickname`·`profileUrl` 을 null 로 가린다.
            - 동점은 동순위(1·2·2·4), 동순위 안의 나열은 `userId` 오름차순.
            - 티어는 싣지 않는다.
            - 순위는 조회 시 산출하고 같은 암장·기간·보드(·난이도) 단위로 최대 10분 캐시한다.
            """;

    String PAGING_RULES = """

            **페이지**
            - `size` 기본 20, 1~50 으로 맞춘다. `cursor` 는 직전 응답의 `nextCursor`. 해석할 수 없으면 첫 페이지다.
            - `me` 는 페이지와 무관하게 전체 모집단 기준 내 행이다. 모집단 밖이면 null.
            """;

    @Operation(summary = "세그먼트 보드 메인",
            description = """
                    세 보드의 1·2·3위와 내 행을 한 번에 조회한다.

                    - `kog.available=false` 면 통합 난이도 미매핑 암장이다. 이때 `kog.top` 은 비고 `kog.me` 는 null.
                    - Champion 난이도는 상세 목록의 기본 난이도 규칙(내가 완등한 가장 어려운 칩 → 가장 쉬운 칩)이다.
                      칩이 없으면 `champion.gymDifficulty` 는 null.
                    """ + COMMON_RULES)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공"),
        @ApiResponse(responseCode = "400", description = "알 수 없는 기간",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_INVALID_FILTER",
                                 "message": "Unknown or inconsistent rank filter", "data": null}
                                """))),
        @ApiResponse(responseCode = "404", description = "없는 암장",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_GYM_NOT_FOUND",
                                 "message": "Gym not found", "data": null}
                                """)))
    })
    SegmentSummaryResponse getSummary(
            @Parameter(hidden = true) Long viewerId,
            @Parameter(description = "암장 ID", example = "12") Long gymId,
            @Parameter(description = "기간", schema = @Schema(allowableValues = {"MONTH", "YEAR"},
                    defaultValue = "MONTH")) String period
    );

    @Operation(summary = "KOG 상세 목록",
            description = """
                    암장 × 기간 창의 레이팅 순위.

                    - 레이팅 = `[Σ score_value + 2,000 × (1 − 0.99^n)] ÷ 20`. 표본은 창 안의 영상 있는 완등 중
                      통합 난이도에 매핑된 기록 전부이며 상위 200 절단이 없다. `n` 은 표본 수다.
                    - `completedCount` 는 표본 수와 같고 `highestDifficulty` 는 표본 중 가장 높은 통합 난이도다.
                    - 통합 난이도 미매핑 암장이면 400 `RANK_GYM_UNMAPPED`.
                    """ + COMMON_RULES + PAGING_RULES)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공"),
        @ApiResponse(responseCode = "400", description = "통합 난이도 미매핑 암장 또는 알 수 없는 기간",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_GYM_UNMAPPED",
                                 "message": "This gym's difficulties are not mapped to standard difficulties",
                                 "data": null}
                                """))),
        @ApiResponse(responseCode = "404", description = "없거나 비활성인 암장",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_GYM_NOT_FOUND",
                                 "message": "Gym not found", "data": null}
                                """)))
    })
    KogBoardResponse getKog(
            @Parameter(hidden = true) Long viewerId,
            @Parameter(description = "암장 ID", example = "12") Long gymId,
            @Parameter(description = "기간", schema = @Schema(allowableValues = {"MONTH", "YEAR"},
                    defaultValue = "MONTH")) String period,
            @Parameter(description = "다음 페이지 커서") String cursor,
            @Parameter(description = "페이지 크기(1~50)", example = "20") int size
    );

    @Operation(summary = "Pace Pusher 상세 목록",
            description = """
                    방문 빈도 + 완등 수 순위.

                    - 점수 = `f(visitDays) + 10 × completedCount`, `f(v) = k × ln(1 + v / c0)`
                      (월간 k≈91.2 · c0=4.4, 연간 k≈1094.5 · c0=52.8). 소수 첫째 자리.
                    - `visitDays` = 영상 있는 기록의 고유 등반일 수(실패 기록도 방문이다).
                    - `completedCount` = 영상 있는 완등 기록 수(재완등 각각).
                    - 최소 방문 조건은 없다.
                    """ + COMMON_RULES + PAGING_RULES)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공"),
        @ApiResponse(responseCode = "400", description = "알 수 없는 기간",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_INVALID_FILTER",
                                 "message": "Unknown or inconsistent rank filter", "data": null}
                                """))),
        @ApiResponse(responseCode = "404", description = "없는 암장",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_GYM_NOT_FOUND",
                                 "message": "Gym not found", "data": null}
                                """)))
    })
    PacePusherBoardResponse getPacePusher(
            @Parameter(hidden = true) Long viewerId,
            @Parameter(description = "암장 ID", example = "12") Long gymId,
            @Parameter(description = "기간", schema = @Schema(allowableValues = {"MONTH", "YEAR"},
                    defaultValue = "MONTH")) String period,
            @Parameter(description = "다음 페이지 커서") String cursor,
            @Parameter(description = "페이지 크기(1~50)", example = "20") int size
    );

    @Operation(summary = "Champion 상세 목록",
            description = """
                    선택한 암장 난이도의 완등 건수 순위.

                    - 난이도 축은 암장 자체 난이도 중 확정된 것이다(검수 대기·비활성 제외). `difficulties` 칩은 기간 내 완등이 1건 이상인
                      난이도만 `sortOrder` 오름차순.
                    - `gymDifficultyId` 를 생략하면 내가 이 암장·기간에 완등한 가장 어려운 칩, 없으면 가장 쉬운 칩.
                      칩이 없으면 `selected` 는 null 이고 목록은 비어 있다.
                    - 이 암장의 확정된 난이도라면 완등 0건이어도 빈 목록으로 연다. 다른 암장의 난이도·검수 대기·비활성·
                      없는 id 는 400 `RANK_INVALID_FILTER`.
                    - `completedCount` = 영상 있는 완등 기록 수(재완등 각각), `lastClimbDate` = 최근 완등일.
                    """ + COMMON_RULES + PAGING_RULES)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공"),
        @ApiResponse(responseCode = "400", description = "이 암장의 확정된 난이도가 아니거나(검수 대기·비활성 포함), 알 수 없는 기간",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_INVALID_FILTER",
                                 "message": "Unknown or inconsistent rank filter", "data": null}
                                """))),
        @ApiResponse(responseCode = "404", description = "없는 암장",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_GYM_NOT_FOUND",
                                 "message": "Gym not found", "data": null}
                                """)))
    })
    ChampionBoardResponse getChampion(
            @Parameter(hidden = true) Long viewerId,
            @Parameter(description = "암장 ID", example = "12") Long gymId,
            @Parameter(description = "기간", schema = @Schema(allowableValues = {"MONTH", "YEAR"},
                    defaultValue = "MONTH")) String period,
            @Parameter(description = "암장 난이도 ID. 생략하면 기본 난이도", example = "7") Long gymDifficultyId,
            @Parameter(description = "다음 페이지 커서") String cursor,
            @Parameter(description = "페이지 크기(1~50)", example = "20") int size
    );
}
