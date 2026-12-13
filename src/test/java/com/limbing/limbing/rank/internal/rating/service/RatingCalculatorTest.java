package com.limbing.limbing.rank.internal.rating.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willAnswer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.gym.StandardDifficultyApi;
import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.rating.repository.RatingQueryRepository;
import com.limbing.limbing.rank.internal.rating.repository.RatingRecordRow;
import com.limbing.limbing.user.UserApi;

/**
 * 레이팅 공식과 모집단 규칙 (USER-003 ⑱ⓐ, HISTORY-004 D33·D35).
 *
 * <pre>
 *   레이팅 = ( Σ(상위 200개 score_value) + 2000 × (1 − 0.99ⁿ) ) ÷ 20
 * </pre>
 *
 * <p>기댓값은 공식을 코드로 다시 짜지 않고 손으로 계산한 상수를 박는다 — 구현과 같은 식을 쓰면
 * 식이 틀려도 테스트가 통과한다.
 */
@DisplayName("레이팅 계산")
@ExtendWith(MockitoExtension.class)
class RatingCalculatorTest {

    private static final Long USER_ID = 1L;
    private static final LocalDate CLIMB_DATE = LocalDate.of(2026, 6, 1);

    /*
     * 비선형 통합 난이도 점수의 표본. gymDifficultyId 를 그 점수로 그대로 쓴다.
     * DB 를 타지 않는 단위 테스트라 시드(V69)와 값을 맞출 필요는 없다 — 아래 기댓값이
     * 이 상수들로 손계산된 것이므로, 값을 바꾸려면 기댓값도 같이 다시 계산해야 한다.
     */
    private static final int V2 = 165;
    private static final int V3 = 245;
    private static final int V4 = 340;
    private static final int V5 = 450;
    private static final int V6 = 575;

    private static final long GYM_ID = 10L;
    private static final long UNMAPPED_GYM_ID = 20L;
    private static final long UNMAPPED_DIFFICULTY_ID = 9_001L;

    @Mock
    private RatingQueryRepository ratingQueryRepository;

    @Mock
    private StandardDifficultyApi standardDifficultyApi;

    // calculate() 를 호출하지 않는 테스트도 있어 strict-stubbing 미사용 예외를 피한다.
    @Mock(strictness = Mock.Strictness.LENIENT)
    private UserApi userApi;

    @InjectMocks
    private RatingCalculator ratingCalculator;

    private final List<RatingRecordRow> rows = new ArrayList<>();
    private long nextRecordId;

    @BeforeEach
    void setUp() {
        rows.clear();
        nextRecordId = 1L;
        given(userApi.getTimeZone(anyLong())).willReturn(ZoneId.of("Asia/Seoul"));
    }

    @Test
    @DisplayName("입문 - V2 한 개를 완등하면 9.3 이다")
    void shouldReturnBeginnerRating_whenSingleV2Completed() {
        addRecords(V2, 1);

        assertThat(calculate().score()).isEqualByComparingTo("9.3");
    }

    @Test
    @DisplayName("초급 - V2 열 개와 V3 다섯 개를 완등하면 157.7 이다")
    void shouldReturnNoviceRating_whenMixedLowGrades() {
        addRecords(V2, 10);
        addRecords(V3, 5);

        assertThat(calculate().score()).isEqualByComparingTo("157.7");
    }

    @Test
    @DisplayName("중급 - V3·V4·V5 를 오십 개 완등하면 900.7 이다")
    void shouldReturnIntermediateRating_whenFiftyProblemsCompleted() {
        addRecords(V3, 15);
        addRecords(V4, 20);
        addRecords(V5, 15);

        assertThat(calculate().score()).isEqualByComparingTo("900.7");
    }

    @Test
    @DisplayName("상급 - V6 를 이백 개 완등해 창이 포화하면 5836.6 이다")
    void shouldReturnAdvancedRating_whenWindowSaturated() {
        addRecords(V6, 200);

        UserRating rating = calculate();

        assertThat(rating.score()).isEqualByComparingTo("5836.6");
        assertThat(rating.sampleCount()).isEqualTo(200);
    }

