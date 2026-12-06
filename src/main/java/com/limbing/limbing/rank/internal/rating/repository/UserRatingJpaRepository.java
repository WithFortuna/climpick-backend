package com.limbing.limbing.rank.internal.rating.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRatingJpaRepository extends JpaRepository<UserRatingJpaEntity, Long> {

    /**
     * 레이팅 모집단이 바뀌었음을 표시한다. 행이 없으면 version 1 로 만든다.
     *
     * <p>읽어오지 않는 것이 핵심이다. 재계산은 커밋 후에 도는 것이 보장되므로 계산 직전에
     * {@link #findRatingVersion} 을 직접 읽으면 자기를 깨운 저장이 이미 포함돼 있다. 덕분에 이 호출이
     * 문장 하나로 끝나 기록 저장 트랜잭션이 잡는 행 락의 보유 시간이 짧아진다.
     */
    @Modifying
    @Query(value = """
            INSERT INTO rank_user_ratings (user_id, rating_sample_count, rating_version)
            VALUES (:userId, 0, 1)
            ON DUPLICATE KEY UPDATE rating_version = rating_version + 1
            """, nativeQuery = true)
    void bumpRatingVersion(@Param("userId") Long userId);

    @Query(value = "SELECT rating_version FROM rank_user_ratings WHERE user_id = :userId", nativeQuery = true)
    Optional<Long> findRatingVersion(@Param("userId") Long userId);

    /**
     * 재계산된 레이팅을 반영한다. upsert 가 아니라 순수 UPDATE 다 — 이벤트 경로는 {@link #bumpRatingVersion}
     * 이 이미 행을 만들었고, 행이 없는 사용자의 stale 갱신은 version 0 으로 읽혀 0 건이 된다.
     *
     * <p>{@code rating_version} 비교가 낙관적 잠금이다. 레이팅은 절대값 대입이라 <b>나중에 도착한 낡은 계산이
     * 최신 값을 덮어쓴다.</b> 계산 시작 시점의 version 을 그대로 들고 와 비교해 그 역전을 막는다.
     *
     * <p>{@code unmappedGymIds} 는 JSON 배열 문자열이며 비어 있으면 NULL 이다 — 엔티티의
     * {@code LongListConverter} 와 같은 표현이라 어느 경로로 써도 읽는 쪽이 같다.
     */
    @Modifying
    @Query(value = """
            UPDATE rank_user_ratings
            SET rating_score         = :score,
                rating_sample_count  = :sampleCount,
                unmapped_gym_ids     = :unmappedGymIds,
                rating_calculated_at = CURRENT_TIMESTAMP(6)
            WHERE user_id = :userId AND rating_version = :version
            """, nativeQuery = true)
    int applyRating(@Param("userId") Long userId,
            @Param("score") BigDecimal score,
            @Param("sampleCount") int sampleCount,
            @Param("unmappedGymIds") String unmappedGymIds,
            @Param("version") long version);

    /**
     * 행이 없을 때만 version 0 으로 만든다. version 을 올리지 않으므로 진행 중인 재계산을 무효로 만들지 않는다.
     * 모집단 변경 없이 재계산만 하는 전체 재계산이, 행이 없어 반영이 0 건으로 사라지지 않게 한다.
     */
    @Modifying
    @Query(value = """
            INSERT INTO rank_user_ratings (user_id, rating_sample_count, rating_version)
            VALUES (:userId, 0, 0)
            ON DUPLICATE KEY UPDATE user_id = user_id
            """, nativeQuery = true)
    void createIfAbsent(@Param("userId") Long userId);

    @Query(value = "SELECT user_id FROM rank_user_ratings", nativeQuery = true)
    List<Long> findAllUserIds();
}
