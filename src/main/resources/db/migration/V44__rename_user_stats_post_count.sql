-- =====================================================================
-- user_stats.post_count → record_count
--
-- 이 서비스가 다루는 콘텐츠는 '게시글(post)'이 아니라 '기록(record)'이다.
-- V1 에서 붙은 post_count 는 도메인 용어와 어긋나 있었고, 지금까지 읽고 쓰는 코드가
-- 없어 드러나지 않았다. user_stats 를 실제로 쓰기 시작한 김에 이름을 맞춘다.
-- =====================================================================
ALTER TABLE user_stats
    CHANGE COLUMN post_count record_count INT NOT NULL DEFAULT 0;
