package com.limbing.limbing.rank.internal.celebration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;

import com.limbing.limbing.rank.TierCelebrationPendingEvent;
import com.limbing.limbing.rank.internal.achievement.service.RatingAchievementEvaluator;
import com.limbing.limbing.rank.internal.achievement.service.RatingSnapshotOverwriter;
import com.limbing.limbing.rank.internal.celebration.service.TierCelebrationSeenService;
import com.limbing.limbing.support.AsyncSideEffectSupport;
import com.limbing.limbing.support.rank.RankSeedSupport;
import com.limbing.limbing.user.Tier;

/**
 * 레이팅 평가 뒤 축하한 티어 자동 갱신과 무음 신호 (RANK-009).
 *
 * <p>레이팅 행을 직접 심고 평가기·덮어쓰기를 바로 불러 스냅샷 전이만 본다. 무음 신호는 알리는 경로
 * ({@link RatingAchievementEvaluator})에서만 나고 알리지 않는 경로({@link RatingSnapshotOverwriter})는 상태만 맞춘다.
 *
 * <p>평가가 성취 알림 연쇄(비동기)도 띄우므로 users 삭제 전에 그 연쇄가 끝나길 기다리고 부산물을 지운다.
 */
@Import(TierCelebrationReconcileIntegrationTest.PendingEventCapture.class)
@DisplayName("티어 승급 연출 자동 갱신 통합 테스트")
class TierCelebrationReconcileIntegrationTest extends RankSeedSupport {

    private static final String UNRANKED = null;
    private static final String BRONZE = "10.0";
    private static final String SILVER_III = "250.0";
    private static final String SILVER_II = "350.0";
    private static final String GOLD = "700.0";

    @Autowired
    private RatingAchievementEvaluator evaluator;
    @Autowired
    private RatingSnapshotOverwriter overwriter;
    @Autowired
    private TierCelebrationSeenService seenService;
    @Autowired
    private PendingEventCapture capture;

    private final List<Long> seeded = new ArrayList<>();

    @BeforeEach
    void clearCapture() {
        capture.clear();
    }

    @AfterEach
    void cleanUpAchievementSideEffects() {
        AsyncSideEffectSupport.cleanupAchievementSideEffects(jdbcTemplate, rankAchievementExecutor, seeded);
    }

    @Test
    @DisplayName("브론즈 위로 첫 배치되면 축하한 티어는 비어 있고 무음 신호가 한 번 난다")
    void shouldSignalOnce_whenFirstPlacedAboveBronze() {
        // given
        long me = user(UNRANKED);
        evaluator.evaluate(me);

        // when
        rate(me, SILVER_III);
        evaluator.evaluate(me);

        // then
        assertThat(celebratedTierOf(me)).isNull();
        assertThat(capture.tiersOf(me)).containsExactly(Tier.SILVER);
    }

    @Test
    @DisplayName("브론즈 첫 배치는 축하한 티어를 브론즈로 채우고 신호를 내지 않으며, 그 뒤 실버로 오르면 신호가 난다")
    void shouldFillBronzeSilently_thenSignalOnPromotion() {
        // given
        long me = user(UNRANKED);
        evaluator.evaluate(me);

        // when
        rate(me, BRONZE);
        evaluator.evaluate(me);

        // then
        assertThat(celebratedTierOf(me)).isEqualTo("BRONZE");
        assertThat(capture.tiersOf(me)).isEmpty();

        // when
        rate(me, SILVER_III);
        evaluator.evaluate(me);

        // then
        assertThat(capture.tiersOf(me)).containsExactly(Tier.SILVER);
    }

    @Test
    @DisplayName("디비전만 오르거나 이미 pending 인 채로 더 오르면 신호가 또 나지 않는다")
    void shouldNotSignalAgain_whenDivisionOnlyOrAlreadyPending() {
        // given
        long me = user(SILVER_III);
        evaluator.evaluate(me);
        capture.clear();

        // when
        rate(me, SILVER_II);
        evaluator.evaluate(me);
        rate(me, GOLD);
        evaluator.evaluate(me);

        // then
        assertThat(capture.tiersOf(me)).isEmpty();
        assertThat(celebratedTierOf(me)).isNull();
    }

