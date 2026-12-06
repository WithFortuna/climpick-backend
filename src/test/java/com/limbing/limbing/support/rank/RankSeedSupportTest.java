package com.limbing.limbing.support.rank;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Phase 2 보드 테스트들이 공유하는 시딩이 스키마와 맞는지 한 번씩 호출해 본다. */
@DisplayName("랭크 시딩 헬퍼 통합 테스트")
class RankSeedSupportTest extends RankSeedSupport {

    @Test
    @DisplayName("모든 시딩 헬퍼가 스키마 제약을 통과하고 정리된다")
    void shouldSeedEveryFixture_whenHelpersCalled() throws Exception {
        // given
        long me = insertUser(new Attributes("MALE", 175, 178, 1995, 70));
        long other = insertUser();
        long gym = insertGym(true);
        long inactiveGym = insertGym(false);
        long mapped = insertMappedDifficulty(gym, "V3", 3, "V3");
        long unmapped = insertUnmappedDifficulty(gym, "미매핑", 4);
        long color = insertColorDifficulty(gym, "#00FF00", 5, CONFIRMED, standardDifficultyId("V4"));

        // when
        setHomeGym(me, gym);
        insertRating(me, "900.0", 10);
        insertUnratedStat(other);
        follow(me, other);
        block(other, me);
        long crew = insertCrew(me);
        addCrewMember(crew, other);
        long left = insertUser();
        addCrewMember(crew, left, "LEFT");
        long success = completed(me, gym, mapped, dayThisMonth(1));
        completedWithoutVideo(me, gym, unmapped, dayThisMonth(2));
        failed(me, gym, color, dayLastMonth(3));
        failedWithoutVideo(other, inactiveGym, null, today());
        softDelete(success);
        withdraw(left);

        // then
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM records WHERE user_id IN (?, ?)",
                Long.class, me, other)).isEqualTo(4);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM crew_members WHERE crew_id = ?",
                Long.class, crew)).isEqualTo(3);
        assertThat(scoreValueOf("V3")).isPositive();
        assertThat(gymNameOf(gym)).startsWith("rank-gym-");
        assertThat(nicknameOf(me)).startsWith("rank-");
        assertThat(bearerToken(me)).startsWith("Bearer ");
    }
}
