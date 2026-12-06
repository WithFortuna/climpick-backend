-- 문제의 outdated 제보/확정 상태를 표현하는 컬럼.
-- ACTIVE: 정상 노출/재사용 / PENDING_ADMIN_REVIEW: 관리자 검토 대기 / OUTDATED: outdated 확정.
-- 기존 행은 DEFAULT 로 ACTIVE 백필된다.
ALTER TABLE problems
    ADD COLUMN status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE' AFTER attempt_count;
