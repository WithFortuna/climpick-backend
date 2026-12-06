package com.limbing.limbing.rank.internal.gymvisit.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.limbing.limbing.rank.internal.gymvisit.dto.GymVisitRequest;
import com.limbing.limbing.rank.internal.gymvisit.dto.GymVisitResponse;

@Tag(name = "Rank", description = "랭크 보드 API")
interface GymVisitControllerDocs {

    @Operation(summary = "지도 (암장별 방문 빈도) 조회",
            description = """
                    선택한 기간에 어느 암장을 얼마나 자주 갔는지 조회한다(RANK-007). 본인 전용이며 순위는 없다.

                    **모집단** — 내 기록 중 완료(`COMPLETED`)·삭제 안 됨. **영상·완등 여부와 무관**하다(기록이 있으면 방문).
                    통계 탭(HISTORY-004)과 같은 모집단이라 같은 달의 "방문한 암장" 수치와 같다.

                    **기간** — `period` 생략 시 MONTH. 경계는 **내 timezone** 의 날짜다. `year`·`month` 를 생략하면
                    이번 해·달이고, 응답 `period` 에 실제로 조회한 기간이 담긴다. 미래 해·달은 400.

                    **집계**
                    - `visitCount` = 그 암장에 기록을 남긴 고유 날짜 수(하루 두 암장 = 각 1회, 같은 암장 하루 두 번 = 1회).
                    - `completedCount` = 완등 기록 건수(영상 무관).
                    - 정렬: 방문 횟수 내림차순 → 완등 수 내림차순 → 암장 이름 오름차순. 페이지네이션 없이 전부 준다.
                    - 좌표가 없는 암장은 `latitude`·`longitude` 가 null 이다(리스트에만 표시).
                    - 비활성 암장(암장이 아닌 데이터)은 목록과 `totalGyms` 에서 빠진다.
                    - 기간 내 기록이 없으면 `totalGyms: 0`, 빈 목록.
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공"),
        @ApiResponse(responseCode = "400", description = "알 수 없는 기간, 월간인데 year·month 중 하나만 있음"
                + "(RANK_INVALID_FILTER), 미래 해·달(RANK_FUTURE_PERIOD)",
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
                                """)))
    })
    GymVisitResponse getGymVisits(
            @Parameter(hidden = true) Long userId,
            GymVisitRequest request
    );
}
