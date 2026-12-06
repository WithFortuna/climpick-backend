package com.limbing.limbing.rank.internal.personalbest.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.limbing.limbing.rank.internal.personalbest.dto.PersonalBestRequest;
import com.limbing.limbing.rank.internal.personalbest.dto.PersonalBestResponse;

@Tag(name = "Rank", description = "랭크 보드 API")
interface PersonalBestControllerDocs {

    @Operation(summary = "Personal Best (암장별 내 최고 기록) 조회",
            description = """
                    내 영상 완등 기록을 암장·난이도 칩·기간으로 걸러 본다(RANK-006). 본인 전용이며 순위는 없다.
                    `gymId` 를 주면 그 암장, 생략하면 **전체 암장**이다.

                    **모집단** — 내 기록 중 완료(`COMPLETED`)·완등(`SUCCESS`)·삭제 안 됨·**영상 있음**·(고른 암장).
                    처리 중 기록과 영상 없는 기록은 빠진다. 전체 암장이면 비활성 암장의 기록도 빠진다.

                    **기간** — `period` 생략 시 MONTH. 경계는 **내 timezone** 의 날짜다. `year`·`month` 를 생략하면
                    이번 해·달이고, 응답 `period` 에 실제로 조회한 기간이 담긴다. 미래 해·달은 400.

                    **난이도 칩(difficulties)** — 기간 내 영상 완등이 1건 이상인 난이도, `sortOrder` 오름차순.
                    선택한 칩과 무관하게 기간 내 전부를 준다. `전체` 칩은 클라이언트가 붙인다.
                    - 암장을 고르면: 그 암장의 확정된 난이도(`type` COLOR·LABEL, Champion 과 같은 축). 칩 선택은
                      `gymDifficultyId`. 난이도를 입력하지 않았거나 검수 대기·비활성 난이도의 기록은 `전체` 에만 나온다.
                    - 전체 암장이면: 통합 난이도(`type` STANDARD, `standardDifficultyId`, `sortOrder` = 통합 난이도 점수).
                      암장마다 난이도 체계가 달라 암장을 넘나들며 비교할 수 있는 축은 통합 난이도뿐이다(리더보드와 같다).
                      칩 선택은 `standardDifficultyId`. 난이도를 입력하지 않았거나 통합 난이도에 매핑되지 않은 기록은
                      `전체` 에만 나온다.

                    **최고 기록(best)**
                    - 칩 생략(전체): 기간 내 가장 높은 난이도와 그 완등 수. 동률이면 최근 등반일.
                      전체 암장이면 통합 난이도 점수로 비교한다. 암장을 고르면 칩 난이도가 모두 통합 난이도에 매핑돼
                      있을 때만 통합 난이도 점수, 하나라도 미매핑이면 암장의 `sortOrder` 로 비교한다.
                    - 칩 지정: 그 난이도와 완등 수.
                    - 해당 기록이 없으면 null.

                    **그리드(rows)** — 선택한 칩·기간의 기록을 등반일 내림차순 → 기록 ID 내림차순으로, 한 번에 30건.
                    `nextCursor` 로 이어 받는다. `videoCount` 는 그리드 전체 건수다. 행마다 기록한 암장(`gym`)이 있다.
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공(기록이 없어도 200 에 빈 목록)"),
        @ApiResponse(responseCode = "400", description = "알 수 없는 기간, 월간인데 year·month 중 하나만 있음, "
                + "그 암장의 확정된 난이도가 아닌 gymDifficultyId, gymId 없이 준 gymDifficultyId, gymId 와 함께 준 "
                + "standardDifficultyId, 없는 standardDifficultyId(RANK_INVALID_FILTER), 미래 해·달(RANK_FUTURE_PERIOD)",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = {
                            @ExampleObject(name = "RANK_INVALID_FILTER", value = """
                                    {"success": false, "code": "RANK_INVALID_FILTER",
                                     "message": "Unknown or inconsistent rank filter", "data": null}
                                    """),
                            @ExampleObject(name = "RANK_FUTURE_PERIOD", value = """
                                    {"success": false, "code": "RANK_FUTURE_PERIOD",
                                     "message": "Ranks for a future period cannot be queried", "data": null}
                                    """)
                        })),
        @ApiResponse(responseCode = "401", description = "인증되지 않은 사용자",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "UNAUTHORIZED", "message": "Unauthorized", "data": null}
                                """))),
        @ApiResponse(responseCode = "404", description = "gymId 로 준 암장이 없거나 비활성",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_GYM_NOT_FOUND", "message": "Gym not found", "data": null}
                                """)))
    })
    PersonalBestResponse getPersonalBest(
            @Parameter(hidden = true) Long userId,
            PersonalBestRequest request
    );
}
