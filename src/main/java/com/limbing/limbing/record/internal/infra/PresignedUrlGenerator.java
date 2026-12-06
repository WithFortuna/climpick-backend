package com.limbing.limbing.record.internal.infra;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * [INTERNAL] S3 업로드(PUT)·다운로드(GET)용 Presigned URL 발급기.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PresignedUrlGenerator {

    private static final Duration UPLOAD_EXPIRY = Duration.ofHours(1);
    private static final Duration INLINE_EXPIRY = Duration.ofMinutes(10);
    private static final Duration DOWNLOAD_EXPIRY = Duration.ofMinutes(5);

    private final S3Presigner s3Presigner;

    @Value("${cloud.aws.s3.bucket}")
    private String bucket;

    /**
     * @param objectKey   S3 객체 키 (records/UUID_Timestamp.ext)
     * @param contentType 업로드 시 강제할 Content-Type (서명에 포함됨)
     */
    public PresignedUpload presignPut(String objectKey, String contentType) {
        try {
            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .contentType(contentType)
                    .build();

            PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                    .signatureDuration(UPLOAD_EXPIRY)
                    .putObjectRequest(putObjectRequest)
                    .build();

            PresignedPutObjectRequest presigned = s3Presigner.presignPutObject(presignRequest);
            return new PresignedUpload(presigned.url().toString(), UPLOAD_EXPIRY.toSeconds());
        } catch (RuntimeException e) {
            log.error("Failed to presign PUT for key={}", objectKey, e);
            throw new RecordBusinessException(RecordErrorType.PRESIGNED_URL_GENERATION_FAILED, e);
        }
    }

    public PresignedDownload presignGet(String objectKey, String downloadFilename) {
        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .responseContentDisposition("attachment; filename=\"" + downloadFilename + "\"")
                    .build();

            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(DOWNLOAD_EXPIRY)
                    .getObjectRequest(getObjectRequest)
                    .build();

            PresignedGetObjectRequest presigned = s3Presigner.presignGetObject(presignRequest);
            return new PresignedDownload(presigned.url().toString(), DOWNLOAD_EXPIRY.toSeconds());
        } catch (RuntimeException e) {
            log.error("Failed to presign GET for key={}", objectKey, e);
            throw new RecordBusinessException(RecordErrorType.PRESIGNED_URL_GENERATION_FAILED, e);
        }
    }

    /**
     * 브라우저 인라인 재생/표시용 Presigned GET URL. 다운로드용과 달리 Content-Disposition 을 강제하지 않는다.
     * 공유 링크 조회 등 비로그인 노출에 사용한다.
     */
    public PresignedDownload presignGetInline(String objectKey) {
        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .build();

            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(INLINE_EXPIRY)
                    .getObjectRequest(getObjectRequest)
                    .build();

            PresignedGetObjectRequest presigned = s3Presigner.presignGetObject(presignRequest);
            return new PresignedDownload(presigned.url().toString(), INLINE_EXPIRY.toSeconds());
        } catch (RuntimeException e) {
            log.error("Failed to presign inline GET for key={}", objectKey, e);
            throw new RecordBusinessException(RecordErrorType.PRESIGNED_URL_GENERATION_FAILED, e);
        }
    }

    public record PresignedUpload(String url, long expiresInSeconds) {
    }

    public record PresignedDownload(String url, long expiresInSeconds) {
    }
}
