-- 프로필 상세: 인스타그램 URL·키·리치·성별. 전부 선택 입력이라 NULL 허용이다.
ALTER TABLE users
    ADD COLUMN instagram_url VARCHAR(250) NULL,
    ADD COLUMN height_cm     INT          NULL,
    ADD COLUMN reach_cm      INT          NULL,
    ADD COLUMN gender        VARCHAR(20)  NULL;
