ALTER TABLE reports
    MODIFY target_type VARCHAR(20) NOT NULL,
    MODIFY target_id BIGINT NOT NULL,
    MODIFY reason_category VARCHAR(50) NOT NULL,
    MODIFY content VARCHAR(300) NULL,
    MODIFY status VARCHAR(20) NOT NULL,
    ADD UNIQUE KEY uk_report_reporter_target (reporter_id, target_type, target_id);
