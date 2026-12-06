-- CDN(cdn-old.example.com) 전환 이전에 저장된 S3 직결 URL 을 CDN URL 로 치환한다.
-- 역파싱(MediaUrlResolver)이 양쪽 도메인을 인식하므로 기능 문제는 없으나,
-- 치환하지 않으면 기존 콘텐츠가 계속 CDN 을 우회한다.
-- prefix 조건으로 한정하는 이유: records.url 은 PENDING 상태에서 원시 object key 를,
-- users.profile_url 은 소셜 로그인의 외부 프로필 URL 을,
-- crews.profile_url 은 클라이언트가 넘긴 임의 문자열을 담을 수 있다.

UPDATE records
SET url = REPLACE(url, 'https://example-legacy-bucket.s3.ap-northeast-2.amazonaws.com/', 'https://cdn-old.example.com/')
WHERE url LIKE 'https://example-legacy-bucket.s3.ap-northeast-2.amazonaws.com/%';

UPDATE records
SET thumbnail_url = REPLACE(thumbnail_url, 'https://example-legacy-bucket.s3.ap-northeast-2.amazonaws.com/', 'https://cdn-old.example.com/')
WHERE thumbnail_url LIKE 'https://example-legacy-bucket.s3.ap-northeast-2.amazonaws.com/%';

UPDATE users
SET profile_url = REPLACE(profile_url, 'https://example-legacy-bucket.s3.ap-northeast-2.amazonaws.com/', 'https://cdn-old.example.com/')
WHERE profile_url LIKE 'https://example-legacy-bucket.s3.ap-northeast-2.amazonaws.com/%';

UPDATE crews
SET profile_url = REPLACE(profile_url, 'https://example-legacy-bucket.s3.ap-northeast-2.amazonaws.com/', 'https://cdn-old.example.com/')
WHERE profile_url LIKE 'https://example-legacy-bucket.s3.ap-northeast-2.amazonaws.com/%';

-- 치환하지 않는 대상: crew_climb_checkins.image_url(object key 저장, 응답 시 URL 조립),
-- record_video_deletions.video_object_key/thumbnail_object_key(object key),
-- climbing_gyms.gym_image_url·problems.img_url 등 외부 출처 URL.
