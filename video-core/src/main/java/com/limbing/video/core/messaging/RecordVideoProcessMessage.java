package com.limbing.video.core.messaging;

/**
 * 영상 후처리 작업 메시지.
 *
 * @param recordId  대상 기록 ID
 * @param objectKey 1차에서 저장해 둔 원본 영상의 S3 객체 키
 */
public record RecordVideoProcessMessage(
        Long recordId,
        String objectKey
) {
}
