package com.limbing.limbing.record.internal.infra;

import java.nio.file.Path;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.limbing.limbing.common.storage.MediaUrlResolver;
import com.limbing.video.core.storage.VideoObjectStorage;

import lombok.RequiredArgsConstructor;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.core.sync.ResponseTransformer;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Error;

/**
 * [INTERNAL/INFRA] S3 객체 다운로드·업로드·URL 생성을 담당하는 인프라 어댑터.
 *
 * <p>AWS SDK v2 의 세부 타입을 이 클래스 안에 가두어, 비즈니스 레이어(RecordVideoPostProcessor)는
 * 단순한 시그니처({@code download/upload/toPublicUrl})만 사용한다.
 */
@Component
@RequiredArgsConstructor
public class S3FileStorage implements VideoObjectStorage {

    /** S3 DeleteObjects API 가 한 요청에 허용하는 최대 키 개수. */
    private static final int DELETE_BATCH_SIZE = 1000;

    private final S3Client s3Client;
    private final MediaUrlResolver mediaUrlResolver;

    @Value("${cloud.aws.s3.bucket}")
    private String bucket;

    /** S3 객체를 로컬 경로로 내려받는다. {@code destination} 은 아직 존재하지 않아야 한다. */
    @Override
    public void download(String objectKey, Path destination) {
        s3Client.getObject(
                GetObjectRequest.builder().bucket(bucket).key(objectKey).build(),
                ResponseTransformer.toFile(destination)
        );
    }

    /** 로컬 파일을 지정한 키로 업로드한다. */
    @Override
    public void upload(String objectKey, Path source, String contentType) {
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .contentType(contentType)
                        .build(),
                RequestBody.fromFile(source)
        );
    }

    public void delete(String objectKey) {
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(objectKey).build());
    }

    public void deleteAll(List<String> objectKeys) {
        for (int from = 0; from < objectKeys.size(); from += DELETE_BATCH_SIZE) {
            deleteChunk(objectKeys.subList(from, Math.min(from + DELETE_BATCH_SIZE, objectKeys.size())));
        }
    }

    private void deleteChunk(List<String> objectKeys) {
        List<ObjectIdentifier> targets = objectKeys.stream()
                .map(key -> ObjectIdentifier.builder().key(key).build())
                .toList();
        DeleteObjectsResponse response = s3Client.deleteObjects(DeleteObjectsRequest.builder()
                .bucket(bucket)
                .delete(Delete.builder().objects(targets).build())
                .build());
        if (response.hasErrors() && !response.errors().isEmpty()) {
            S3Error error = response.errors().getFirst();
            throw new S3ObjectDeleteException(error.key(), error.code(), error.message());
        }
    }

    public String toPublicUrl(String objectKey) {
        return mediaUrlResolver.toPublicUrl(objectKey);
    }

    public String toObjectKey(String urlOrKey) {
        return mediaUrlResolver.toObjectKey(urlOrKey);
    }
}
