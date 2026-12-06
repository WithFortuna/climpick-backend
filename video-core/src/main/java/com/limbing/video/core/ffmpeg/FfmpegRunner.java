package com.limbing.video.core.ffmpeg;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.limbing.video.core.failure.VideoProcessingErrorType;
import com.limbing.video.core.failure.VideoProcessingException;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import ws.schild.jave.process.ffmpeg.DefaultFFMPEGLocator;

/**
 * [video-core] 번들 ffmpeg(JAVE2) 프로세스 실행기 — 낮은 CPU 우선순위(nice) 실행·타임아웃·출력 소비·실패 진단 로그를 담당한다.
 *
 * <p>JAVE2 의 고수준 API(Encoder/ScreenExtractor)가 표현하지 못하는 옵션(CRF, scale 표현식 등)을 쓰는
 * 호출자들이 공유한다. 실패는 모두 {@link VideoProcessingErrorType#PROCESSING_FAILED} 로 수렴한다.
 *
 * <p>메트릭: {@code record.ffmpeg.duration}(operation·outcome 태그별 실행 시간), {@code record.ffmpeg.active}(실행 중 프로세스 수).
 */
@Slf4j
public class FfmpegRunner {

    /** 실패 진단용으로 보관할 ffmpeg stderr 마지막 줄 수. */
    private static final int STDERR_TAIL_LINES = 40;

    private static final String DURATION_METRIC = "record.ffmpeg.duration";

    /** 0(기본)~19, 클수록 양보한다. 권한 없이 낮출 수만 있다. */
    private static final int NICE_LEVEL = 10;

    private final String ffmpegPath = new DefaultFFMPEGLocator().getExecutablePath();
    private final MeterRegistry meterRegistry;
    private final AtomicInteger active = new AtomicInteger();
    private final Map<Operation, Map<Outcome, Timer>> durationTimers = new EnumMap<>(Operation.class);

    public FfmpegRunner(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        meterRegistry.gauge("record.ffmpeg.active", active);
        // 첫 실행 때 등록하면 Prometheus 가 0 을 본 적이 없어 rate/increase 가 기동 후 첫 증가분을 놓친다.
        for (Operation operation : Operation.values()) {
            Map<Outcome, Timer> byOutcome = new EnumMap<>(Outcome.class);
            for (Outcome outcome : Outcome.values()) {
                byOutcome.put(outcome, Timer.builder(DURATION_METRIC)
                        .tag("operation", operation.tag())
                        .tag("outcome", outcome.tag())
                        .register(meterRegistry));
            }
            durationTimers.put(operation, byOutcome);
        }
    }

    /** 트랜스코딩(수 분)과 썸네일(수 초)은 소요 시간 규모가 달라 메트릭을 섞지 않도록 구분한다. */
    public enum Operation {
        TRANSCODE, THUMBNAIL;

        String tag() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private enum Outcome {
        SUCCESS, FAILURE, TIMEOUT;

        String tag() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * @param operation 메트릭 구분용 호출 용도
     * @param args      ffmpeg 바이너리 경로를 제외한 인자 목록
     * @param timeout   초과 시 프로세스를 강제 종료하고 실패로 처리한다
     */
    public void run(Operation operation, List<String> args, Duration timeout) {
        List<String> command = buildCommand(args);

        Timer.Sample sample = Timer.start(meterRegistry);
        Outcome outcome = Outcome.FAILURE;
        active.incrementAndGet();
        Process process = null;
        try {
            process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start();

            // 출력 소비는 별도 스레드에서 — 이 스레드가 EOF 까지 읽으면 waitFor 타임아웃이 무력화된다.
            CompletableFuture<Deque<String>> outputTail = consumeOutputAsync(process);

            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                outcome = Outcome.TIMEOUT;
                log.error("ffmpeg 타임아웃({}) — args={}", timeout, args);
                throw new VideoProcessingException(VideoProcessingErrorType.PROCESSING_FAILED);
            }
            if (process.exitValue() != 0) {
                log.error("ffmpeg 실패 exit={} — 출력 마지막 {}줄:\n{}",
                        process.exitValue(), STDERR_TAIL_LINES,
                        String.join("\n", outputTail.join()));
                throw new VideoProcessingException(VideoProcessingErrorType.PROCESSING_FAILED);
            }
            outcome = Outcome.SUCCESS;
        } catch (VideoProcessingException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new VideoProcessingException(VideoProcessingErrorType.PROCESSING_FAILED, e);
        } catch (Exception e) {
            throw new VideoProcessingException(VideoProcessingErrorType.PROCESSING_FAILED, e);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
            active.decrementAndGet();
            sample.stop(durationTimers.get(operation).get(outcome));
        }
    }

    // API 스레드와 같은 우선순위로 CPU 를 다투면 영상 처리 중 API 지연이 튄다(#281).
    // nice 는 exec 으로 ffmpeg 를 대체 실행하므로 Process 의 PID 가 곧 ffmpeg 이고, 타임아웃 강제 종료도 그대로 닿는다.
    List<String> buildCommand(List<String> args) {
        List<String> command = new ArrayList<>(args.size() + 4);
        command.addAll(List.of("nice", "-n", String.valueOf(NICE_LEVEL), ffmpegPath));
        command.addAll(args);
        return command;
    }

    /** ffmpeg 출력을 소비해 파이프 버퍼 블로킹을 막고, 진단용으로 마지막 줄들만 보관한다. */
    private static CompletableFuture<Deque<String>> consumeOutputAsync(Process process) {
        return CompletableFuture.supplyAsync(() -> {
            Deque<String> tail = new ArrayDeque<>(STDERR_TAIL_LINES);
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (tail.size() == STDERR_TAIL_LINES) {
                        tail.removeFirst();
                    }
                    tail.addLast(line);
                }
            } catch (IOException e) {
                // 프로세스 강제 종료 시 스트림이 닫히며 발생할 수 있다 — 진단 로그 수집 실패는 무시한다.
            }
            return tail;
        });
    }
}
