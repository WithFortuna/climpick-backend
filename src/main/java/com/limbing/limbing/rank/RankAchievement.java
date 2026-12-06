package com.limbing.limbing.rank;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * 한 평가에서 새로 달성한 랭크 성취 (RANK-008). {@link RankAchievementsUnlockedEvent} 에 실려 notification 으로 간다.
 *
 * <p>{@code kind} 로 하위 타입을 구분해 직렬화한다 — 이벤트 publication 이 JSON 으로 저장되므로 sealed 계층의
 * 실제 타입을 잃으면 재발행 때 역직렬화가 실패한다.
 *
 * <p>{@code occurrenceKey} 는 같은 달성을 다시 보내도 같은 값이다. 알림 dedup 키가 이 값에서 나오므로
 * 시각처럼 재발행마다 바뀌는 값을 넣지 않는다.
 *
 * <p>{@code priority} 는 묶음 푸시의 대표 성취를 고르는 순서다(작을수록 먼저): 티어 &gt; 리더보드 &gt; 세그먼트 &gt; PB.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes({
        @JsonSubTypes.Type(value = RankAchievement.TierPromoted.class, name = "TIER_PROMOTED"),
        @JsonSubTypes.Type(value = RankAchievement.LeaderboardBandEntered.class, name = "LEADERBOARD_BAND_ENTERED"),
        @JsonSubTypes.Type(value = RankAchievement.SegmentTop3Entered.class, name = "SEGMENT_TOP3_ENTERED"),
        @JsonSubTypes.Type(value = RankAchievement.PersonalBestUpdated.class, name = "PERSONAL_BEST_UPDATED")
})
public sealed interface RankAchievement {

    String occurrenceKey();

    int priority();

    /**
     * 티어·디비전 승급. {@code tier} 는 {@code com.limbing.limbing.user.Tier} 의 이름이고, {@code division} 은
     * 3=III, 2=II, 1=I 이며 단일 디비전 티어(MASTER)에서 null 이다.
     */
    record TierPromoted(String occurrenceKey, String tier, Integer division, BigDecimal ratingScore)
            implements RankAchievement {

        @Override
        public int priority() {
            return 1;
        }
    }

    /** 전체 리더보드 구간 진입. {@code band} 는 들어간 구간(예: 10 = TOP10), {@code rank} 는 평가 시점 순위다. */
    record LeaderboardBandEntered(String occurrenceKey, int band, long rank) implements RankAchievement {

        @Override
        public int priority() {
            return 2;
        }
    }

    /**
     * 세그먼트 보드 TOP3 진입. {@code board}·{@code periodType} 은 rank 보드·기간 코드 이름이고 {@code periodKey} 는
     * {@code yyyy-MM}(월간) 또는 {@code yyyy}(연간)이다. {@code gymDifficultyId} 는 Champion 보드에서만 채워진다.
     *
     * <p>{@code difficultyNamingType}·{@code difficultyName} 은 Champion 난이도의 표기다(gym 의 {@code DifficultyNaming}).
     * {@code COLOR} 면 이름은 색 코드(RED 등), {@code LABEL} 이면 자유 표기(V5 등)다. 검수 전 색이거나 Champion 이
     * 아니면 null 이고, 이 두 필드가 생기기 전에 저장된 publication 도 null 로 읽힌다.
     */
    record SegmentTop3Entered(String occurrenceKey, Long gymId, String gymName, String board, String periodType,
                              String periodKey, Long gymDifficultyId, String difficultyNamingType,
                              String difficultyName, long rank) implements RankAchievement {

        @Override
        public int priority() {
            return 3;
        }
    }

    /** 전체 암장 영상 완등의 통합 난이도 최고값 갱신. 딥링크는 {@code recordId} 기록 상세다. */
    record PersonalBestUpdated(String occurrenceKey, int scoreValue, Long standardDifficultyId, String difficultyName,
                               Long recordId, LocalDate climbDate) implements RankAchievement {

        @Override
        public int priority() {
            return 4;
        }
    }
}
