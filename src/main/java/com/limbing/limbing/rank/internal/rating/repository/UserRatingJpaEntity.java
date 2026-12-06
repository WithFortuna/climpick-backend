package com.limbing.limbing.rank.internal.rating.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [INTERNAL] 사용자 레이팅(rank_user_ratings). 레이팅·티어·리더보드의 단일 소스다.
 *
 * <p>행은 이 엔티티로 만들지 않는다. 생성과 갱신은 리포지토리의 네이티브 upsert·조건부 UPDATE 가 전담한다 —
 * version 비교가 한 문장 안에서 끝나야 경쟁이 없기 때문이다.
 */
@Entity
@Table(name = "rank_user_ratings", indexes = {
    // 리더보드(RANK-003) 키셋 정렬 rating_score DESC, user_id ASC 와 같은 방향이다.
    @Index(name = "idx_rank_user_ratings_score_user", columnList = "rating_score DESC, user_id")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserRatingJpaEntity {

    @Id
    @Column(name = "user_id")
    private Long userId;

    /** 아직 산출된 적이 없으면 null (USER-003 ⑱ⓐ). */
    @Column(name = "rating_score", precision = 10, scale = 1)
    private BigDecimal ratingScore;

    @Column(name = "rating_sample_count", nullable = false, columnDefinition = "INT NOT NULL DEFAULT 0")
    private int ratingSampleCount;

    /**
     * 레이팅 재계산의 낙관적 동시성 토큰. 모집단이 바뀔 때마다 +1 되고, 재계산 결과는 이 값이
     * 그대로일 때만 반영된다 — 느린 계산이 나중에 도착해 낡은 스냅샷으로 최신 값을 덮어쓰는 것을 막는다.
     */
    @Column(name = "rating_version", nullable = false, columnDefinition = "BIGINT NOT NULL DEFAULT 0")
    private long ratingVersion;

    /** 판정에 쓰지 않는다. 관측·디버깅용. */
    @Column(name = "rating_calculated_at")
    private Instant ratingCalculatedAt;

    /**
     * 통합 난이도 미매핑 기록이 속한 암장 ID. 레이팅 재계산이 같은 행에서 뽑아 함께 저장하므로
     * "미매핑 기록이 있는지"와 목록이 어긋나지 않는다. 없으면 NULL 이고 빈 목록으로 읽는다.
     */
    @Convert(converter = LongListConverter.class)
    @Column(name = "unmapped_gym_ids", columnDefinition = "json")
    private List<Long> unmappedGymIds;
}
