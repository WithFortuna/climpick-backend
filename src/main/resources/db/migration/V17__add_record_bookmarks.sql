CREATE TABLE record_bookmarks
(
    bookmark_id BIGINT    NOT NULL AUTO_INCREMENT,
    video_id    BIGINT    NOT NULL,
    user_id     BIGINT    NOT NULL,
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (bookmark_id),
    UNIQUE KEY uk_record_bookmark (video_id, user_id),
    CONSTRAINT fk_bookmark_record FOREIGN KEY (video_id) REFERENCES records (video_id),
    CONSTRAINT fk_bookmark_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
