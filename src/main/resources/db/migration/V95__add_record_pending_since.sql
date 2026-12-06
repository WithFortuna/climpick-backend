-- 기록이 PENDING 에 들어온 시각. 영상 교체로 PENDING 에 되돌아온 기록은 created_at 이 오래돼
-- 장기 PENDING 판정에 쓸 수 없으므로 진입 시각을 따로 남긴다. PENDING 을 거치지 않은 기록(영상 없는 기록)은 NULL.
ALTER TABLE records
    ADD COLUMN pending_since TIMESTAMP NULL AFTER status;

-- 기존 PENDING 행은 진입 시각을 알 수 없어 마지막 갱신 시각으로 근사한다. created_at 을 쓰면 배포 시점에
-- 영상을 교체해 올리던 오래된 기록이 곧바로 장기 PENDING 으로 판정된다. PENDING 은 피드에 노출되지 않아
-- 조회수 등으로 updated_at 이 바뀌지 않으므로 생성 또는 교체 시각에 가깝다.
UPDATE records SET pending_since = updated_at WHERE status = 'PENDING';

-- 장기 PENDING 정리 배치 전용.
CREATE INDEX idx_record_status_pending_since ON records (status, pending_since);
