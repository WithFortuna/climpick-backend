-- 암장 테이블 확장 (GYM-001 요구사항)
ALTER TABLE climbing_gyms
    ADD COLUMN name_chosung   VARCHAR(100)  NULL AFTER name,
    ADD COLUMN phone          VARCHAR(20)   NULL AFTER address,
    ADD COLUMN naver_map_url  VARCHAR(2083) NULL AFTER phone,
    ADD COLUMN business_hours JSON          NULL AFTER naver_map_url,
    ADD COLUMN latitude       DECIMAL(9,6)  NULL AFTER business_hours,
    ADD COLUMN longitude      DECIMAL(9,6)  NULL AFTER latitude,
    ADD COLUMN region         VARCHAR(50)   NULL AFTER longitude,
    ADD COLUMN is_active      BOOLEAN       NOT NULL DEFAULT TRUE AFTER region,
    ADD COLUMN source         VARCHAR(50)   NULL AFTER is_active,
    ADD COLUMN last_synced_at TIMESTAMP     NULL AFTER source,
    ADD COLUMN created_at     TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP AFTER last_synced_at,
    ADD COLUMN updated_at     TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP AFTER created_at;

-- 편의시설 테이블 (@ElementCollection 매핑)
CREATE TABLE gym_facilities
(
    gym_id        BIGINT      NOT NULL,
    facility_type VARCHAR(20) NOT NULL,
    PRIMARY KEY (gym_id, facility_type),
    CONSTRAINT fk_gym_facility_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- 인덱스
CREATE INDEX idx_gym_is_active ON climbing_gyms (is_active);
CREATE INDEX idx_gym_name ON climbing_gyms (name);
CREATE INDEX idx_gym_name_chosung ON climbing_gyms (name_chosung);
CREATE INDEX idx_gym_region ON climbing_gyms (region);
CREATE INDEX idx_gym_lat_lng ON climbing_gyms (latitude, longitude);

-- 통합 난이도 시드 데이터 (SYSTEM-006 전제조건)
INSERT INTO standard_difficulties (name, score_value) VALUES
    ('V0', 100), ('V1', 200), ('V2', 300), ('V3', 400), ('V4', 500),
    ('V5', 600), ('V6', 700), ('V7', 800), ('V8', 900), ('V9', 1000), ('V10', 1100);
