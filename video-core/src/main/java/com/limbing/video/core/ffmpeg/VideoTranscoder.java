package com.limbing.video.core.ffmpeg;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.limbing.video.core.failure.VideoProcessingErrorType;
import com.limbing.video.core.failure.VideoProcessingException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ws.schild.jave.MultimediaObject;
import ws.schild.jave.info.VideoInfo;
import ws.schild.jave.info.VideoSize;

/**
 * [video-core] FFmpeg(JAVE2 번들 바이너리) 기반 서빙 최적화 트랜스코더.
 *
 * <p>과도한 화질의 업로드를 눈에 띄는 손실 없이 서빙 가능한 수준으로 정규화한다:
 * 긴 변 최대 1920px(업스케일 없음), 30fps 캡, CRF 기반 비트레이트 압축, mp4(H.264/AAC) 컨테이너 통일.
 * 이미 기준을 만족하는 영상은 재인코딩 없이 통과(passthrough)시킨다.
 *
 * <p>JAVE2 의 {@code Encoder} API 는 CRF·스케일 표현식을 지원하지 않아 {@link FfmpegRunner} 로
 * 번들 ffmpeg 을 직접 실행한다.
 */
@Slf4j
@RequiredArgsConstructor
public class VideoTranscoder {

    /** 긴 변 상한(px). 초과 시 종횡비를 유지하며 이 값까지 축소한다. */
    private static final int MAX_LONG_SIDE = 1920;
    /** 프레임레이트 상한. 29.97fps 오차를 흡수하도록 판정에는 0.5 여유를 둔다. */
    private static final int MAX_FRAME_RATE = 30;
    private static final float FRAME_RATE_TOLERANCE = 0.5f;
    /** 비디오 비트레이트 상한(b/s). 초과 시 재인코딩으로 압축한다. */
    private static final int MAX_VIDEO_BIT_RATE = 10_000_000;
    /** ffmpeg 인코딩 프로세스 상한 시간. 초과 시 실패로 처리한다(재시도 없이 DLQ 격리). */
    private static final Duration TRANSCODE_TIMEOUT = Duration.ofMinutes(15);
    /**
     * 디코더·스케일 필터·인코더 스레드 수. 미지정이면 각각 코어 수만큼 스레드와 버퍼를 잡아, vCPU 2개 서버에서
     * 소비자 2개가 동시에 돌 때 API 와 CPU·메모리(swap)를 다툰다(#281). 1로 묶어 ffmpeg 1개 = 코어 1개로 둔다.
     */
    private static final String FFMPEG_THREADS = "1";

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
     * @param source  검증을 통과한 원본 영상 로컬 경로
     * @param workDir 산출물을 둘 임시 작업 디렉터리
     * @return 트랜스코딩 시 산출물(mp4) 경로와 transcoded=true, 기준 충족 시 원본 경로와 transcoded=false
     */
    public TranscodeResult transcode(Path source, Path workDir) {
        VideoProbe probe = probe(source);
        if (!needsTranscode(source, probe)) {
            log.info("Transcode skipped (already within limits): {} — {}", source.getFileName(), probe);
            return new TranscodeResult(source, false);
        }

        Path target = workDir.resolve("transcoded.mp4");
        List<String> args = buildArgs(source, target, probe);
        log.info("Transcoding {} — {} → {}", source.getFileName(), probe, target.getFileName());
        ffmpegRunner.run(FfmpegRunner.Operation.TRANSCODE, args, TRANSCODE_TIMEOUT);
        return new TranscodeResult(target, true);
    }

    public record TranscodeResult(Path file, boolean transcoded) {
    }

    record VideoProbe(int width, int height, float frameRate, int bitRate, String decoder) {
        int longSide() {
            return Math.max(width, height);
        }
    }

    private VideoProbe probe(Path source) {
        try {
            VideoInfo video = new MultimediaObject(source.toFile()).getInfo().getVideo();
            VideoSize size = video.getSize();
            return new VideoProbe(size.getWidth(), size.getHeight(),
                    video.getFrameRate(), video.getBitRate(), video.getDecoder());
        } catch (Exception e) {
            // 검증(VideoValidator)을 통과한 파일이므로 probe 실패는 처리 실패로 본다.
            throw new VideoProcessingException(VideoProcessingErrorType.PROCESSING_FAILED, e);
        }
    }

    private boolean needsTranscode(Path source, VideoProbe probe) {
        return probe.longSide() > MAX_LONG_SIDE
                || probe.frameRate() > MAX_FRAME_RATE + FRAME_RATE_TOLERANCE
                || !hasMp4Extension(source)
                || !isH264(probe.decoder())
                || probe.bitRate() > MAX_VIDEO_BIT_RATE;
    }

    /** ffmpeg 의 format 명은 "mov,mp4,m4a,…" 로 합쳐 나오므로 컨테이너는 확장자로 판정한다. */
    private static boolean hasMp4Extension(Path source) {
        return source.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp4");
    }

    private static boolean isH264(String decoder) {
        return decoder != null && decoder.toLowerCase(Locale.ROOT).startsWith("h264");
    }

    // -threads 는 위치로 대상이 갈린다: -i 앞은 디코더, 출력 쪽은 인코더.
    List<String> buildArgs(Path source, Path target, VideoProbe probe) {
        List<String> args = new ArrayList<>(List.of(
                "-y",
                "-threads", FFMPEG_THREADS,
                "-i", source.toString(),
                "-filter_threads", FFMPEG_THREADS,
                "-vf", SCALE_FILTER
        ));
        // 저fps 영상에 -r 을 주면 프레임 복제(업샘플)가 일어나므로 초과 시에만 캡한다.
        if (probe.frameRate() > MAX_FRAME_RATE + FRAME_RATE_TOLERANCE) {
            args.addAll(List.of("-r", String.valueOf(MAX_FRAME_RATE)));
        }
        args.addAll(List.of(
                "-c:v", "libx264", "-preset", "veryfast", "-crf", "23", "-threads", FFMPEG_THREADS,
                "-maxrate", "8M", "-bufsize", "16M", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-b:a", "128k",
                "-movflags", "+faststart",
                target.toString()
        ));
        return args;
    }
}
