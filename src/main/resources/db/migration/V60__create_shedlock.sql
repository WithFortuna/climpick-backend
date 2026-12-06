-- ShedLock 분산 락 테이블. event_publication(V33)처럼 프레임워크(shedlock-provider-jdbc-template)가
-- 직접 관리하므로 대응하는 JPA Entity 를 두지 않는다. DDL 은 ShedLock 공식 MySQL 스키마를 따른다.
CREATE TABLE IF NOT EXISTS shedlock
(
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMP(3) NOT NULL,
    locked_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    locked_by  VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);
