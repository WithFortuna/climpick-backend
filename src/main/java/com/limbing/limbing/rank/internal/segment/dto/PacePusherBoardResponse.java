package com.limbing.limbing.rank.internal.segment.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Pace Pusher 상세 목록")
public record PacePusherBoardResponse(

        @Schema(description = "내 행. 모집단 밖이면 null", nullable = true)
        PacePusherRowResponse me,

        List<PacePusherRowResponse> rows,

        @Schema(description = "다음 페이지 커서. 마지막 페이지면 null", nullable = true)
        String nextCursor,

        boolean hasNext,

        @Schema(description = "모집단 인원", example = "120")
        long total
) {
}
