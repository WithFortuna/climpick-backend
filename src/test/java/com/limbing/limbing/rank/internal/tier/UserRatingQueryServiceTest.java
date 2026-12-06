package com.limbing.limbing.rank.internal.tier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.rank.internal.rating.repository.UserRatingJpaEntity;
import com.limbing.limbing.rank.internal.rating.repository.UserRatingJpaRepository;
import com.limbing.limbing.user.Tier;
import com.limbing.limbing.user.UserRatingInfo;
import com.limbing.limbing.user.UserTierInfo;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserRatingQueryService 단위 테스트")
class UserRatingQueryServiceTest {

    private static final Long USER_ID = 1L;

    @Mock
    private UserRatingJpaRepository userRatingJpaRepository;

    @Mock
    private TierResolver tierResolver;

    @InjectMocks
    private UserRatingQueryService userRatingQueryService;

    @Test
    @DisplayName("레이팅이 산출된 사용자는 티어명·디비전·레이팅을 돌려준다")
    void shouldReturnTier_whenRatingCalculated() {
        // given
        BigDecimal rating = new BigDecimal("428.6");
        givenRating(rating, 10, List.of());
        given(tierResolver.resolve(rating, 10)).willReturn(
            new TierRank(Tier.GOLD, 3, new BigDecimal("400"), new BigDecimal("450"), new BigDecimal("21.4")));

        // when
        Optional<UserTierInfo> result = userRatingQueryService.getTier(USER_ID);

        // then
        assertThat(result).contains(new UserTierInfo("GOLD", 3, rating,
            new BigDecimal("400"), new BigDecimal("450"), new BigDecimal("21.4")));
    }

    @Test
    @DisplayName("레이팅이 산출되지 않은 언랭크 사용자는 빈 값을 돌려준다")
    void shouldReturnEmpty_whenUnranked() {
        // given
        givenRating(null, 0, List.of());
        given(tierResolver.resolve(null, 0)).willReturn(null);

        // when
        Optional<UserTierInfo> result = userRatingQueryService.getTier(USER_ID);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("레이팅 행이 없는 사용자는 미산출 레이팅과 빈 티어를 돌려준다")
    void shouldReturnUnrated_whenRatingRowMissing() {
        // given
        given(userRatingJpaRepository.findById(USER_ID)).willReturn(Optional.empty());

        // when
        UserRatingInfo result = userRatingQueryService.getRating(USER_ID);

        // then
        assertThat(result).isEqualTo(UserRatingInfo.unrated());
    }

    @Test
    @DisplayName("레이팅과 티어를 같은 저장값에서 함께 판정한다")
    void shouldCarryTierWithRating_whenRatingCalculated() {
        // given
        BigDecimal rating = new BigDecimal("428.6");
        givenRating(rating, 10, List.of(20L));
        given(tierResolver.resolve(rating, 10)).willReturn(
            new TierRank(Tier.GOLD, 3, new BigDecimal("400"), new BigDecimal("450"), new BigDecimal("21.4")));

        // when
        UserRatingInfo result = userRatingQueryService.getRating(USER_ID);

        // then
        assertThat(result.score()).isEqualByComparingTo(rating);
        assertThat(result.unmappedGymIds()).containsExactly(20L);
        assertThat(result.tier().tier()).isEqualTo("GOLD");
    }

    private void givenRating(BigDecimal score, int sampleCount, List<Long> unmappedGymIds) {
        UserRatingJpaEntity entity = mock(UserRatingJpaEntity.class);
        given(entity.getRatingScore()).willReturn(score);
        given(entity.getRatingSampleCount()).willReturn(sampleCount);
        given(userRatingJpaRepository.findById(USER_ID)).willReturn(Optional.of(entity));
        if (!unmappedGymIds.isEmpty()) {
            given(entity.getUnmappedGymIds()).willReturn(unmappedGymIds);
        }
    }
}
