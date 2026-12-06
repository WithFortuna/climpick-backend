-- RANK-008 성취 알림. 카테고리 스위치 기본 ON — 기존 행도 DEFAULT 로 ON 이 되고, 행이 없는 사용자는 코드 기본값(ON)을 쓴다.
ALTER TABLE notification_settings
    ADD COLUMN achievement_enabled BOOLEAN NOT NULL DEFAULT TRUE AFTER crew_enabled;

-- 성취 알림의 딥링크 식별자(티어·구간·암장·보드·기간·난이도 등). 유형마다 필드가 달라 문자열 맵 JSON 으로 둔다.
-- 기존 유형은 NULL.
ALTER TABLE notifications
    ADD COLUMN payload JSON NULL AFTER crew_id;
