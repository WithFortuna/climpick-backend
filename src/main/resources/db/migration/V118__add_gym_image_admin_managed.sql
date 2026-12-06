-- 관리자가 썸네일 API 로 직접 올린 암장 이미지 표시. 크롤 업서트(JPA updateFrom·벌크 JDBC)는
-- 이 값이 참이면 gym_image_url 을 크롤 사진으로 되돌리지 않는다.
ALTER TABLE climbing_gyms
    ADD COLUMN gym_image_admin_managed BOOLEAN NOT NULL DEFAULT FALSE;