    @Test
    @DisplayName("강등하면 축하한 티어를 현재 티어로 내리고, 같은 티어로 다시 오르면 신호가 다시 난다")
    void shouldLowerOnDemotion_andSignalOnRepromotion() {
        // given
        long me = user(GOLD);
        evaluator.evaluate(me);
        seenService.markSeen(me, Tier.GOLD);
        capture.clear();

        // when
        rate(me, SILVER_III);
        evaluator.evaluate(me);

        // then
        assertThat(celebratedTierOf(me)).isEqualTo("SILVER");
        assertThat(capture.tiersOf(me)).isEmpty();

        // when
        rate(me, GOLD);
        evaluator.evaluate(me);

        // then
        assertThat(capture.tiersOf(me)).containsExactly(Tier.GOLD);
    }

    @Test
    @DisplayName("강등 뒤 늦게 도착한 옛 티어의 seen 은 현재 티어로 잘려, 재승급 때 신호가 다시 난다")
    void shouldSignalOnRepromotion_whenLateSeenArrivesAfterDemotion() {
        // given — 골드 pending 인 채 조회만 하고 seen 을 보내기 전에 강등된다
        long me = user(GOLD);
        evaluator.evaluate(me);
        rate(me, SILVER_III);
        evaluator.evaluate(me);
        capture.clear();

        // when — 늦은 seen(GOLD) 뒤 재승급
        seenService.markSeen(me, Tier.GOLD);
        assertThat(celebratedTierOf(me)).isEqualTo("SILVER");
        rate(me, GOLD);
        evaluator.evaluate(me);

        // then
        assertThat(capture.tiersOf(me)).containsExactly(Tier.GOLD);
    }

    @Test
    @DisplayName("표본 게이트를 벗어나 언랭크로 돌아가면 축하한 티어를 비운다")
    void shouldResetCelebratedTier_whenBackToUnranked() {
        // given
        long me = user(GOLD);
        evaluator.evaluate(me);
        seenService.markSeen(me, Tier.GOLD);

        // when
        jdbcTemplate.update("UPDATE rank_user_ratings SET rating_sample_count = 0 WHERE user_id = ?", me);
        evaluator.evaluate(me);

        // then
        assertThat(celebratedTierOf(me)).isNull();
    }

    @Test
    @DisplayName("알리지 않는 덮어쓰기도 강등·브론즈 배치는 맞추지만 승급 신호는 내지 않는다")
    void shouldReconcileWithoutSignal_whenOverwrittenSilently() {
        // given
        long me = user(GOLD);
        overwriter.overwrite(me);
        seenService.markSeen(me, Tier.GOLD);

        // when — 강등
        rate(me, BRONZE);
        overwriter.overwrite(me);

        // then
        assertThat(celebratedTierOf(me)).isEqualTo("BRONZE");

        // when — 관리자 정정으로 승급
        rate(me, GOLD);
        overwriter.overwrite(me);

        // then — 신호 없이 pending 만 남는다
        assertThat(celebratedTierOf(me)).isEqualTo("BRONZE");
        assertThat(capture.tiersOf(me)).isEmpty();
    }

    private long user(String ratingScore) {
        long id = insertUser();
        seeded.add(id);
        insertRating(id, ratingScore, ratingScore == null ? 0 : 3);
        return id;
    }

    private void rate(long userId, String ratingScore) {
        jdbcTemplate.update("UPDATE rank_user_ratings SET rating_score = ?, rating_sample_count = 3 WHERE user_id = ?",
                new java.math.BigDecimal(ratingScore), userId);
    }

    private String celebratedTierOf(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT celebrated_tier FROM rank_achievement_snapshots WHERE user_id = ?", String.class, userId);
    }

    static class PendingEventCapture {

        private final List<TierCelebrationPendingEvent> events = new CopyOnWriteArrayList<>();

        @EventListener
        public void on(TierCelebrationPendingEvent event) {
            events.add(event);
        }

        List<Tier> tiersOf(long userId) {
            return events.stream().filter(event -> event.userId() == userId).map(TierCelebrationPendingEvent::tier)
                    .toList();
        }

        void clear() {
            events.clear();
        }
    }
}
