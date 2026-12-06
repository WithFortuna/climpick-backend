package com.limbing.video.core.storage;

/**
 * 원본 영상 키에서 후처리 산출물(썸네일/트랜스코딩본)의 S3 객체 키를 파생하는 규칙.
 *
 * <p>후처리 업로드({@link com.limbing.video.core.VideoPostProcessingPipeline})와 앱의 최종 실패 시 삭제 예약이 같은 규칙을 공유해야
 * 실패 전 업로드됐을 수 있는 산출물 키를 정확히 지목할 수 있다.
 */
public class RecordVideoArtifactKeys {

    private static final String THUMBNAIL_FOLDER = "thumbnails/";
    /** 트랜스코딩 산출물 키 접미사. 원본 키를 재사용하면 원본 purge 예약이 새 파일을 지우므로 별도 키를 쓴다. */
    private static final String TRANSCODED_KEY_SUFFIX = "_web.mp4";

    /**
     * 썸네일 키 앞에 붙는 환경 접두사(`cloud.aws.s3.key-prefix`, 예: `test/`). 앱과 워커가 같은 값을 써야 한다 —
     * 앱의 최종 실패 경로가 이 규칙으로 워커가 올렸을 썸네일 키를 지목해 삭제 예약한다.
     */
    private final String keyPrefix;

    public RecordVideoArtifactKeys(String keyPrefix) {
        this.keyPrefix = keyPrefix == null ? "" : keyPrefix;
    }

    public String thumbnailKeyOf(String sourceObjectKey) {
        String fileName = sourceObjectKey.substring(sourceObjectKey.lastIndexOf('/') + 1);
        int dot = fileName.lastIndexOf('.');
        String base = dot >= 0 ? fileName.substring(0, dot) : fileName;
        return keyPrefix + THUMBNAIL_FOLDER + base + ".jpg";
    }

    /** 원본 키의 확장자를 떼고 접미사를 붙인다. 예: records/abc.mov → records/abc_web.mp4 */
    public String transcodedKeyOf(String sourceObjectKey) {
        int dot = sourceObjectKey.lastIndexOf('.');
        String base = dot >= 0 ? sourceObjectKey.substring(0, dot) : sourceObjectKey;
        return base + TRANSCODED_KEY_SUFFIX;
    }
}
