-- =========================================================
-- analytics 모듈 수출 체크포인트 (소스별 커서)
-- analytics 는 도메인 테이블을 읽기 전용 SQL 로 폴링해 Amplitude 로 KPI 이벤트를
-- 보내는 스키마 레벨 소비자(mini-CDC)로, 이 테이블이 모듈이 쓰기하는 유일한 테이블이다.
-- source_name 은 이벤트가 아니라 폴링 쿼리(소스) 단위 키다 — reaction_added 처럼
-- 이벤트 1개가 서로 다른 id 공간의 테이블 2개에서 나올 수 있어 소스 단위로 커서를 둔다.
-- last_id 는 AUTO_INCREMENT PK 커서, last_ts 는 account_deleted 처럼 UPDATE-사실을
-- 시각으로 추적하는 소스의 커서(동시각 타이브레이크는 last_id 재사용). 행이 없으면
-- 커서 0(EPOCH)으로 간주해 과거 전체 이력을 백필한다. MySQL TIMESTAMP 하한(1970-01-01
-- 00:00:01) 때문에 초기 커서는 NULL 로 보관한다.
-- 엔티티: AnalyticsExportCheckpointJpaEntity (updated_at 은 엔티티가 @PrePersist/@PreUpdate 로
-- 스탬프하고, DDL 기본값은 테스트 시드 같은 raw SQL INSERT 를 위해 남긴다 — outbox 계열과 동일).
-- =========================================================
CREATE TABLE analytics_export_checkpoints
(
    source_name VARCHAR(50)  NOT NULL,
    last_id     BIGINT       NOT NULL DEFAULT 0,
    last_ts     TIMESTAMP(6) NULL,
    updated_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (source_name)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
