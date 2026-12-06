package com.limbing.video.core.ffmpeg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.limbing.video.core.failure.VideoProcessingErrorType;
import com.limbing.video.core.failure.VideoProcessingException;

import ws.schild.jave.process.ffmpeg.DefaultFFMPEGLocator;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * 번들 ffmpeg 로 픽스처를 생성해 실제 추출 결과의 크기를 검증한다(네트워크·외부 설치 불필요).
 */
@DisplayName("썸네일 추출기")
class ThumbnailExtractorTest {

    private static final long OFFSET_MILLIS = 1_000L;

    private final ThumbnailExtractor extractor = new ThumbnailExtractor(new FfmpegRunner(new SimpleMeterRegistry()));

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("세로 영상(1080x1920)은 긴 변 720 으로 축소되고 종횡비가 유지된다")
    void shouldDownscaleToLongSide720_whenPortrait() throws Exception {
        // given
        Path source = generateFixture("portrait.mp4", "1080x1920");
        Path target = tempDir.resolve("portrait.jpg");

        // when
        extractor.extract(source, target, OFFSET_MILLIS);

        // then
        BufferedImage image = read(target);
        assertThat(image.getHeight()).isEqualTo(720);
        assertThat(image.getWidth()).isBetween(404, 406);
    }

    @Test
    @DisplayName("가로 영상(1920x1080)은 긴 변 720 으로 축소된다")
    void shouldDownscaleToLongSide720_whenLandscape() throws Exception {
        // given
        Path source = generateFixture("landscape.mp4", "1920x1080");
        Path target = tempDir.resolve("landscape.jpg");

        // when
        extractor.extract(source, target, OFFSET_MILLIS);

        // then
        BufferedImage image = read(target);
        assertThat(image.getWidth()).isEqualTo(720);
        assertThat(image.getHeight()).isBetween(404, 406);
    }

    @Test
    @DisplayName("긴 변이 720 이하인 영상(480x640)은 업스케일하지 않는다")
    void shouldKeepSize_whenAlreadyWithinLimit() throws Exception {
        // given
        Path source = generateFixture("small.mp4", "480x640");
        Path target = tempDir.resolve("small.jpg");

        // when
        extractor.extract(source, target, OFFSET_MILLIS);

        // then
        BufferedImage image = read(target);
        assertThat(image.getWidth()).isEqualTo(480);
        assertThat(image.getHeight()).isEqualTo(640);
    }

    @Test
    @DisplayName("추출 시점이 영상 길이를 넘어 프레임이 없으면 PROCESSING_FAILED 로 실패한다")
    void shouldThrowProcessingFailed_whenOffsetBeyondDuration() throws Exception {
        // given — ffmpeg 은 이 경우 파일을 만들지 않고 exit 0 으로 끝나므로 출력 확인 가드만이 실패를 잡는다
        Path source = generateFixture("short.mp4", "320x240");
        Path target = tempDir.resolve("short.jpg");

        // when & then
        assertThatThrownBy(() -> extractor.extract(source, target, 5_000L))
                .isInstanceOf(VideoProcessingException.class)
                .extracting(e -> ((VideoProcessingException) e).errorType())
                .isEqualTo(VideoProcessingErrorType.PROCESSING_FAILED);
    }

    /** 번들 ffmpeg 의 lavfi testsrc 로 지정 해상도의 2초짜리 h264 클립을 생성한다(offset 1초가 길이 안에 들어오도록). */
    private Path generateFixture(String fileName, String size) throws Exception {
        Path target = tempDir.resolve(fileName);
        List<String> command = List.of(
                new DefaultFFMPEGLocator().getExecutablePath(), "-y",
                "-f", "lavfi", "-i", "testsrc=duration=2:size=" + size + ":rate=30",
                "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p",
                target.toString()
        );
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        process.getInputStream().readAllBytes();
        assertThat(process.waitFor(2, TimeUnit.MINUTES)).as("fixture 생성 타임아웃").isTrue();
        assertThat(process.exitValue()).as("fixture 생성 실패").isZero();
        assertThat(Files.size(target)).isPositive();
        return target;
    }

    private static BufferedImage read(Path jpeg) throws Exception {
        BufferedImage image = ImageIO.read(jpeg.toFile());
        assertThat(image).as("jpg 디코딩 실패: " + jpeg).isNotNull();
        // 크기 확인용: 1080x1920 원본 기준 수십 KB 수준으로 떨어지는지 눈으로 본다
        System.out.printf("thumbnail %s: %dx%d, %d bytes%n",
                jpeg.getFileName(), image.getWidth(), image.getHeight(), Files.size(jpeg));
        return image;
    }
}
