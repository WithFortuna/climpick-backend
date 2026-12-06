-- 관리자가 체계를 직접 교체한 암장 표시. 교체로 심긴 확정 항목은 디폴트 체계와 똑같이 report_id 가 없어
-- 항목만으로는 구분되지 않으므로 암장에 남긴다. 상세의 *SchemeVerified 는 "확정 제보 존재 OR 이 값" 이다.
-- 크롤러 upsert(JPA updateFrom·벌크 JDBC)는 컬럼을 명시해 쓰므로 이 값을 덮어쓰지 않는다.
ALTER TABLE climbing_gyms
    ADD COLUMN difficulty_scheme_admin_verified BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN hold_scheme_admin_verified       BOOLEAN NOT NULL DEFAULT FALSE;
