package com.limbing.video.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

import com.limbing.video.core.failure.VideoProcessingException;
import com.limbing.video.core.ffmpeg.ThumbnailExtractor;
import com.limbing.video.core.ffmpeg.VideoTranscoder;
import com.limbing.video.core.ffmpeg.VideoValidator;
import com.limbing.video.core.storage.RecordVideoArtifactKeys;
import com.limbing.video.core.storage.VideoObjectStorage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [video-core] 영상 후처리 1~5단계: 원본 다운로드 → 검증 → (조건부) 트랜스코딩 → 썸네일 → 업로드.
 *
 * <p>DB 를 쓰지 않는다. 6단계(URL 확정·COMPLETED 마킹·원본 purge 예약)는 결과({@link ProcessedVideo})를 받은
 * 앱이 한다 — 앱 안에서 처리하면 직접, 워커가 처리하면 완료 메시지로.
 *
 * <p>실패는 예외로 전파한다. 임시 파일 IO 실패는 {@link UncheckedIOException}(재시도 대상),
 * 영상 결함·ffmpeg 실패는 {@link VideoProcessingException}(영구 실패)이다.
 */
@Slf4j
@RequiredArgsConstructor
public class VideoPostProcessingPipeline {

    private static final long THUMBNAIL_OFFSET_MILLIS = 1_000L;  // 1초 시점
    private static final String THUMBNAIL_CONTENT_TYPE = "image/jpeg";
    private static final String TRANSCODED_CONTENT_TYPE = "video/mp4";

    private final RecordVideoArtifactKeys artifactKeys;
    private final VideoObjectStorage storage;
    private final VideoValidator videoValidator;
    private final VideoTranscoder videoTranscoder;
    private final ThumbnailExtractor thumbnailExtractor;

    /**
     * @param recordId        로그용 기록 ID
     * @param sourceObjectKey 원본 영상의 객체 키
     */
    public ProcessedVideo process(Long recordId, String sourceObjectKey) {
        Path workDir = null;
        try {
            workDir = Files.createTempDirectory("record-" + recordId + "-");
            log.info("[record {}] temp dir: {}", recordId, workDir);

            // 1) 원본 다운로드
            Path videoFile = workDir.resolve("source" + extensionOf(sourceObjectKey));
            log.info("[record {}] 1/6 downloading from S3 ...", recordId);
            storage.download(sourceObjectKey, videoFile);
            log.info("[record {}] 1/6 downloaded {} bytes -> {}", recordId, sizeOf(videoFile), videoFile);

            // 2) 검증
            log.info("[record {}] 2/6 validating video ...", recordId);
            videoValidator.validate(videoFile);
            log.info("[record {}] 2/6 validation OK", recordId);

            // 3) 서빙 최적화 트랜스코딩(조건부 — 기준 충족 시 passthrough)
            log.info("[record {}] 3/6 transcoding if needed ...", recordId);
            VideoTranscoder.TranscodeResult transcodeResult = videoTranscoder.transcode(videoFile, workDir);
            Path servingFile = transcodeResult.file();
            log.info("[record {}] 3/6 transcoded={} ({} bytes)",
                    recordId, transcodeResult.transcoded(), sizeOf(servingFile));

            // 4) 썸네일 추출 (서빙본 기준)
            Path thumbnailFile = workDir.resolve("thumbnail.jpg");
            log.info("[record {}] 4/6 extracting thumbnail at {}ms ...", recordId, THUMBNAIL_OFFSET_MILLIS);
            thumbnailExtractor.extract(servingFile, thumbnailFile, THUMBNAIL_OFFSET_MILLIS);
            log.info("[record {}] 4/6 thumbnail extracted ({} bytes)", recordId, sizeOf(thumbnailFile));

            // 5) 업로드 — 썸네일 + (트랜스코딩 시) 서빙본
            String thumbnailKey = artifactKeys.thumbnailKeyOf(sourceObjectKey);
            log.info("[record {}] 5/6 uploading thumbnail -> {} ...", recordId, thumbnailKey);
            storage.upload(thumbnailKey, thumbnailFile, THUMBNAIL_CONTENT_TYPE);

            String servingKey = sourceObjectKey;
            if (transcodeResult.transcoded()) {
                servingKey = artifactKeys.transcodedKeyOf(sourceObjectKey);
                log.info("[record {}] 5/6 uploading transcoded video -> {} ...", recordId, servingKey);
                storage.upload(servingKey, servingFile, TRANSCODED_CONTENT_TYPE);
            }
            log.info("[record {}] 5/6 upload done", recordId);

            return new ProcessedVideo(sourceObjectKey, servingKey, thumbnailKey, transcodeResult.transcoded());
        } catch (IOException e) {
            throw new UncheckedIOException("record " + recordId + " 후처리 임시 파일 IO 실패", e);
        } finally {
            cleanup(workDir);
            log.info("[record {}] temp dir cleaned up", recordId);
        }
    }

    /** 파일 크기(바이트). 읽기 실패 시 -1. */
    private static long sizeOf(Path path) {
        try {
            return Files.size(path);
        } catch (IOException e) {
            return -1;
        }
    }

    private static String extensionOf(String objectKey) {
        int dot = objectKey.lastIndexOf('.');
        return dot >= 0 ? objectKey.substring(dot) : "";
    }

    private static void cleanup(Path workDir) {
        if (workDir == null) {
            return;
        }
        try (Stream<Path> paths = Files.walk(workDir)) {
            paths.sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException e) {
                            log.warn("Failed to delete temp file {}", path, e);
                        }
                    });
        } catch (IOException e) {
            log.warn("Failed to clean up temp dir {}", workDir, e);
        }
    }
}
