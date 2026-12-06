package com.google.firebase.messaging;

import com.google.firebase.ErrorCode;
import com.google.firebase.FirebaseException;

/**
 * {@code SendResponse}·{@code FirebaseMessagingException} 은 final 이고 생성 경로가 패키지 비공개다.
 * final 클래스를 mock 하는 대신 같은 패키지 이름의 테스트 클래스에서 실제 인스턴스를 만들어 준다.
 */
public final class SendResponseFixtures {

    private SendResponseFixtures() {
    }

    public static SendResponse success(String messageId) {
        return SendResponse.fromMessageId(messageId);
    }

    /** {@code messagingErrorCode} 가 null 이면 FCM 이 세부 코드를 주지 않은 실패를 흉내낸다. */
    public static SendResponse failure(MessagingErrorCode messagingErrorCode) {
        return SendResponse.fromException(exception(messagingErrorCode));
    }

    public static FirebaseMessagingException exception(MessagingErrorCode messagingErrorCode) {
        if (messagingErrorCode == null) {
            return new FirebaseMessagingException(ErrorCode.INTERNAL, "fixture failure without messaging code");
        }
        FirebaseException base = new FirebaseException(ErrorCode.INVALID_ARGUMENT, "fixture failure", null);
        return FirebaseMessagingException.withMessagingErrorCode(base, messagingErrorCode);
    }
}
