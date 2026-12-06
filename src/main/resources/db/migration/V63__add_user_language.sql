-- 표시 언어(BCP-47 태그, 예: ko, en-US). UGC 번역의 타겟 언어.
-- NULL 은 미설정 — 노출 시점에 요청 언어(Accept-Language)로 폴백한다.
-- 길이 35는 RFC 5646 이 권고하는 최소 수용 길이다.
ALTER TABLE users
    ADD COLUMN language VARCHAR(35) NULL;
