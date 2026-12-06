package com.limbing.limbing.record.internal.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import com.limbing.video.core.VideoCoreConfiguration;


/**
 * [INTERNAL] :video-core 의 후처리 빈(ffmpeg·파이프라인·산출물 키)을 앱에 들인다. 그 패키지는 컴포넌트 스캔 밖이다.
 * 스토리지 포트({@code VideoObjectStorage})는 {@code S3FileStorage} 가 구현한다.
 */
@Configuration(proxyBeanMethods = false)
@Import(VideoCoreConfiguration.class)
public class RecordVideoCoreConfig {
}
