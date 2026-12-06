package com.limbing.limbing.notification.internal.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "알림 설정 변경 요청. 값을 보낸 필드만 변경된다(부분 수정). 모든 필드가 비어 있으면 400.")
public record UpdateNotificationSettingsRequest(
        @Schema(description = "푸시 마스터 스위치. OFF 여도 인앱 알림함에는 계속 쌓인다.", example = "true")
        Boolean pushEnabled,

        @Schema(description = "좋아요 알림(영상·댓글 좋아요). OFF 면 알림 자체를 생성하지 않는다.", example = "true")
        Boolean likeEnabled,

        @Schema(description = "댓글·답글 알림", example = "true")
        Boolean commentEnabled,

        @Schema(description = "팔로우 알림", example = "true")
        Boolean followEnabled,

        @Schema(description = "크루 알림(가입 신청·승인/거절·강퇴)", example = "true")
        Boolean crewEnabled,

        @Schema(description = "성취 알림(티어 승급·리더보드 구간 진입·세그먼트 TOP3 진입·개인 최고 난이도 갱신)", example = "true")
        Boolean achievementEnabled,

        @Schema(description = "화제의 클라이머 알림(투표 시작·마감 임박·결과·수상·후보 제외·모집 마감 임박)", example = "true")
        Boolean contestEnabled
) {

    public boolean isEmpty() {
        return pushEnabled == null && likeEnabled == null && commentEnabled == null
                && followEnabled == null && crewEnabled == null && achievementEnabled == null
                && contestEnabled == null;
    }
}
