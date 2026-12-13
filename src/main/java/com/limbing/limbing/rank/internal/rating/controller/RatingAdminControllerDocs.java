package com.limbing.limbing.rank.internal.rating.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Rating Admin", description = "레이팅 운영 API")
interface RatingAdminControllerDocs {

    @Operation(summary = "전 사용자 레이팅 재계산",
            description = "레이팅 행이 있거나 최근 6 개월 안에 기록이 있는 사용자 전부의 레이팅을 다시 계산한다. "
                    + "요청은 바로 202 로 돌아오고 작업은 백그라운드에서 돈다. 결과는 서버 로그로 확인한다. "
                    + "레이팅 저장소 이전 배포 뒤, 이전 버전 인스턴스가 모두 내려간 다음에 한 번 실행한다.")
    @ApiResponses({
        @ApiResponse(responseCode = "202", description = "재계산 시작"),
        @ApiResponse(responseCode = "409", description = "이미 실행 중이거나 대기 중인 재계산이 있다",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RANK_RECALCULATION_IN_PROGRESS", "message": "A full rating recalculation is already queued", "data": null}
                                """)))
    })
    void recalculateAll();

    @Operation(summary = "이전 레이팅 이벤트 발행 기록 정리",
            description = "이전 버전이 남긴 미완료 이벤트 발행 기록을 지운다: 레이팅 저장소 이전 전 패키지 이름의 레이팅 이벤트와, "
                    + "성취 평가가 발행 보장을 쓰던 때의 평가 이벤트. 둘 다 재발행이 실패만 반복해 다른 모듈의 실패 이벤트 "
                    + "재발행까지 막는다. 이전 버전 인스턴스가 모두 내려간 직후, 전체 재계산보다 먼저 실행한다.")
    LegacyPublicationDiscardResponse discardLegacyPublications();
}