    @Test
    @DisplayName("상위 이백 개를 넘으면 본점수는 잘리지만 볼륨 보너스는 완등 수 전체를 본다")
    void shouldCapTopScoreSumButNotVolumeExponent_whenOverMaxSampleSize() {
        addRecords(V4, 250);

        UserRating rating = calculate();

        // 1항은 상위 200개(340×200=68,000)로 잘리고, 2항은 n=250 으로 계산한다.
        // n 을 200 으로 잘랐다면 3486.6 이 나온다 — 그 차이를 구분하는 것이 이 테스트의 목적이다.
        assertThat(rating.score()).isEqualByComparingTo("3491.9");
        assertThat(rating.sampleCount()).isEqualTo(200);
        assertThat(rating.completedRecordCount()).isEqualTo(250);
    }

    @Test
    @DisplayName("기록 한 건이 곧 표본 한 개다 — 같은 문제를 다시 완등해도 각각 센다")
    void shouldCountEachRecord_whenSameProblemCompletedTwice() {
        // 같은 분류 조합의 다른 문제를 구분할 수 없어 문제 단위로 접지 않는다(#203).
        // 표본 행에는 problemId 자체가 없으므로 어느 문제의 기록이든 두 건이면 표본 두 개다.
        rows.add(new RatingRecordRow(nextRecordId++, GYM_ID, (long) V5, CLIMB_DATE));
        rows.add(new RatingRecordRow(nextRecordId++, GYM_ID, (long) V5, CLIMB_DATE.plusDays(1)));

        UserRating rating = calculate();

        assertThat(rating.completedRecordCount()).isEqualTo(2);
        // (450×2 + 2000×(1 − 0.99²)) ÷ 20 = (900 + 39.8) ÷ 20 = 47.0
        // 문제 단위로 접었다면 (450 + 20) ÷ 20 = 23.5 가 나온다.
        assertThat(rating.score()).isEqualByComparingTo("47.0");
    }

    @Test
    @DisplayName("통합 난이도에 매핑되지 않은 기록은 순서를 매길 수 없어 제외한다")
    void shouldExcludeUnmappedDifficulty_whenCalculating() {
        addRecords(V2, 1);
        rows.add(new RatingRecordRow(nextRecordId++, UNMAPPED_GYM_ID, UNMAPPED_DIFFICULTY_ID, CLIMB_DATE));

        UserRating rating = calculate();

        assertThat(rating.completedRecordCount()).isEqualTo(1);
        assertThat(rating.score()).isEqualByComparingTo("9.3");
        assertThat(rating.unmappedGymIds()).containsExactly(UNMAPPED_GYM_ID);
    }

    @Test
    @DisplayName("전부 매핑된 기록이면 미매핑 플래그가 false 다")
    void shouldSetUnmappedFalse_whenAllRecordsMapped() {
        addRecords(V2, 3);

        assertThat(calculate().unmappedGymIds()).isEmpty();
    }

    @Test
    @DisplayName("모집단이 비면 저표본 게이트에 걸려 산출하지 않는다")
    void shouldBeUnavailable_whenNoRows() {
        UserRating rating = calculate();

        assertThat(rating.score()).isNull();
        assertThat(rating.sampleCount()).isZero();
        assertThat(rating.unmappedGymIds()).isEmpty();
    }

    @Test
    @DisplayName("남은 기록이 전부 미매핑이면 저표본 게이트에 걸리지만 미매핑 플래그는 true 다")
    void shouldBeUnavailableWithUnmappedTrue_whenAllRowsUnmapped() {
        rows.add(new RatingRecordRow(nextRecordId++, UNMAPPED_GYM_ID, UNMAPPED_DIFFICULTY_ID, CLIMB_DATE));

        UserRating rating = calculate();

        assertThat(rating.score()).isNull();
        assertThat(rating.unmappedGymIds()).containsExactly(UNMAPPED_GYM_ID);
    }

    @Test
    @DisplayName("이백 번째 자리의 동점자 순서가 뒤바뀌어도 같은 값이 나온다")
    void shouldBeDeterministic_whenTiedAtCutoff() {
        // 상위 199개는 V6 로 확정이고, 남은 한 자리를 V2 열 개가 동점으로 겨룬다.
        // 정렬 키에 climbDate·recordId 가 없으면 조회 순서에 따라 다른 값이 나온다.
        addRecords(V6, 199);
        addRecords(V2, 10);
        stubDependencies();

        UserRating first = ratingCalculator.calculate(USER_ID);
        Collections.reverse(rows);
        UserRating second = ratingCalculator.calculate(USER_ID);

        assertThat(first.score()).isEqualByComparingTo(second.score());
    }

