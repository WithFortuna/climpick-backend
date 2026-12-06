-- 화제의 클라이머 알림 설정(PR8). 끝에 붙는 DEFAULT 컬럼이라 INSTANT DDL 이고,
-- Blue-Green 겹침 중 구버전의 INSERT 는 DEFAULT TRUE 로 채워진다.
-- 마이그레이션 하나에 ALTER 하나만 두는 이유는 V112 참고. MDL 대기 제한·세션 값 복원도 V112 와 같다.
SET SESSION lock_wait_timeout = 5;
ALTER TABLE notification_settings ADD COLUMN contest_enabled BOOLEAN NOT NULL DEFAULT TRUE;
SET SESSION lock_wait_timeout = DEFAULT;
