package com.limbing.limbing.record.internal.dto;

import com.limbing.limbing.record.internal.domain.RecordStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * [INTERNAL] 2차 업로드 확정(confirm) 응답 DTO.
 *
 * @param recordId 확정된 기록 ID
 * @param status   현재 상태. 첫 확정이면 PROCESSING, 이미 확정된 기록에 다시 온 확정이면 PROCESSING 또는 COMPLETED
 */
@Schema(description = "업로드 완료 확정 응답")
public record ConfirmUploadResponse(
        @Schema(description = "확정된 기록 ID", example = "1")
        Long recordId,

        @Schema(description = "현재 상태. 첫 확정이면 PROCESSING, 재확정이면 PROCESSING 또는 COMPLETED", example = "PROCESSING")
        RecordStatus status
) {
}
