package com.limbing.limbing.record.internal.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * [INTERNAL] record 모듈 배치 스케줄링 활성화.
 *
 * {@code @EnableScheduling} 은 삭제 대상 영상 물리 삭제 배치({@code RecordVideoPurgeScheduler})와
 * 후처리 outbox sweeper({@code RecordVideoOutboxPublisher}) 구동을 위한 것이다.
 * (영상 후처리는 RabbitMQ 워커로 이관되어 전용 @Async 스레드 풀은 제거되었다.)
 */
@Configuration
@EnableScheduling
public class AsyncConfig {
}
