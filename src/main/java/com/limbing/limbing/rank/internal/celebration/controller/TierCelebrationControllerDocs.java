package com.limbing.limbing.rank.internal.celebration.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.limbing.limbing.rank.internal.celebration.dto.TierCelebrationResponse;
import com.limbing.limbing.rank.internal.celebration.dto.TierCelebrationSeenRequest;

@Tag(name = "Rank", description = "랭크 보드 API")
interface TierCelebrationControllerDocs {

    @Operation(summary = "티어 승급 연출 조회",
            description = """
                    승급 연출을 보여 줘야 하는지 서버가 판단해 돌려준다(RANK-009). 본인 것만 조회한다.

                    **pending** — 현재 티어가 있고, BRONZE 가 아니고, 마지막으로 연출을 본 티어(`celebratedTier`)보다 높을 때 true.
                    `celebratedTier` 가 null 이면 SILVER 이상은 모두 true. 디비전만 오른 경우는 false 다.

                    **tier · division** — 현재 값. 언랭크면 `tier` null·`pending` false, MASTER 는 `division` null.

                    앱 진입·포그라운드 복귀·푸시 수신·무음 데이터 메시지(`type: TIER_CELEBRATION_PENDING`) 수신 때 호출한다.
                    푸시 payload 는 근거가 아니다 — 연출 여부는 항상 이 응답으로 정한다. 연출이 끝나면 `seen` 을 보낸다.
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "조회 성공(언랭크 포함)",
                content = @Content(mediaType = "application/json",
                        examples = @ExampleObject(value = """
                                {"success": true, "code": "OK", "message": "OK",
                                 "data": {"pending": true, "tier": "GOLD", "division": 2, "celebratedTier": "SILVER"}}
                                """))),
        @ApiResponse(responseCode = "401", description = "인증되지 않은 사용자",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "UNAUTHORIZED", "message": "Unauthorized", "data": null}
                                """)))
    })
    TierCelebrationResponse getTierCelebration(@Parameter(hidden = true) Long userId);

    @Operation(summary = "티어 승급 연출 확인",
            description = """
                    연출이 끝나고 닫힐 때 조회 응답의 `tier` 를 담아 보낸다(RANK-009).

                    받은 `tier` 가 저장값보다 높을 때만 덮어쓰고, 같거나 낮으면 무시한다 — 조회와 재생 사이에 또 올랐을 때
                    그 위 티어의 연출을 지우지 않기 위해서다. 받은 값은 현재 티어로 잘라 저장하며(조회 뒤 강등된 경우), 언랭크면
                    무시한다. 멱등하다. 실패하면 클라이언트는 무시해도 된다: 다음 조회에서
                    또 pending 이면 한 번 더 보여 준다.
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "확인 성공(무시된 경우 포함)"),
        @ApiResponse(responseCode = "400", description = "tier 누락(METHOD_ARGUMENT_NOT_VALID) 또는 알 수 없는 값(BAD_REQUEST)",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = {
                            @ExampleObject(name = "tier 누락", value = """
                                    {"success": false, "code": "METHOD_ARGUMENT_NOT_VALID", "message": "tier: must not be null", "data": null}
                                    """),
                            @ExampleObject(name = "알 수 없는 tier", value = """
                                    {"success": false, "code": "BAD_REQUEST", "message": "tier: allowed values are [BRONZE, SILVER, GOLD, EMERALD, DIAMOND, RUBY, MASTER]", "data": null}
                                    """)
                        })),
        @ApiResponse(responseCode = "401", description = "인증되지 않은 사용자",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "UNAUTHORIZED", "message": "Unauthorized", "data": null}
                                """)))
    })
    void markSeen(@Parameter(hidden = true) Long userId, TierCelebrationSeenRequest request);
}
