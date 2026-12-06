-- 세대(version) 축 도입. (GYM-006 연계, RECORD-007 의 SectorHoldChangeLog 전제와 일치)
-- (1) sector_hold_changes: 섹터 단위 홀드 교체(리셋) 이벤트 로그.
--     탈거 확정 캐스케이드가 자동 기록(REPORT_CASCADE)하고 관리자가 수동 등록(ADMIN)한다.
-- (2) problems.generation: 문제가 속한 세팅 회차.
--     업로드 시 climbDate 로 판정한다: generation = count(교체일 < climbDate).
--     같은 분류라도 세대가 다르면 다른 문제(행)다. (개발 단계 리셋 전제 — 기존 중복행 dedupe 없음)
CREATE TABLE sector_hold_changes
(
    sector_hold_change_id BIGINT      NOT NULL AUTO_INCREMENT,
    sector_id             BIGINT      NOT NULL,
    changed_at            DATE        NOT NULL,
    source                VARCHAR(20) NOT NULL,
    created_at            TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (sector_hold_change_id),
    CONSTRAINT uk_sector_hold_change UNIQUE (sector_id, changed_at),
    CONSTRAINT fk_sector_hold_change_sector FOREIGN KEY (sector_id) REFERENCES sectors (sector_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

ALTER TABLE problems
    ADD COLUMN generation INT NOT NULL DEFAULT 0 AFTER gym_hold_color_id,
    ADD CONSTRAINT uk_problem_classification_generation
        UNIQUE (gym_id, sector_id, gym_difficulty_id, gym_hold_color_id, generation);
