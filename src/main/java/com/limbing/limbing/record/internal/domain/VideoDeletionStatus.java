package com.limbing.limbing.record.internal.domain;

/**
 * [INTERNAL] 삭제 대상 영상 리소스의 처리 상태.
 */
public enum VideoDeletionStatus {

    /** 소프트 삭제됨. 스토리지에서 아직 물리 삭제되지 않아 배치의 처리를 기다리는 상태. */
    PENDING,

    /** 배치가 스토리지에서 물리 삭제를 마친 상태. */
    PURGED
}
