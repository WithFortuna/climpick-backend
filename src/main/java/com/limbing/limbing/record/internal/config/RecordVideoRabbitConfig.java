package com.limbing.limbing.record.internal.config;

import java.time.Duration;

import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.amqp.support.converter.DefaultJacksonJavaTypeMapper;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;

import com.limbing.limbing.record.internal.messaging.RecordVideoListenerConstant;
import com.limbing.limbing.record.internal.service.RecordVideoFailureClassifier;
import com.limbing.video.core.messaging.RecordVideoProcessConstant;

import tools.jackson.databind.JavaType;

/**
 * [INTERNAL] 영상 후처리 RabbitMQ 토폴로지·발행 템플릿·리스너 컨테이너 설정.
 *
 * <p>컨버터는 빈으로 노출하지 않고 내부에서 생성한다 — 두 번째 {@code MessageConverter} 빈이 생기면
 * Boot 기본 리스너 팩토리가 유일 후보를 찾지 못해 다른 모듈(gym DLQ 등)의 JSON 변환이 깨진다.
 */
@Configuration
public class RecordVideoRabbitConfig {

    /** 첫 시도 이후 추가 재시도 횟수(소진 시 DLQ). */
    private static final long MAX_RETRIES = 3;
    private static final Duration BACKOFF_INITIAL = Duration.ofSeconds(1);
    private static final double BACKOFF_MULTIPLIER = 2.0;
    private static final Duration BACKOFF_MAX = Duration.ofSeconds(10);
    private static final Duration BACKOFF_JITTER = Duration.ofMillis(500);

    /**
     * ffmpeg 는 1 스레드({@code VideoTranscoder})라 소비자 수 = 사용 코어 수다. vCPU 2개 서버에 맞춰 2개로 고정하고
     * prefetch 1 로 공정 분배한다(#281). 몰리면 큐 대기가 늘지만 API 응답·메모리(swap)를 지키는 쪽을 택한다.
     * Blue-Green 전환 중에는 두 인스턴스가 함께 소비해 잠깐 4개까지 돌 수 있다.
     */
    private static final int CONCURRENT_CONSUMERS = 2;
    private static final int MAX_CONCURRENT_CONSUMERS = 2;
    private static final int PREFETCH_COUNT = 1;

