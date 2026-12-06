package com.limbing.limbing.record.internal.dto;

import java.util.List;

import com.limbing.limbing.record.internal.domain.RecordStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * [INTERNAL] 기록 일괄 등록 응답 DTO.
 *
 * <p>{@code upload} 는 지금 올릴 것이 있는 기록에만 담긴다. 영상 없이 등록된 기록과, 멱등 재요청에서
 * 이미 업로드를 마친 기록은 {@code null} 이다.
 */
@Schema(description = "운동 세션 단위 기록 일괄 등록 응답")
public record RecordBatchCreateResponse(

        @Schema(description = "생성된 운동 세션 ID", example = "981")
        Long workoutSessionId,

        @Schema(description = "생성된 기록 목록. 요청의 displayOrder 순서다")
        List<RecordItemResponse> records
) {

    @Schema(description = "생성된 기록 한 건")
    public record RecordItemResponse(

            @Schema(description = "요청에서 받은 매칭 키", example = "a1b2c3d4-1111-2222-3333-444455556666")
            String clientRecordId,

            @Schema(description = "생성된 기록 ID", example = "5521")
            Long recordId,

            @Schema(description = "현재 상태", example = "PENDING")
            RecordStatus status,

            @Schema(description = "영상 업로드 정보. 올릴 것이 없으면 null")
            UploadTargetResponse upload
    ) {
    }

    @Schema(description = "영상 업로드 대상")
    public record UploadTargetResponse(

            @Schema(description = "영상을 PUT 으로 직접 업로드할 Presigned URL",
                    example = "https://example-bucket.s3.ap-northeast-2.amazonaws.com/records/abc123_1720000000000.mp4?X-Amz-Signature=...")
            String uploadUrl,

            @Schema(description = "S3 객체 키", example = "records/abc123_1720000000000.mp4")
            String objectKey,

            @Schema(description = "업로드 시 지정해야 하는 Content-Type", example = "video/mp4")
            String contentType,

            @Schema(description = "업로드 URL 유효 시간(초)", example = "3600")
            long expiresInSeconds
    ) {
    }
}
