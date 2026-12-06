-- 레코드 소프트 삭제 컬럼.
-- 영상 교체 시 '이미 삭제된 레코드' 판별과, 기록 삭제 API 의 소프트 삭제에 함께 사용한다.
-- NULL 이면 활성, 값이 있으면 해당 시각에 삭제된 것으로 본다.
ALTER TABLE records
    ADD COLUMN deleted_at TIMESTAMP NULL AFTER views;

-- 영상 교체/삭제 시 더 이상 노출하지 않는 기존 S3 리소스를 남겨 두는 '삭제 대상 테이블'.
-- 레코드에서는 즉시 링크를 끊어(소프트 삭제) 화면에서 제외하고, 실제 스토리지 물리 삭제는
-- 배치가 purge_after(교체 시점 + 30일) 경과분을 골라 수행한다.
CREATE TABLE record_video_deletions
(
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    record_id            BIGINT        NOT NULL,
    video_object_key     VARCHAR(2083) NOT NULL,
    thumbnail_object_key VARCHAR(2083),
    status               VARCHAR(20)   NOT NULL DEFAULT 'PENDING',  -- PENDING(물리 삭제 대기) / PURGED(삭제 완료)
    purge_after          TIMESTAMP     NOT NULL,                    -- 이 시각 이후 배치가 물리 삭제
    purged_at            TIMESTAMP     NULL,
    created_at           TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_video_deletion_batch (status, purge_after),
    CONSTRAINT fk_video_deletion_record FOREIGN KEY (record_id) REFERENCES records (video_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
