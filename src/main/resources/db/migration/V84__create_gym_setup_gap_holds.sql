-- 설정 필요 암장(setup gap) 관리자 보류. 관리자가 "확인했지만 당장은 채울 수 없다"고 표시한 암장은
-- 보류 시각 이후 새 기록이 올라올 때까지 설정 필요 목록·게이지(gym_setup_gap_gyms)·Slack 알림에서 빠진다.
-- 해제 여부는 별도 플래그 없이 held_at 과 records.created_at 비교로 판정하므로 기록 업로드 경로는 손대지 않는다.
-- held_at 은 records.created_at 과 같은 DB 시계로 찍어야 비교가 성립한다(JVM 시각 금지).
CREATE TABLE gym_setup_gap_holds
(
    gym_setup_gap_hold_id BIGINT      NOT NULL AUTO_INCREMENT,
    gym_id                BIGINT      NOT NULL,
    gap_type              VARCHAR(30) NOT NULL,
    held_at               TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    held_by_admin_id      BIGINT      NOT NULL,
    PRIMARY KEY (gym_setup_gap_hold_id),
    CONSTRAINT uk_gym_setup_gap_hold_gym_type UNIQUE (gym_id, gap_type),
    CONSTRAINT fk_gym_setup_gap_hold_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
