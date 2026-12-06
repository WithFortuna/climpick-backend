-- 크루 채팅. chat_rooms 는 크루당 1개이며, 첫 메시지 전송 시 지연 생성(lazy)된다.
-- crew_id 는 다른 모듈 참조이므로 FK 없이 식별자만 보관한다 (모듈 경계 규칙).

CREATE TABLE chat_rooms
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    crew_id    BIGINT      NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_chat_rooms_crew_id (crew_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE chat_messages
(
    id         BIGINT        NOT NULL AUTO_INCREMENT,
    room_id    BIGINT        NOT NULL,
    sender_id  BIGINT        NOT NULL,
    content    VARCHAR(1000) NOT NULL,
    created_at DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_chat_messages_room_id_id (room_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
