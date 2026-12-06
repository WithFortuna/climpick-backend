-- V1 의 notifications, user_devices 는 V1 이후 미사용, 데이터 없음.
-- 어떤 마이그레이션·Java 코드도 참조하지 않고 컬럼 구성이 알림 요구와 맞지 않아 DROP 후 재생성한다.
DROP TABLE IF EXISTS notifications;
DROP TABLE IF EXISTS user_devices;

CREATE TABLE notifications (
  notification_id   BIGINT       NOT NULL AUTO_INCREMENT,
  recipient_user_id BIGINT       NOT NULL,
  actor_user_id     BIGINT       NULL,          -- 행위자. 퍼지 시 NULL 로 익명화
  type              VARCHAR(40)  NOT NULL,      -- NotificationType enum 이름
  record_id         BIGINT       NULL,
  comment_id        BIGINT       NULL,
  crew_id           BIGINT       NULL,
  dedup_key         VARCHAR(120) NOT NULL,
  is_read           BOOLEAN      NOT NULL DEFAULT FALSE,
  created_at        TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (notification_id),
  UNIQUE KEY uk_notification_dedup (dedup_key),
  INDEX idx_notification_recipient_id (recipient_user_id, notification_id),   -- 커서 목록
  INDEX idx_notification_recipient_unread (recipient_user_id, is_read),       -- 미읽음 수
  CONSTRAINT fk_notification_recipient FOREIGN KEY (recipient_user_id) REFERENCES users (user_id)
);

-- 행이 없으면 전부 ON. 사용자가 처음 설정을 바꿀 때 생성한다.
CREATE TABLE notification_settings (
  user_id          BIGINT       NOT NULL,
  push_enabled     BOOLEAN      NOT NULL DEFAULT TRUE,   -- 푸시 마스터 스위치 (인앱 알림함에는 영향 없음)
  like_enabled     BOOLEAN      NOT NULL DEFAULT TRUE,   -- 카테고리 스위치: OFF 면 알림 자체를 생성하지 않음
  comment_enabled  BOOLEAN      NOT NULL DEFAULT TRUE,
  follow_enabled   BOOLEAN      NOT NULL DEFAULT TRUE,
  crew_enabled     BOOLEAN      NOT NULL DEFAULT TRUE,
  updated_at       TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (user_id),
  CONSTRAINT fk_notification_settings_user FOREIGN KEY (user_id) REFERENCES users (user_id)
);

CREATE TABLE user_devices (
  device_id    BIGINT       NOT NULL AUTO_INCREMENT,
  user_id      BIGINT       NOT NULL,
  push_token   VARCHAR(255) NOT NULL,
  platform     VARCHAR(20)  NOT NULL,           -- ANDROID / IOS
  is_active    BOOLEAN      NOT NULL DEFAULT TRUE,
  last_seen_at TIMESTAMP(6) NOT NULL,
  created_at   TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at   TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (device_id),
  UNIQUE KEY uk_user_device_token (push_token),  -- 토큰은 기기 단위. 다른 유저 로그인 시 소유자 이전
  INDEX idx_user_device_user_active (user_id, is_active),
  CONSTRAINT fk_user_device_user FOREIGN KEY (user_id) REFERENCES users (user_id)
);
