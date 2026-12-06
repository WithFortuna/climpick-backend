-- outdated 제보 대상을 problem(완전분류+세대 묶음)에서 record(개별 기록)로 옮긴다.
-- 부분분류(problem_id IS NULL) 기록은 어떤 문제에도 귀속되지 않아 기존 problem_reports 로는
-- 탈거 제보 자체가 불가능했다. 제보를 기록 단위로 받아 그 사각지대를 없앤다.
-- (개발 단계 리셋 전제 — problem_reports 데이터 백필 없이 DROP)
DROP TABLE problem_reports;

-- 테이블명에 outdated 를 남긴다: 이 모듈의 reports(V1) 는 이미 '신고(abuse report)' 를 뜻하므로
-- record_reports 로 두면 신고와 혼동된다.
CREATE TABLE record_outdated_reports
(
    record_outdated_report_id BIGINT    NOT NULL AUTO_INCREMENT,
    record_id                 BIGINT    NOT NULL,
    user_id                   BIGINT    NOT NULL,
    created_at                TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (record_outdated_report_id),
    CONSTRAINT uk_record_outdated_report_user_record UNIQUE (user_id, record_id),
    CONSTRAINT fk_record_outdated_report_record FOREIGN KEY (record_id) REFERENCES records (video_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- outdated 는 RecordStatus(영상 후처리 파이프라인)·deleted_at(soft delete) 과 직교하는 별도 축이다.
-- 전파 리스너가 problem_id 로 대상 기록을 찾아 벌크 갱신하고, 제보 집계도 problem_id 로 조인하므로 인덱스를 둔다.
ALTER TABLE records
    ADD COLUMN outdated BOOLEAN NOT NULL DEFAULT FALSE,
    ADD INDEX idx_record_problem_outdated (problem_id, outdated);
