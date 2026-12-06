-- 실험 노출 기록. 설계: document/A:B테스트/랭킹_성취알림_재방문_실험.md §2
-- 노출 1건 = 군에 따라 경험이 갈리는 분기점에 사용자가 도달한 순간 1번. control 도 노출로 기록한다.
-- users FK 는 두지 않는다 — experiment 는 user 테이블을 모른다(rank_achievement_snapshots(V108) 와 같다).
-- occurred_at 은 request_logs.occurred_at(V83) 과 같은 DATETIME(6) UTC 벽시계 값이라 재방문 SQL 에서 그대로 비교한다.
CREATE TABLE experiment_exposures
(
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    -- Experiment enum 의 key (예: rank_achievement_notification_v1)
    experiment_key        VARCHAR(64)  NOT NULL,
    user_id               BIGINT       NOT NULL,
    -- Variant enum 이름 (CONTROL / TREATMENT)
    variant               VARCHAR(16)  NOT NULL,
    -- 노출을 만든 사건의 속성. 호출 모듈이 채운다 (예: {"kinds": ["TIER_PROMOTED", "PERSONAL_BEST_UPDATED"]})
    attributes            JSON         NOT NULL,
    -- 노출을 만든 사건의 시각(예: 성취 평가 시각). 기록 시각은 created_at 이다.
    occurred_at           DATETIME(6)  NOT NULL,
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    -- {experiment_key}:{사건 발생 키}. 같은 사건의 재전달은 같은 키라 1행만 남는다.
    dedup_key             VARCHAR(140) NOT NULL,
    -- 선검사를 지나쳐 upsert 까지 간 중복 전달 수. 삽입(1)/중복(2) 판별용이다(컨벤션 10장).
    duplicate_event_count INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_experiment_exposure_dedup (dedup_key),
    INDEX idx_experiment_exposure_key_occurred (experiment_key, occurred_at),  -- 실험 창 안의 첫 노출
    INDEX idx_experiment_exposure_key_user (experiment_key, user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
