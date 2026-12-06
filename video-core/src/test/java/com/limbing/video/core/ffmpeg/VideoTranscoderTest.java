package com.limbing.video.core.ffmpeg;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ws.schild.jave.MultimediaObject;
import ws.schild.jave.info.MultimediaInfo;
import ws.schild.jave.info.VideoInfo;
import ws.schild.jave.process.ffmpeg.DefaultFFMPEGLocator;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * 번들 ffmpeg 로 픽스처를 생성해 실제 인코딩 왕복을 검증한다(네트워크·외부 설치 불필요).
 */
@DisplayName("서빙 최적화 트랜스코더")
class VideoTranscoderTest {

    private final VideoTranscoder transcoder = new VideoTranscoder(new FfmpegRunner(new SimpleMeterRegistry()));

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("트랜스코딩 인자는 디코더·스케일 필터·인코더 스레드를 모두 1개로 제한한다")
    void shouldLimitThreadsToOne_whenBuildingTranscodeArgs() {
        // given
        VideoTranscoder.VideoProbe probe = new VideoTranscoder.VideoProbe(2560, 1440, 60f, 20_000_000, "hevc");

        // when
        List<String> args = transcoder.buildArgs(Path.of("in.mov"), Path.of("out.mp4"), probe);

        // then — -threads 는 -i 앞이면 디코더, 출력 쪽이면 인코더에 걸리므로 위치까지 확인한다
        int input = args.indexOf("-i");
        int encoder = args.indexOf("-c:v");
        assertThat(args.subList(0, input)).containsSubsequence("-threads", "1");
        assertThat(args).containsSubsequence("-filter_threads", "1");
        assertThat(args.subList(encoder, args.size())).containsSubsequence("-threads", "1");
    }

    @Test
    @DisplayName("고해상도·고fps(2560x1440@60) 영상은 긴 변 1920, 30fps 이하로 축소된다")
    void 고해상도_가로영상을_1080p로_축소한다() throws Exception {
        Path source = generateFixture("landscape.mp4", "2560x1440", 60);

        VideoTranscoder.TranscodeResult result = transcoder.transcode(source, tempDir);

        assertThat(result.transcoded()).isTrue();
        assertThat(result.file().getFileName().toString()).endsWith(".mp4");
        VideoInfo video = probe(result.file());
        assertThat(Math.max(video.getSize().getWidth(), video.getSize().getHeight())).isEqualTo(1920);
        assertThat(video.getSize().getHeight()).isEqualTo(1080);
        assertThat(video.getFrameRate()).isLessThanOrEqualTo(30.5f);
        assertThat(video.getDecoder()).startsWith("h264");
    }

    @Test
    @DisplayName("세로 영상(1440x2560)은 종횡비를 유지하며 1080x1920 으로 축소된다")
    void 고해상도_세로영상은_종횡비를_유지하며_축소한다() throws Exception {
        Path source = generateFixture("portrait.mp4", "1440x2560", 30);

        VideoTranscoder.TranscodeResult result = transcoder.transcode(source, tempDir);

        assertThat(result.transcoded()).isTrue();
        VideoInfo video = probe(result.file());
        assertThat(video.getSize().getWidth()).isEqualTo(1080);
        assertThat(video.getSize().getHeight()).isEqualTo(1920);
    }

    @Test
    @DisplayName("mov 컨테이너는 해상도가 기준 이내여도 mp4 로 정규화된다")
    void mov는_mp4로_정규화된다() throws Exception {
        Path source = generateFixture("container.mov", "1280x720", 30);

        VideoTranscoder.TranscodeResult result = transcoder.transcode(source, tempDir);

        assertThat(result.transcoded()).isTrue();
        assertThat(result.file().getFileName().toString()).endsWith(".mp4");
        // 기준 이내 해상도는 업스케일 없이 그대로 유지된다
        VideoInfo video = probe(result.file());
        assertThat(video.getSize().getWidth()).isEqualTo(1280);
        assertThat(video.getSize().getHeight()).isEqualTo(720);
    }

    @Test
    @DisplayName("기준 이내(1280x720@30, mp4/h264) 영상은 재인코딩 없이 통과한다")
    void 기준이내_영상은_passthrough_한다() throws Exception {
        Path source = generateFixture("within-limits.mp4", "1280x720", 30);

        VideoTranscoder.TranscodeResult result = transcoder.transcode(source, tempDir);

        assertThat(result.transcoded()).isFalse();
        assertThat(result.file()).isEqualTo(source);
    }

    /** 번들 ffmpeg 의 lavfi testsrc 로 지정 해상도/fps 의 1초짜리 h264 클립을 생성한다. */
    private Path generateFixture(String fileName, String size, int fps) throws Exception {
        Path target = tempDir.resolve(fileName);
        List<String> command = new ArrayList<>(List.of(
                new DefaultFFMPEGLocator().getExecutablePath(), "-y",
                "-f", "lavfi", "-i", "testsrc=duration=1:size=" + size + ":rate=" + fps,
                "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p",
                target.toString()
        ));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        process.getInputStream().readAllBytes();
        assertThat(process.waitFor(2, TimeUnit.MINUTES)).as("fixture 생성 타임아웃").isTrue();
        assertThat(process.exitValue()).as("fixture 생성 실패").isZero();
        assertThat(Files.size(target)).isPositive();
        return target;
    }

    private VideoInfo probe(Path file) throws Exception {
        MultimediaInfo info = new MultimediaObject(file.toFile()).getInfo();
        VideoInfo video = info.getVideo();
        // 임계값 단위 확인용(플랜 검증 항목): b/s 단위면 수백 kbps~수 Mbps 대역 값이 나온다
        System.out.printf("probe %s: size=%s fps=%s bitRate=%d decoder=%s%n",
                file.getFileName(), video.getSize(), video.getFrameRate(), video.getBitRate(), video.getDecoder());
        return video;
    }
}
