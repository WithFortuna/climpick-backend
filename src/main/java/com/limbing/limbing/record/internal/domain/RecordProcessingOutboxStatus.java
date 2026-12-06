package com.limbing.limbing.record.internal.domain;

/**
 * [INTERNAL] 영상 후처리 outbox 발행 상태.
 */
public enum RecordProcessingOutboxStatus {

    /** 발행 대기. sweeper 가 집어 발행한다(적재 시 초기값). */
    PENDING,

    /** 발행 시도 중. publisher confirm 대기 상태. */
    PUBLISHING,

    /** broker 가 수신을 확정(ack)한 상태. */
    PUBLISHED,

    /** 발행 시도 상한 초과로 포기한 상태. */
    FAILED
}
