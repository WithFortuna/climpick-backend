-- =====================================================================
-- 미디어 CDN 도메인 이전: cdn-old.example.com → cdn.example.com
--
-- MediaUrlResolver 는 현재 public-base-url 과 S3 원본 도메인 두 가지 prefix 만 객체 키로
-- 역파싱한다. MEDIA_PUBLIC_BASE_URL 을 새 도메인으로 바꾸는 배포와 이 마이그레이션이 같이
-- 적용되지 않으면 옛 CDN URL 이 든 행은 키 추출에 실패해 S3 삭제가 어긋난다.
-- 대상 컬럼과 prefix 한정 조건의 근거는 V66 과 동일하다.
-- =====================================================================

UPDATE records
SET url = REPLACE(url, 'https://cdn-old.example.com/', 'https://cdn.example.com/')
WHERE url LIKE 'https://cdn-old.example.com/%';

UPDATE records
SET thumbnail_url = REPLACE(thumbnail_url, 'https://cdn-old.example.com/', 'https://cdn.example.com/')
WHERE thumbnail_url LIKE 'https://cdn-old.example.com/%';

UPDATE users
SET profile_url = REPLACE(profile_url, 'https://cdn-old.example.com/', 'https://cdn.example.com/')
WHERE profile_url LIKE 'https://cdn-old.example.com/%';

UPDATE crews
SET profile_url = REPLACE(profile_url, 'https://cdn-old.example.com/', 'https://cdn.example.com/')
WHERE profile_url LIKE 'https://cdn-old.example.com/%';
