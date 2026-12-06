package com.limbing.limbing.record.internal.dto;

import java.time.LocalDate;

import com.limbing.limbing.record.internal.domain.ClimbResult;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * [INTERNAL] 1차 등록 + Presigned URL 발급 요청 DTO.
 *
 * <p>{@code fileExtension} 으로 업로드할 객체의 키/Content-Type 을 결정한다.
 */
@Schema(description = "기록 1차 등록 + 업로드 URL 발급 요청")
public record UploadUrlRequest(

        @Schema(description = "암장 ID", example = "12", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "gymId is required")
        @Positive(message = "gymId must be positive")
        Long gymId,

        @Schema(description = "섹터 ID. 생략시 미지정", example = "1")
        Long sectorId,

        @Schema(description = "난이도 ID(선택). 섹터·난이도 중 하나라도 생략하면 문제 미귀속 기록이 된다", example = "3")
        Long gymDifficultyId,

        @Schema(description = "홀드 색상 ID", example = "2")
        @NotNull(message = "gymHoldColorId is required")
        Long gymHoldColorId,

        @Schema(description = "등반 결과", example = "SUCCESS", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "climbResult is required")
        ClimbResult climbResult,

        @Schema(description = "클라이밍 날짜(미래 불가). 시기(세대) 판정 기준이므로 필수", example = "2026-07-01",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "climbDate is required")
        LocalDate climbDate,

        /** 확장자(점 제외). 예: mp4, mov, webm — 화이트리스트는 서비스에서 한 번 더 검증한다. */
        @Schema(description = "영상 확장자(점 제외)", example = "mp4", requiredMode = Schema.RequiredMode.REQUIRED,
                allowableValues = {"mp4", "mov", "webm"})
        @NotBlank(message = "fileExtension is required")
        @Pattern(regexp = "(?i)^[a-z0-9]{2,5}$", message = "fileExtension must be 2-5 alphanumeric characters")
        String fileExtension,

        @Schema(description = "코멘트(최대 500자)", example = "오버행 크럭스 해결!")
        @Size(max = 500, message = "content must be at most 500 characters")
        String content
) {
}
