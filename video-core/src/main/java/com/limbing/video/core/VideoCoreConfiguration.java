package com.limbing.video.core;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.limbing.video.core.ffmpeg.FfmpegRunner;
import com.limbing.video.core.ffmpeg.ThumbnailExtractor;
import com.limbing.video.core.ffmpeg.VideoTranscoder;
import com.limbing.video.core.ffmpeg.VideoValidator;
import com.limbing.video.core.storage.RecordVideoArtifactKeys;
import com.limbing.video.core.storage.VideoObjectStorage;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * [video-core] 후처리 빈 등록. 이 패키지는 앱({@code com.limbing.limbing})의 컴포넌트 스캔 밖이라 앱과 워커가 각각
 * {@code @Import(VideoCoreConfiguration.class)} 한다. {@link VideoObjectStorage} 구현은 가져다 쓰는 쪽이 빈으로 둔다.
 */
@Configuration(proxyBeanMethods = false)
public class VideoCoreConfiguration {

    @Bean
    FfmpegRunner ffmpegRunner(MeterRegistry meterRegistry) {
        return new FfmpegRunner(meterRegistry);
    }

    @Bean
    VideoValidator videoValidator() {
        return new VideoValidator();
    }

    @Bean
    VideoTranscoder videoTranscoder(FfmpegRunner ffmpegRunner) {
        return new VideoTranscoder(ffmpegRunner);
    }

    @Bean
    ThumbnailExtractor thumbnailExtractor(FfmpegRunner ffmpegRunner) {
        return new ThumbnailExtractor(ffmpegRunner);
    }

    /**
     * 키 접두사는 앱과 워커가 같은 설정 키({@code cloud.aws.s3.key-prefix})로 받는다. core 는 설정 파일을 두지 않는다 —
     * {@code @Value} 는 이 설정을 {@code @Import} 한 쪽의 Environment(앱 {@code config/s3.yml}, 워커 {@code application.yaml})에서 읽는다.
     */
    @Bean
    RecordVideoArtifactKeys recordVideoArtifactKeys(@Value("${cloud.aws.s3.key-prefix:}") String keyPrefix) {
        return new RecordVideoArtifactKeys(keyPrefix);
    }

    @Bean
    VideoPostProcessingPipeline videoPostProcessingPipeline(
            RecordVideoArtifactKeys artifactKeys,
            VideoObjectStorage storage,
            VideoValidator videoValidator,
            VideoTranscoder videoTranscoder,
            ThumbnailExtractor thumbnailExtractor) {
        return new VideoPostProcessingPipeline(artifactKeys, storage, videoValidator, videoTranscoder, thumbnailExtractor);
    }
}
