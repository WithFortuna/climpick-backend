package com.limbing.limbing.record.internal.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * [INTERNAL] 1차 등록 + Presigned URL 발급 응답 DTO.
 *
 * @param recordId         생성된 기록의 ID (2차 업로드 확정 시 이 ID 로 상태를 전이)
 * @param uploadUrl        클라이언트가 PUT 으로 영상을 직접 업로드할 Presigned URL
 * @param objectKey        S3 객체 키 (records/UUID_Timestamp.ext)
 * @param expiresInSeconds Presigned URL 유효 시간(초)
 */
@Schema(description = "기록 1차 등록 + 업로드 URL 발급 응답")
public record UploadUrlResponse(
        @Schema(description = "생성된 기록 ID. 업로드 완료 후 확정(confirm) 시 사용", example = "1")
        Long recordId,

        @Schema(description = "영상을 PUT 으로 직접 업로드할 Presigned URL",
                example = "https://example-bucket.s3.ap-northeast-2.amazonaws.com/records/abc123_1720000000000.mp4?X-Amz-Signature=...")
        String uploadUrl,

        @Schema(description = "S3 객체 키", example = "records/abc123_1720000000000.mp4")
        String objectKey,

        @Schema(description = "업로드 URL 유효 시간(초)", example = "3600")
        long expiresInSeconds
) {
}
