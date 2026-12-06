package com.limbing.limbing.rank.internal.rating.repository;

import java.time.LocalDate;
import java.util.List;

import com.limbing.limbing.rank.internal.rating.RatingRecordRow;

/**
 * [INTERNAL] 레이팅 모집단 조회. {@code records} 만 만진다.
 *
 * <p>[모듈 경계] {@code gym_difficulties}·{@code standard_difficulties}·{@code problems} 를 조인하지 않는다.
 * 통합 난이도 환산은 서비스가 gym 모듈 public API 로 해결한다 ({@code StatisticsQueryRepository} 와 같은 원칙).
 * 그래서 상위 200 개 선별을 {@code ROW_NUMBER() OVER (PARTITION BY user_id)} 한 방 쿼리로 낼 수 없고,
 * stale 갱신 배치도 사용자별 루프가 된다.
 *
 * <p>모집단은 통계와 <b>다르다</b> — 레이팅만 {@code url IS NOT NULL} 과 {@code climb_result = SUCCESS} 를
 * 요구한다. 남에게 공개되는 지표라 검증 가능한 것만 센다(USER-003 ⑱ⓐ).
 */
public interface RatingQueryRepository {

    /** {@code climb_date} 가 {@code from} 이후인 영상 있는 완등. 통합 난이도 미매핑은 서비스가 걸러낸다. */
    List<RatingRecordRow> findCompletedWithVideoSince(Long userId, LocalDate from);

    /**
     * 레이팅이 stale 해진 사용자 — 창 밖으로 밀려난 기록을 가진 사람들.
     *
     * <p>배치가 하루 걸러도 복구되도록 경계 하루가 아니라 구간으로 훑는다. 재계산은 멱등이라
     * 중복이 무해하다.
     */
    List<Long> findUserIdsWithRecordsBetween(LocalDate from, LocalDate to);

    /**
     * 해당 짐 난이도로 {@code from} 이후 등반한 레이팅 모집단 소유자 — 표준 난이도 맵핑이 바뀌면
     * 이들의 표본 점수가 함께 바뀐다. 창 밖 기록은 레이팅에 영향이 없어 {@code from} 으로 자른다.
     */
    List<Long> findUserIdsByGymDifficultySince(Long gymDifficultyId, LocalDate from);
}