    /**
     * 처리 요청 토폴로지(앱 outbox → 앱 처리 리스너 또는 워커). 재시도 소진·영구 실패는 DLQ 로 가고 앱이 FAILED 로 마킹한다.
     */
    @Bean
    Declarables recordVideoProcessRequestTopology() {
        DirectExchange exchange =
                new DirectExchange(RecordVideoProcessConstant.PROCESS_EXCHANGE, true, false);
        DirectExchange deadLetterExchange =
                new DirectExchange(RecordVideoProcessConstant.DLX_EXCHANGE, true, false);

        Queue queue = QueueBuilder.durable(RecordVideoProcessConstant.PROCESS_QUEUE)
                .deadLetterExchange(RecordVideoProcessConstant.DLX_EXCHANGE)
                .deadLetterRoutingKey(RecordVideoProcessConstant.DLQ_ROUTING_KEY)
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(RecordVideoProcessConstant.DLQ_QUEUE).build();

        return new Declarables(
                exchange, deadLetterExchange,
                queue, deadLetterQueue,
                BindingBuilder.bind(queue).to(exchange).with(RecordVideoProcessConstant.PROCESS_ROUTING_KEY),
                BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange)
                        .with(RecordVideoProcessConstant.DLQ_ROUTING_KEY)
        );
    }

    /**
     * 처리 완료 토폴로지(워커 → 앱 완료 리스너). 워커 계정은 configure 권한이 없어 이쪽도 앱이 선언한다.
     * 완료 반영에 끝내 실패한 건은 완료 DLQ 로 간다.
     */
    @Bean
    Declarables recordVideoProcessCompletedTopology() {
        DirectExchange exchange =
                new DirectExchange(RecordVideoProcessConstant.COMPLETED_EXCHANGE, true, false);
        DirectExchange deadLetterExchange =
                new DirectExchange(RecordVideoProcessConstant.COMPLETED_DLX_EXCHANGE, true, false);

        Queue queue = QueueBuilder.durable(RecordVideoProcessConstant.COMPLETED_QUEUE)
                .deadLetterExchange(RecordVideoProcessConstant.COMPLETED_DLX_EXCHANGE)
                .deadLetterRoutingKey(RecordVideoProcessConstant.COMPLETED_DLQ_ROUTING_KEY)
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(RecordVideoProcessConstant.COMPLETED_DLQ_QUEUE).build();

        return new Declarables(
                exchange, deadLetterExchange,
                queue, deadLetterQueue,
                BindingBuilder.bind(queue).to(exchange).with(RecordVideoProcessConstant.COMPLETED_ROUTING_KEY),
                BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange)
                        .with(RecordVideoProcessConstant.COMPLETED_DLQ_ROUTING_KEY)
        );
    }

    /**
     * 영상 후처리 발행 전용 템플릿. publisher confirm 콜백은 템플릿당 하나만 등록할 수 있어
     * 전역 {@code rabbitTemplate}(gym outbox 가 사용)과 분리한다.
     */
    @Bean
    RabbitTemplate recordVideoRabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter());
        template.setMandatory(true);
        return template;
    }

    @Bean(RecordVideoListenerConstant.LISTENER_FACTORY)
    SimpleRabbitListenerContainerFactory recordVideoListenerContainerFactory(
            ConnectionFactory connectionFactory,
            RecordVideoFailureClassifier failureClassifier) {

        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(jsonMessageConverter());
        factory.setDefaultRequeueRejected(false);
        factory.setPrefetchCount(PREFETCH_COUNT);
        factory.setConcurrentConsumers(CONCURRENT_CONSUMERS);
        factory.setMaxConcurrentConsumers(MAX_CONCURRENT_CONSUMERS);
        factory.setAdviceChain(retryInterceptor(failureClassifier));
        return factory;
    }

    // 재시도 정책
    private MethodInterceptor retryInterceptor(RecordVideoFailureClassifier failureClassifier) {
        // 재시도 가치 있는(일시/인프라) 예외만 재시도. predicate 가 cause 체인을 보므로
        // 리스너 예외 래핑(ListenerExecutionFailedException)에도 정상 분류되고,
        // 그 외(영상 결함 등 영구 실패)는 재시도 없이 즉시 복구(reject → DLX → DLQ)된다.
        RetryPolicy retryPolicy = RetryPolicy.builder()
                .maxRetries(MAX_RETRIES)
                .delay(BACKOFF_INITIAL)
                .multiplier(BACKOFF_MULTIPLIER)
                .maxDelay(BACKOFF_MAX)
                .jitter(BACKOFF_JITTER)
                .predicate(failureClassifier::isRetryable)
                .build();

        return RetryInterceptorBuilder.stateless()
                .retryPolicy(retryPolicy)
                .recoverer(new RejectAndDontRequeueRecoverer())
                .build();
    }

    /** 발행 템플릿·리스너가 공유하는 JSON 컨버터(타입 헤더 미탑재). 빈으로 노출하지 않는다. */
    private static MessageConverter jsonMessageConverter() {
        DefaultJacksonJavaTypeMapper noTypeHeaderMapper = new DefaultJacksonJavaTypeMapper() {
            @Override
            public void fromJavaType(JavaType javaType, MessageProperties properties) {
                // intentionally no-op: 발행 메시지에 타입 헤더를 싣지 않는다.
            }
        };
        JacksonJsonMessageConverter converter = new JacksonJsonMessageConverter();
        converter.setJavaTypeMapper(noTypeHeaderMapper);
        return converter;
    }
}
