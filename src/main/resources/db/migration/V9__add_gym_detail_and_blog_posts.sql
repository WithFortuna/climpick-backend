-- 암장 상세 컬럼 보강 + 블로그 후기 테이블 (어드민 생성/벌크 업로드용)

-- 엔티티에는 있었으나 마이그레이션에 누락되어 있던 컬럼(instagram_url, naver_booking_url) 정합성 복구 포함
ALTER TABLE climbing_gyms
    ADD COLUMN kakao_id          VARCHAR(50)   NULL AFTER gym_id,
    ADD COLUMN instagram_url     VARCHAR(2083) NULL AFTER naver_map_url,
    ADD COLUMN naver_booking_url VARCHAR(2083) NULL AFTER instagram_url,
    ADD COLUMN other_links       JSON          NULL AFTER naver_booking_url,
    ADD COLUMN price_items       JSON          NULL AFTER business_hours,
    ADD COLUMN subway            JSON          NULL AFTER price_items,
    ADD CONSTRAINT uk_gym_kakao_id UNIQUE (kakao_id);

-- 블로그 후기 (암장 1 : N, review_id 는 암장 단위 유니크)
CREATE TABLE gym_blog_posts
(
    blog_post_id  BIGINT        NOT NULL AUTO_INCREMENT,
    gym_id        BIGINT        NOT NULL,
    review_id     VARCHAR(50)   NOT NULL,
    title         VARCHAR(255)  NULL,
    origin_url    VARCHAR(2083) NULL,
    author        VARCHAR(100)  NULL,
    contents      TEXT          NULL,
    registered_at TIMESTAMP     NULL,
    photos        JSON          NULL,
    created_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (blog_post_id),
    CONSTRAINT uk_gym_blog_post_gym_review UNIQUE (gym_id, review_id),
    CONSTRAINT fk_gym_blog_post_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id),
    INDEX idx_gym_blog_post_gym_registered (gym_id, registered_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
