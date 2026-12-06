package com.limbing.limbing.record.internal.infra;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;

/**
 * [INTERNAL/INFRA] 업로드할 영상의 S3 객체 키와 Content-Type 을 정한다.
 */
@Component
public class VideoUploadTargetFactory {

    private static final String RECORDS_FOLDER = "records/";

    /** 업로드를 허용하는 영상 확장자 → Content-Type 화이트리스트. */
    private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.of(
            "mp4", "video/mp4",
            "mov", "video/quicktime",
            "webm", "video/webm"
    );

    @Value("${cloud.aws.s3.key-prefix:}")
    private String keyPrefix;

    public VideoUploadTarget create(String fileExtension) {
        String extension = fileExtension.trim().toLowerCase(Locale.ROOT);
        String contentType = resolveContentType(extension);
        return new VideoUploadTarget(generateObjectKey(extension), contentType);
    }

    private @NonNull String resolveContentType(String extension) {
        String contentType = ALLOWED_CONTENT_TYPES.get(extension);
        if (contentType == null) {
            throw new RecordBusinessException(RecordErrorType.UNSUPPORTED_FILE_EXTENSION);
        }
        return contentType;
    }

    /**
     * 이미 만들어 둔 객체 키를 다시 서명할 때 쓴다. 확장자는 키 생성 시 화이트리스트를 통과한 것이므로
     * 여기서 다시 거부될 일은 없다.
     */
    public String contentTypeOf(String objectKey) {
        int dot = objectKey.lastIndexOf('.');
        String extension = dot >= 0 ? objectKey.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        String contentType = resolveContentType(extension);
        return contentType;
    }

    private String generateObjectKey(String extension) {
        String uuid = UUID.randomUUID().toString().replace("-", "");
        long timestamp = Instant.now().toEpochMilli();
        return keyPrefix + RECORDS_FOLDER + uuid + "_" + timestamp + "." + extension;
    }

    public record VideoUploadTarget(String objectKey, String contentType) {
    }
}
