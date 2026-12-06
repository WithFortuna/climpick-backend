package com.limbing.limbing.notification.internal.domain;

public enum NotificationType {
    /** 영상에 좋아요. 수신자 = 영상 소유자 */
    RECORD_LIKED(NotificationCategory.LIKE),
    /** 댓글에 좋아요. 수신자 = 댓글 작성자 */
    COMMENT_LIKED(NotificationCategory.LIKE),
    /** 영상에 댓글. 수신자 = 영상 소유자 */
    COMMENT_CREATED(NotificationCategory.COMMENT),
    /** 댓글에 답글. 수신자 = 부모 댓글 작성자 */
    REPLY_CREATED(NotificationCategory.COMMENT),
    /** 팔로우. 수신자 = 팔로우 당한 사람 */
    USER_FOLLOWED(NotificationCategory.FOLLOW),
    /** 크루 가입 신청. 수신자 = 크루 리더 */
    CREW_JOIN_REQUESTED(NotificationCategory.CREW),
    /** 가입 신청 승인. 수신자 = 신청자 */
    CREW_APPLICATION_APPROVED(NotificationCategory.CREW),
    /** 가입 신청 거절. 수신자 = 신청자 */
    CREW_APPLICATION_REJECTED(NotificationCategory.CREW),
    /** 크루 강퇴. 수신자 = 강퇴된 멤버 */
    CREW_MEMBER_EXPELLED(NotificationCategory.CREW),
    /** 티어·디비전 승급. 수신자 = 본인 */
    TIER_PROMOTED(NotificationCategory.ACHIEVEMENT),
    /** 전체 리더보드 구간 진입. 수신자 = 본인 */
    LEADERBOARD_BAND_ENTERED(NotificationCategory.ACHIEVEMENT),
    /** 세그먼트 보드(암장 × 보드 × 기간) TOP3 진입. 수신자 = 본인 */
    SEGMENT_TOP3_ENTERED(NotificationCategory.ACHIEVEMENT),
    /** 영상 완등 통합 난이도 최고값 갱신. 수신자 = 본인 */
    PERSONAL_BEST_UPDATED(NotificationCategory.ACHIEVEMENT),
    /** 투표 시작. 수신자 = 그 회차 ACTIVE 후보 등록자 */
    CONTEST_VOTING_STARTED(NotificationCategory.CONTEST),
    /** 투표 마감 임박. 수신자 = 그 회차 ACTIVE 후보 등록자 */
    CONTEST_VOTING_ENDING_SOON(NotificationCategory.CONTEST),
    /** 결과 발표. 수신자 = 정산된 회차의 후보 등록자 */
    CONTEST_RESULT_ANNOUNCED(NotificationCategory.CONTEST),
    /** 수상(1~3위). 수신자 = 입상 후보 등록자 */
    CONTEST_AWARDED(NotificationCategory.CONTEST),
    /** 신고로 후보 제외. 수신자 = 제외된 후보 등록자 */
    CONTEST_ENTRY_EXCLUDED(NotificationCategory.CONTEST),
    /** 다음 회차 후보 모집 마감 임박. 수신자 = 모집 기간에 공개 영상을 올렸지만 아직 미등록인 유저 */
    CONTEST_RECRUITMENT_ENDING_SOON(NotificationCategory.CONTEST);

    private final NotificationCategory category;

    NotificationType(NotificationCategory category) {
        this.category = category;
    }

    public NotificationCategory category() {
        return category;
    }
}
