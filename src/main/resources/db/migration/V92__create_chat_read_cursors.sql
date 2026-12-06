-- 크루 채팅 읽음 위치. 사용자·방마다 마지막으로 읽은 메시지 id 하나만 보관하며 전진 갱신만 허용한다.
-- room_id·user_id 는 FK 없이 식별자만 보관한다 (모듈 경계 규칙).

CREATE TABLE chat_read_cursors
(
    id                   BIGINT NOT NULL AUTO_INCREMENT,
    room_id              BIGINT NOT NULL,
    user_id              BIGINT NOT NULL,
    last_read_message_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_chat_read_cursors_room_id_user_id (room_id, user_id),
    INDEX idx_chat_read_cursors_user_id (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