    @Test
    @DisplayName("기준일 레이팅은 그 날로 끝나는 6개월 창의 표본만으로 계산하고 표본이 없으면 null 이다")
    void shouldRateEachWindowEndingOnAsOfDate_whenRatingsAsOfRequested() {
        rows.add(new RatingRecordRow(nextRecordId++, GYM_ID, (long) V5, LocalDate.of(2025, 11, 10)));
        rows.add(new RatingRecordRow(nextRecordId++, GYM_ID, (long) V2, LocalDate.of(2026, 5, 20)));
        rows.add(new RatingRecordRow(nextRecordId++, GYM_ID, (long) V3, LocalDate.of(2026, 6, 1)));
        stubDependencies();

        List<BigDecimal> ratings = ratingCalculator.ratingsAsOf(USER_ID, List.of(
                LocalDate.of(2025, 10, 31),
                LocalDate.of(2026, 4, 30),
                LocalDate.of(2026, 5, 31),
                LocalDate.of(2026, 6, 15)));

        // 2025-10-31 창 [2025-04-30, 2025-10-31]: 표본 없음 → null (기준일 뒤 기록은 보이지 않는다)
        assertThat(ratings.get(0)).isNull();
        // 2026-04-30 창 [2025-10-30, 2026-04-30]: V5 → (450 + 20) ÷ 20 = 23.5
        assertThat(ratings.get(1)).isEqualByComparingTo("23.5");
        // 2026-05-31 창 [2025-11-30, 2026-05-31]: V5 는 창 밖으로 밀려나고 V2 → (165 + 20) ÷ 20 = 9.25 → 9.3
        assertThat(ratings.get(2)).isEqualByComparingTo("9.3");
        // 2026-06-15 창 [2025-12-15, 2026-06-15]: V2·V3 → (410 + 39.8) ÷ 20 = 22.49 → 22.5
        assertThat(ratings.get(3)).isEqualByComparingTo("22.5");
        then(ratingQueryRepository).should().findCompletedWithVideoSince(USER_ID, LocalDate.of(2025, 4, 30));
    }

    private UserRating calculate() {
        stubDependencies();
        return ratingCalculator.calculate(USER_ID);
    }

    /**
     * 난이도 조회는 {@code willAnswer(...).given(...)} 형태로 건다 —
     * {@code given(mock.method())} 형태는 이미 걸린 Answer 를 실제로 한 번 실행해 버려서,
     * 한 테스트가 계산을 두 번 하면 {@code any()} 매처의 null 인자로 Answer 가 돌아 터진다.
     */
    private void stubDependencies() {
        given(ratingQueryRepository.findCompletedWithVideoSince(anyLong(), any(LocalDate.class))).willReturn(rows);
        if (!rows.isEmpty()) {
            willAnswer(invocation -> difficultyMapping(invocation.getArgument(0)))
                    .given(standardDifficultyApi).getStandardDifficulties(any());
        }
    }

    /** {@code gymDifficultyId} 를 그대로 점수로 되돌려준다. 미매핑 id 만 {@link Optional#empty()} 다. */
    private Map<Long, Optional<StandardDifficultyInfo>> difficultyMapping(Collection<Long> gymDifficultyIds) {
        Map<Long, Optional<StandardDifficultyInfo>> mapping = new HashMap<>();
        for (Long id : gymDifficultyIds) {
            mapping.put(id, id == UNMAPPED_DIFFICULTY_ID
                    ? Optional.empty()
                    : Optional.of(new StandardDifficultyInfo(id, "V" + id, id.intValue())));
        }
        return mapping;
    }

    private void addRecords(int scoreValue, int count) {
        for (int i = 0; i < count; i++) {
            rows.add(new RatingRecordRow(nextRecordId++, GYM_ID, (long) scoreValue, CLIMB_DATE));
        }
    }
}
