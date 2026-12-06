package com.limbing.video.core.ffmpeg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.video.core.failure.VideoProcessingErrorType;
import com.limbing.video.core.failure.VideoProcessingException;
import com.limbing.video.core.ffmpeg.FfmpegRunner.Operation;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * 번들 ffmpeg 을 실제로 실행해 실패 경로를 검증한다(네트워크·외부 설치 불필요).
 */
@DisplayName("ffmpeg 실행기")
class FfmpegRunnerTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final FfmpegRunner runner = new FfmpegRunner(registry);

    @Test
    @DisplayName("생성 시 용도·결과 조합별 실행 시간 메트릭을 0 으로 미리 등록한다")
    void shouldRegisterAllDurationTimersAtZero_whenCreated() {
        // given
        List<String> operations = List.of("transcode", "thumbnail");
        List<String> outcomes = List.of("success", "failure", "timeout");

        // when & then
        for (String operation : operations) {
            for (String outcome : outcomes) {
                assertThat(durationCount(operation, outcome)).isZero();
            }
        }
        assertThat(registry.get("record.ffmpeg.duration").timers()).hasSize(6);
    }

    @Test
    @DisplayName("ffmpeg 를 nice 로 감싸 낮은 CPU 우선순위로 실행하는 명령을 만든다")
    void shouldPrefixNice_whenBuildingCommand() {
        // when
        List<String> command = runner.buildCommand(List.of("-y", "-i", "in.mp4"));

        // then
        assertThat(command).hasSize(7);
        assertThat(command.subList(0, 3)).containsExactly("nice", "-n", "10");
        assertThat(command.get(3)).contains("ffmpeg");
        assertThat(command.subList(4, 7)).containsExactly("-y", "-i", "in.mp4");
    }

    @Test
    @DisplayName("정상 종료하면 operation 태그와 함께 success 로 실행 시간을 기록하고 실행 중 수를 되돌린다")
    void shouldRecordSuccess_whenExitCodeIsZero() {
        // given
        List<String> args = List.of(
                "-y",
                "-f", "lavfi", "-i", "testsrc=duration=0.1:size=64x64:rate=10",
                "-f", "null", "-"
        );

        // when
        runner.run(Operation.TRANSCODE, args, Duration.ofSeconds(30));

        // then
        assertThat(durationCount("transcode", "success")).isEqualTo(1);
        assertThat(activeCount()).isZero();
    }

    @Test
    @DisplayName("ffmpeg 이 0 이 아닌 코드로 끝나면 PROCESSING_FAILED 로 실패한다")
    void shouldThrowProcessingFailed_whenExitCodeIsNonZero() {
        // given
        List<String> args = List.of("-y", "-i", "/nonexistent/input.mp4", "-f", "null", "-");

        // when & then
        assertThatThrownBy(() -> runner.run(Operation.THUMBNAIL, args, Duration.ofSeconds(30)))
                .isInstanceOf(VideoProcessingException.class)
                .extracting(e -> ((VideoProcessingException) e).errorType())
                .isEqualTo(VideoProcessingErrorType.PROCESSING_FAILED);
        assertThat(durationCount("thumbnail", "failure")).isEqualTo(1);
        assertThat(activeCount()).isZero();
    }

    @Test
    @DisplayName("타임아웃을 넘기면 프로세스를 끊고 PROCESSING_FAILED 로 실패한다")
    void shouldThrowProcessingFailed_whenTimedOut() {
        // given — 60초짜리 합성 입력을 null 출력으로 실시간 인코딩해 타임아웃을 확실히 넘긴다
        List<String> args = List.of(
                "-y", "-re",
                "-f", "lavfi", "-i", "testsrc=duration=60:size=320x240:rate=30",
                "-f", "null", "-"
        );

        // when & then
        assertThatThrownBy(() -> runner.run(Operation.TRANSCODE, args, Duration.ofMillis(500)))
                .isInstanceOf(VideoProcessingException.class)
                .extracting(e -> ((VideoProcessingException) e).errorType())
                .isEqualTo(VideoProcessingErrorType.PROCESSING_FAILED);
        assertThat(durationCount("transcode", "timeout")).isEqualTo(1);
        assertThat(activeCount()).isZero();
    }

    private long durationCount(String operation, String outcome) {
        return registry.get("record.ffmpeg.duration")
                .tag("operation", operation)
                .tag("outcome", outcome)
                .timer()
                .count();
    }

    private double activeCount() {
        return registry.get("record.ffmpeg.active").gauge().value();
    }
}
