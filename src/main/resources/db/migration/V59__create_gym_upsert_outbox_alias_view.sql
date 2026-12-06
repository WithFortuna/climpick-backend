-- V58 rename 이후에도 옛 이름(gym_upsert_outbox)으로 접근하는 쿼리가 동작하도록 별칭 view 를 남긴다.
-- 단순 SELECT * 단일 테이블 view 라 updatable — 옛 이름으로 INSERT/UPDATE/DELETE 도 원본에 반영된다.
CREATE VIEW gym_upsert_outbox AS
SELECT * FROM gym_upsert_retry_outbox;
