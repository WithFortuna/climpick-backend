package com.limbing.limbing.notification.internal.adapter.in.event;

import java.util.LinkedHashMap;
import java.util.Map;

import com.limbing.limbing.notification.internal.application.dto.NotificationCommand;
import com.limbing.limbing.notification.internal.domain.NotificationType;
import com.limbing.limbing.rank.RankAchievement;
import com.limbing.limbing.rank.RankAchievement.LeaderboardBandEntered;
import com.limbing.limbing.rank.RankAchievement.PersonalBestUpdated;
import com.limbing.limbing.rank.RankAchievement.SegmentTop3Entered;
import com.limbing.limbing.rank.RankAchievement.TierPromoted;

/**
 * [INTERNAL] 랭크 성취 1건 → 알림 커맨드. 유형별 필드를 문자열 payload 로 평탄화한다(null 값은 키를 넣지 않는다).
 *
 * <p>PB 의 기록 ID 는 payload 가 아니라 기존 {@code recordId} 참조로 싣는다 — 응답·푸시 data 의 기존 딥링크 경로를 그대로 탄다.
 */
final class RankAchievementPayloadMapper {

    private RankAchievementPayloadMapper() {
    }

    static NotificationCommand toCommand(Long userId, RankAchievement achievement) {
        NotificationType type = typeOf(achievement);
        Long recordId = achievement instanceof PersonalBestUpdated pb ? pb.recordId() : null;
        return new NotificationCommand(userId, null, type, recordId, null, null, payloadOf(achievement),
                NotificationCommand.dedupKeyOf(type, achievement.occurrenceKey()));
    }

    static NotificationType typeOf(RankAchievement achievement) {
        return switch (achievement) {
            case TierPromoted ignored -> NotificationType.TIER_PROMOTED;
            case LeaderboardBandEntered ignored -> NotificationType.LEADERBOARD_BAND_ENTERED;
            case SegmentTop3Entered ignored -> NotificationType.SEGMENT_TOP3_ENTERED;
            case PersonalBestUpdated ignored -> NotificationType.PERSONAL_BEST_UPDATED;
        };
    }

    static Map<String, String> payloadOf(RankAchievement achievement) {
        Map<String, String> payload = new LinkedHashMap<>();
        switch (achievement) {
            case TierPromoted tier -> {
                putIfPresent(payload, "tier", tier.tier());
                putIfPresent(payload, "division", tier.division());
                putIfPresent(payload, "ratingScore", tier.ratingScore() == null ? null : tier.ratingScore().toPlainString());
            }
            case LeaderboardBandEntered band -> {
                payload.put("band", String.valueOf(band.band()));
                payload.put("rank", String.valueOf(band.rank()));
            }
            case SegmentTop3Entered segment -> {
                putIfPresent(payload, "gymId", segment.gymId());
                putIfPresent(payload, "gymName", segment.gymName());
                putIfPresent(payload, "board", segment.board());
                putIfPresent(payload, "periodType", segment.periodType());
                putIfPresent(payload, "periodKey", segment.periodKey());
                putIfPresent(payload, "gymDifficultyId", segment.gymDifficultyId());
                putIfPresent(payload, "difficultyNamingType", segment.difficultyNamingType());
                putIfPresent(payload, "difficultyName", segment.difficultyName());
                payload.put("rank", String.valueOf(segment.rank()));
            }
            case PersonalBestUpdated pb -> {
                payload.put("scoreValue", String.valueOf(pb.scoreValue()));
                putIfPresent(payload, "standardDifficultyId", pb.standardDifficultyId());
                putIfPresent(payload, "difficultyName", pb.difficultyName());
                putIfPresent(payload, "climbDate", pb.climbDate());
            }
        }
        return payload;
    }

    private static void putIfPresent(Map<String, String> payload, String key, Object value) {
        if (value != null) {
            payload.put(key, String.valueOf(value));
        }
    }
}
