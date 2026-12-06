-- 실패 건 재시도 전용 outbox 임을 이름에 드러낸다 (GymUpsertRetryMessage/Listener 와 어휘 통일)
RENAME TABLE gym_upsert_outbox TO gym_upsert_retry_outbox;

ALTER TABLE gym_upsert_retry_outbox
    RENAME INDEX idx_gym_upsert_outbox_status_updated_at TO idx_gym_upsert_retry_outbox_status_updated_at;
