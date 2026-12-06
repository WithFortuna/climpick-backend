package com.limbing.limbing.record.internal.domain;

/**
 * [INTERNAL] 기록(영상)의 생명주기 상태.
 *
 * 업로드는 2단계로 진행된다.
 *  1차(RECORD-001) : 서버가 Record 를 PENDING으로 생성하고 Presigned URL 을 발급한다.
 *  2차            : 클라이언트가 S3 업로드를 마친 뒤 확정 API 로 #PROCESSING 으로 전이시킨다.
 */
public enum RecordStatus {

    /** 1차 등록 완료. 아직 영상이 S3 에 올라오지 않은 상태(url/thumbnail null). */
    PENDING,

    /** 2차 확정 완료. 업로드 알림을 받아 트랜스코딩/썸네일 추출 등 후처리가 진행 중인 상태. */
    PROCESSING,

    /** 후처리까지 끝나 공개 가능한 상태. */
    COMPLETED,

    /** 업로드 또는 후처리 실패. */
    FAILED
}
