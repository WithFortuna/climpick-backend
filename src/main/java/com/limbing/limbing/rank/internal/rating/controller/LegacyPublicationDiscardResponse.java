package com.limbing.limbing.rank.internal.rating.controller;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "이전 레이팅 이벤트 발행 기록 정리 결과")
public record LegacyPublicationDiscardResponse(
        @Schema(description = "지운 미완료 발행 기록 수", example = "12")
        int discarded
) {
}
