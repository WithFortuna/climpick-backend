package com.limbing.video.core.ffmpeg;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import com.limbing.video.core.failure.VideoProcessingErrorType;
import com.limbing.video.core.failure.VideoProcessingException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [video-core] FFmpeg(JAVE2 번들 바이너리) 기반 썸네일 추출기.
 *
 * <p>영상의 특정 시점에서 한 프레임을 뽑아 긴 변 {@value #MAX_LONG_SIDE}px 이하의 .jpg 로 저장한다.
 * JAVE2 의 {@code ScreenExtractor} 는 고정 {@code -s WxH} 만 받고 scale 표현식을 지원하지 않아
 * {@link FfmpegRunner} 로 번들 ffmpeg 을 직접 실행한다.
 */
@Slf4j
@RequiredArgsConstructor
public class ThumbnailExtractor {

    /** 긴 변 상한(px). 피드 카드 포스터(폰 폭 전체 ≈1170px)와 그리드 한 칸(≈390px)을 덮는 크기. */
    private static final int MAX_LONG_SIDE = 720;
    /** ffmpeg -q:v 품질(1~31, 낮을수록 고화질). 5 는 일반 사진 품질이며 2 대비 파일 크기가 수 배 작다. */
    private static final int IMAGE_QUALITY = 5;
    /** 1프레임 추출이라 짧게 둔다. 초과 시 실패로 처리한다. */
    private static final Duration EXTRACT_TIMEOUT = Duration.ofMinutes(1);

    /**
     * 긴 변이 세로/가로 어느 쪽이든 {@code MAX_LONG_SIDE} 로 캡하고 반대 변은 -2(종횡비 유지+짝수 보정).
     * min() 이 업스케일을 막는다. probe 값 대신 표현식을 쓰는 이유: 세로 촬영(rotation 메타데이터) 영상은
     * ffmpeg 이 자동 회전을 적용해 필터 시점의 iw/ih 가 probe 와 뒤바뀔 수 있다.
     */
    private static final String SCALE_FILTER =
            "scale=w='if(gt(iw,ih),min(iw," + MAX_LONG_SIDE + "),-2)':"
                    + "h='if(gt(iw,ih),-2,min(ih," + MAX_LONG_SIDE + "))'";

    private final FfmpegRunner ffmpegRunner;

    /**
     * @param source       원본 영상 로컬 경로
     * @param target       생성할 .jpg 경로
     * @param offsetMillis 추출 시점(밀리초). 예: 1000 = 1초
     */
    public void extract(Path source, Path target, long offsetMillis) {
        List<String> args = List.of(
                "-y",
                // -i 앞에 두면 키프레임 탐색으로 빠르게 건너뛴다. 1초 지점이라 정확도 차이는 의미 없다.
                "-ss", String.valueOf(offsetMillis / 1000.0),
                "-i", source.toString(),
                "-frames:v", "1",
                "-vf", SCALE_FILTER,
                "-q:v", String.valueOf(IMAGE_QUALITY),
                target.toString()
        );
        ffmpegRunner.run(FfmpegRunner.Operation.THUMBNAIL, args, EXTRACT_TIMEOUT);
        ensureWritten(source, target);
    }

    /** offset 이 영상 길이를 넘으면 ffmpeg 이 exit 0 으로 끝나면서 파일을 만들지 않을 수 있다 — 여기서 실패로 확정한다. */
    private static void ensureWritten(Path source, Path target) {
        try {
            if (!Files.exists(target) || Files.size(target) == 0) {
                log.error("Thumbnail not produced for {} (no frame at requested offset?)", source);
                throw new VideoProcessingException(VideoProcessingErrorType.PROCESSING_FAILED);
            }
        } catch (IOException e) {
            throw new VideoProcessingException(VideoProcessingErrorType.PROCESSING_FAILED, e);
        }
    }
}
