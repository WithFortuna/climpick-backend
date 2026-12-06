package com.limbing.limbing.record.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.limbing.limbing.record.internal.domain.ClimbResult;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * [INTERNAL] 한 번의 운동에서 올린 기록들을 한 번에 등록하는 요청 DTO.
 *
 * <p>부분 실패는 없다 — 하나라도 검증에 걸리면 배치 전체가 400 이다. 일부만 만들어지면
 * 클라이언트가 어디까지 등록됐는지 사용자에게 설명할 수 없기 때문이다.
 */
@Schema(description = "운동 세션 단위 기록 일괄 등록 요청")
public record RecordBatchCreateRequest(

        @Schema(description = "멱등키(UUID). 같은 키로 재요청하면 최초 생성분을 그대로 반환한다",
                example = "5f3c1a2b-1111-2222-3333-444455556666", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "idempotencyKey is required")
        @Size(max = 36, message = "idempotencyKey must be at most 36 characters")
        String idempotencyKey,

        @Schema(description = "암장 ID. 세션 내내 동일하다", example = "12",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "gymId is required")
        @Positive(message = "gymId must be positive")
        Long gymId,

        @Schema(description = "클라이밍 날짜(미래 불가). 시기(세대) 판정 기준", example = "2026-07-29",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "climbDate is required")
        LocalDate climbDate,

        @Schema(description = "운동 시작 시각. 오프셋을 반드시 명시한다(예: +09:00 또는 Z). "
                + "UTC 로 변환해 보내도 되고 기기 지역 시각 그대로 보내도 되지만, 오프셋을 빼면 시점이 어긋난다. "
                + "타이머를 쓰지 않았으면 생략",
                example = "2026-07-29T19:12:00+09:00")
        Instant sessionStartedAt,

        @Schema(description = "운동 종료 시각. 오프셋을 반드시 명시한다(예: +09:00 또는 Z). "
                + "타이머를 쓰지 않았으면 생략",
                example = "2026-07-29T20:48:00+09:00")
        Instant sessionEndedAt,

        @Schema(description = "실제 운동 시간(초). 일시정지·최소화가 있어 시작~종료 차이와 다를 수 있다",
                example = "4260")
        @PositiveOrZero(message = "durationSeconds must not be negative")
        Integer durationSeconds,

        @Schema(description = "등록할 기록 목록(1~10건)", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty(message = "records must not be empty")
        @Valid
        List<RecordItem> records
) {

    @Schema(description = "배치에 담긴 기록 한 건")
    public record RecordItem(

            @Schema(description = "클라이언트가 만든 UUID. 응답 매칭 키이며 배치 안에서 유일해야 한다",
                    example = "a1b2c3d4-1111-2222-3333-444455556666",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            @NotBlank(message = "clientRecordId is required")
            @Size(max = 36, message = "clientRecordId must be at most 36 characters")
            String clientRecordId,

            @Schema(description = "표시 순서(1부터)", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotNull(message = "displayOrder is required")
            @Min(value = 1, message = "displayOrder must be at least 1")
            Integer displayOrder,

            @Schema(description = "섹터 ID. 생략시 미지정", example = "3")
            @Positive(message = "sectorId must be positive")
            Long sectorId,

            @Schema(description = "확정된 난이도 ID. newDifficulty 와 둘 중 하나만", example = "34")
            @Positive(message = "gymDifficultyId must be positive")
            Long gymDifficultyId,

            @Schema(description = "아직 확정되지 않은 난이도. gymDifficultyId 와 둘 중 하나만")
            @Valid
            NewSchemeItemRequest newDifficulty,

            @Schema(description = "확정된 홀드 색상 ID. newHoldColor 와 둘 중 하나만", example = "7")
            @Positive(message = "gymHoldColorId must be positive")
            Long gymHoldColorId,

            @Schema(description = "아직 확정되지 않은 홀드 색상. gymHoldColorId 와 둘 중 하나만")
            @Valid
            NewSchemeItemRequest newHoldColor,

            @Schema(description = "그 문제에 붙은 횟수(1 이상)", example = "5",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            @NotNull(message = "attemptCount is required")
            @Min(value = 1, message = "attemptCount must be at least 1")
            Integer attemptCount,

            @Schema(description = "등반 결과", example = "SUCCESS", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotNull(message = "climbResult is required")
            ClimbResult climbResult,

            @Schema(description = "코멘트(최대 500자)", example = "발 위치 바꾸니까 됨")
            @Size(max = 500, message = "content must be at most 500 characters")
            String content,

            @Schema(description = "영상 정보. 생략하면 영상 없는 기록이 되어 곧바로 COMPLETED 다")
            @Valid
            VideoItem video
    ) {

        public boolean hasVideo() {
            return video != null;
        }

        /** 난이도는 필수 분류다. 확정 id 든 새 제안이든 정확히 하나로 지정돼야 한다. */
        @JsonIgnore
        @AssertTrue(message = "exactly one of gymDifficultyId or newDifficulty is required")
        public boolean isDifficultyExclusive() {
            return (gymDifficultyId == null) != (newDifficulty == null);
        }

        /** 홀드 색도 마찬가지로 필수 분류다. */
        @JsonIgnore
        @AssertTrue(message = "exactly one of gymHoldColorId or newHoldColor is required")
        public boolean isHoldColorExclusive() {
            return (gymHoldColorId == null) != (newHoldColor == null);
        }

        /**
         * 홀드 색에는 색 축밖에 없다. 라벨로 제안하면 제보 payload 대조에서 "제보에 없는 항목"으로
         * 튕겨 나가므로, 여기서 걸러 이유가 드러나는 400 을 준다.
         */
        @JsonIgnore
        @AssertTrue(message = "newHoldColor requires hexCode")
        public boolean isNewHoldColorHexOnly() {
            return newHoldColor == null || newHoldColor.hexCode() != null;
        }
    }

    @Schema(description = "업로드할 영상 정보")
    public record VideoItem(

            @Schema(description = "영상 확장자(점 제외)", example = "mp4",
                    requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"mp4", "mov", "webm"})
            @NotBlank(message = "fileExtension is required")
            @Pattern(regexp = "(?i)^[a-z0-9]{2,5}$", message = "fileExtension must be 2-5 alphanumeric characters")
            String fileExtension
    ) {
    }
}
