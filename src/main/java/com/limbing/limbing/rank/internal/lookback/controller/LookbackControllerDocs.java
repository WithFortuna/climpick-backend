package com.limbing.limbing.rank.internal.lookback.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.limbing.limbing.rank.internal.lookback.dto.LookbackDetailRequest;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackDetailResponse;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackFiltersResponse;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackRequest;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackResponse;

@Tag(name = "Rank", description = "랭크 보드 API")
interface LookbackControllerDocs {

    @Operation(summary = "톺아보기 조건 구간 목록 조회",
            description = """
                    톺아보기 조건 버튼에 그릴 선택지(코드·라벨·경계)를 조회한다(RANK-004 ④).

                    - 구간 경계는 서버 설정이 소유한다. 클라이언트는 경계를 하드코딩하지 않고 이 목록을 그린다.
                    - `min`·`max` 는 **양 끝 포함**이며 null 이면 그쪽이 열려 있다(첫·끝 구간).
                    - 나이 = 올해(UTC) − 출생 연도. 리치는 **에이프 인덱스**(팔 길이 − 키)로 나누며 두 값이 모두 있어야 판정된다.
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공"),
        @ApiResponse(responseCode = "401", description = "인증되지 않은 사용자",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "UNAUTHORIZED", "message": "Unauthorized", "data": null}
                                """)))
    })
    LookbackFiltersResponse getFilters();

    @Operation(summary = "톺아보기 목록 조회",
            description = """
                    기간 × 범위 × 조건으로 고른 모집단의 랭킹을 조회한다(RANK-004 ⑥).

                    **레이팅**
                    - `[Σ score_value(기간 안 표본 전부) + 2,000 × (1 − 0.99^n)] ÷ 20`. 리더보드와 달리 **상위 200 절단이 없다**.
                    - 표본 = 영상 있는 완등 기록 중 통합 난이도에 매핑된 것. 기간 안 표본이 없는 사용자는 모집단 밖이다.
                    - 행의 `rating.maxSampleSize` 는 항상 null 이다(상한 없음). 행의 `tier` 는 프로필 레이팅 기준 배지다.

                    **기간** — `period` 생략 시 ALL. 올해·미래 달 판정은 내 `timezone` 기준
                    - ALL = 하한 없음, YEAR = 올해 1월 1일부터, MONTH = `year`·`month` 의 달(둘 다 필수, 미래 달은 400).

                    **범위** — `scope` 생략 시 ALL
                    - CREW = `crewId` 크루의 **현재** 활동 멤버. 내가 그 크루의 활동 멤버가 아니면 403.
                    - FOLLOWING = 내가 팔로우하는 사용자 + 나.

                    **조건**
                    - 코드는 `GET /api/v1/ranks/lookback/filters` 의 값이다. 모르는 코드는 400 `RANK_INVALID_FILTER`.
                    - 조건이 켜지면 그 속성을 입력하지 않은 사용자는 모집단에서 빠진다.

                    **내 카드(me)**
                    - `rank` 가 null 이면 `excludedReason` 으로 이유를 준다. 아래 순서로 판정한다.
                      1. `MISSING_ATTRIBUTE` — 켜진 조건의 내 속성 미입력(프로필 입력 유도)
                      2. `OUT_OF_FILTER` — 내 속성이 선택한 구간 밖(예: 30대가 20대 조건을 조회)
                      3. `UNRANKED` — 기간 안 표본 없음
                    - `rating` 은 순위에 없어도 기간 레이팅을 담는다.

                    **정렬·페이지**
                    - `rating DESC, userId ASC`. 동점은 같은 순위이고 다음 순위는 인원만큼 건너뛴다(1·2·2·4).
                    - `total` 은 이 필터 모집단 인원이다. 커서는 `nextCursor` 를 그대로 넘긴다. `size` 기본 20, 1~50 밖이면 가까운 끝으로 맞춘다.
                    - 나와 어느 방향이든 차단 관계인 행은 `blocked=true` 이고 닉네임·프로필·홈짐·티어가 null 이다. 순위·레이팅은 남는다.
                    - 순위는 필터 조합마다 10분 캐시된다. 기록 변경은 최대 10분 늦게 반영될 수 있다.

                    **filterSummary** — 기간 → 범위 → 나이 → 성별 → 체중 → 키 → 리치 순의 표시 문자열.
                    예: `["2026년 8월", "크루 주말볼더", "20대", "남자"]`
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공"),
        @ApiResponse(responseCode = "400", description = "미래 달, 알 수 없는 기간·범위·조건 코드, CREW 인데 crewId 없음",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = {
                            @ExampleObject(name = "RANK_FUTURE_PERIOD", value = """
                                    {"success": false, "code": "RANK_FUTURE_PERIOD",
                                     "message": "Ranks for a future period cannot be queried", "data": null}
                                    """),
                            @ExampleObject(name = "RANK_INVALID_FILTER", value = """
                                    {"success": false, "code": "RANK_INVALID_FILTER",
                                     "message": "Unknown or inconsistent rank filter", "data": null}
                                    """)
                        })),
        @ApiResponse(responseCode = "401", description = "인증되지 않은 사용자",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "UNAUTHORIZED", "message": "Unauthorized", "data": null}
                                """))),
        @ApiResponse(responseCode = "403", description = "크루 범위인데 내가 그 크루의 활동 멤버가 아님",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_CREW_FORBIDDEN",
                                 "message": "Only active members can view the crew ranking", "data": null}
                                """)))
    })
    LookbackResponse getRanking(
            @Parameter(hidden = true) Long viewerId,
            LookbackRequest request
    );

    @Operation(summary = "톺아보기 내 점수 상세 조회",
            description = """
                    목록과 같은 필터로 내 점수 상세를 조회한다(RANK-004 ⑦). 필터 파라미터·검증·에러는 목록과 같다.

                    - `rating`·`rank`·`excludedReason` 은 같은 필터의 목록 응답 `me` 와 같다.
                    - `completedCount` = 기간 안 표본 수(레이팅의 n). `visitedGymCount` = 그 표본의 고유 암장 수.
                    - `highestDifficulty` = 표본 중 가장 높은 통합 난이도. 표본이 없으면 null.

                    **점수 추이(trend)** — `unit` 생략 시 MONTH
                    - 구간별 `Σ score_value`(**배점 합, ÷20 전**)다. 헤더 레이팅과 스케일이 다르므로 "배점 합"으로 표기한다.
                    - 첫 표본 구간부터 마지막 표본 구간까지 빈 구간 없이 0 으로 잇는다. 표본이 없으면 빈 배열.
                    - 라벨: DAY=ISO 날짜, WEEK=그 주 **월요일**(ISO 8601) 날짜, MONTH=`yyyy-MM`, YEAR=`yyyy`.
                    - 구간이 366개를 넘으면 최근 366개만 담고 `truncated=true` 다.

                    **기록 목록(records)**
                    - 기간 안 표본 전부를 `climbDate DESC, recordId DESC` 로. `score` 는 그 기록이 더한 배점이다.
                    - `nextCursor` 로 이어 받는다. `size` 기본 20, 1~50 밖이면 가까운 끝으로 맞춘다.
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공"),
        @ApiResponse(responseCode = "400", description = "미래 달, 알 수 없는 기간·범위·조건·단위 코드, CREW 인데 crewId 없음",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_INVALID_FILTER",
                                 "message": "Unknown or inconsistent rank filter", "data": null}
                                """))),
        @ApiResponse(responseCode = "401", description = "인증되지 않은 사용자",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "UNAUTHORIZED", "message": "Unauthorized", "data": null}
                                """))),
        @ApiResponse(responseCode = "403", description = "크루 범위인데 내가 그 크루의 활동 멤버가 아님",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_CREW_FORBIDDEN",
                                 "message": "Only active members can view the crew ranking", "data": null}
                                """)))
    })
    LookbackDetailResponse getMyDetail(
            @Parameter(hidden = true) Long viewerId,
            LookbackDetailRequest request
    );
}
