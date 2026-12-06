-- 블로그 본문(contents)·사진 목록(photos)의 zstd 압축본 컬럼.
-- 쓰기는 이 두 컬럼으로만 하고(옛 컬럼은 NULL 로 비운다), 읽기는 압축 컬럼이 NULL 이면 옛 컬럼으로 되돌아간다.
-- 그래서 기존 행과 롤링 배포 중 구버전 파드가 그대로 동작한다. 옛 컬럼은 기존 행 백필이 끝난 뒤 별도 마이그레이션으로 지운다.
-- 실 크롤 데이터 기준 행당 1,990B → 1,109B(1.79배), 사진 목록이 바이트의 70% 라 두 컬럼을 각각 압축한다.
ALTER TABLE gym_blog_posts
    ADD COLUMN contents_z MEDIUMBLOB NULL,
    ADD COLUMN photos_z MEDIUMBLOB NULL,
    ALGORITHM = INSTANT;
