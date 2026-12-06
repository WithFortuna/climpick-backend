package com.limbing.limbing.notification.internal.config;

import java.util.concurrent.Executor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * [INTERNAL] 알림 생성·발송용 전용 풀.
 *
 * <p>알림은 좋아요·팔로우 같은 사용자 요청에 얹혀 발생하지만 응답에 필요한 값은 아니다.
 * 요청 스레드에서 떼어내 응답 지연에 얹히지 않게 한다.
 *
 * <p>카운트 풀({@code userStatCountExecutor})과 분리하는 이유는 이후 단계의 FCM 호출 지연이
 * 이 풀에 머물러도 카운트 갱신이 밀리지 않게 하기 위해서다.
 */
@Configuration
@EnableAsync
public class NotificationAsyncConfig {

    public static final String NOTIFICATION_EXECUTOR = "notificationExecutor";
    public static final String CONTEST_NOTIFICATION_EXECUTOR = "contestNotificationExecutor";

    @Bean(NOTIFICATION_EXECUTOR)
    public Executor notificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("notification-");
        executor.initialize();
        return executor;
    }

    // 수백 명 fan-out 이 좋아요·댓글 알림 풀을 분 단위로 점유하지 않게 별도 풀로 둔다.
    @Bean(CONTEST_NOTIFICATION_EXECUTOR)
    public Executor contestNotificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(1000);
        executor.setThreadNamePrefix("contest-notification-");
        executor.initialize();
        return executor;
    }
}
