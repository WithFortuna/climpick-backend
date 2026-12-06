package com.limbing.limbing.common.web.idempotency;

/** [INTERNAL] 멱등키 선점 결과. 필터는 이 다섯 갈래로만 분기한다. */
sealed interface IdempotencyReservation {

    /** 이 요청이 키를 선점했다. 업무를 실행하고 결과를 {@code id} 행에 기록한다. */
    record Acquired(Long id) implements IdempotencyReservation {
    }

    /** 같은 요청이 이미 완료됐다. 저장된 응답을 그대로 돌려준다. */
    record Replay(int status, String contentType, String body) implements IdempotencyReservation {
    }

    /** 같은 요청이 이미 완료됐지만 응답이 저장 상한을 넘어 상태 코드만 남아 있다. */
    record ReplayWithoutBody(int status) implements IdempotencyReservation {
    }

    /** 같은 요청의 최초 처리가 아직 끝나지 않았다. */
    record InProgress() implements IdempotencyReservation {
    }

    /** 같은 키를 다른 요청에 썼다. */
    record Mismatch() implements IdempotencyReservation {
    }
}
