-- ===== 난이도 표준(Standard Difficulty) =====
CREATE TABLE standard_difficulties
(
    standard_difficulty_id BIGINT      NOT NULL AUTO_INCREMENT,
    name                   VARCHAR(20) NOT NULL,
    score_value            INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (standard_difficulty_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ===== 사용자(User) =====
CREATE TABLE users
(
    user_id        BIGINT       NOT NULL AUTO_INCREMENT,
    nickname       VARCHAR(20),
    profile_url    VARCHAR(250),
    bio            VARCHAR(200),
    status         VARCHAR(20),
    deleted_at     TIMESTAMP    NULL,
    role           VARCHAR(20),
    account_status VARCHAR(20),
    is_onboarded   BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE user_stats
(
    id                   BIGINT  NOT NULL AUTO_INCREMENT,
    user_id              BIGINT  NOT NULL,
    highest_difficulty   BIGINT  NOT NULL,
    post_count           INT     NOT NULL DEFAULT 0,
    follower_count       INT     NOT NULL DEFAULT 0,
    following_count      INT     NOT NULL DEFAULT 0,
    completed_count      INT     NOT NULL DEFAULT 0,
    total_climbing_day   INT     NOT NULL DEFAULT 0,
    weekly_streak_count  INT     NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_stats_user_id (user_id),
    CONSTRAINT fk_user_stats_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_user_stats_standard_difficulties FOREIGN KEY (highest_difficulty) REFERENCES standard_difficulties (standard_difficulty_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE user_authentications
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    user_id         BIGINT       NOT NULL,
    social_provider VARCHAR(20)  NOT NULL,
    social_user_id  VARCHAR(255) NOT NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_user_auth_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE user_devices
(
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    user_id      BIGINT       NOT NULL,
    device_token VARCHAR(255),
    os_type      VARCHAR(50),
    device_model VARCHAR(50),
    is_active    BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_user_device_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE follows
(
    follow_id    BIGINT    NOT NULL AUTO_INCREMENT,
    follower_id  BIGINT    NOT NULL,
    following_id  BIGINT    NOT NULL,
    created_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (follow_id),
    UNIQUE KEY uk_follow (follower_id, following_id),
    CONSTRAINT fk_follow_follower FOREIGN KEY (follower_id) REFERENCES users (user_id),
    CONSTRAINT fk_follow_following FOREIGN KEY (following_id ) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE user_blocks
(
    block_id   BIGINT    NOT NULL AUTO_INCREMENT,
    blocker_id BIGINT    NOT NULL,
    blocked_id BIGINT    NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (block_id),
    UNIQUE KEY uk_block (blocker_id, blocked_id),
    CONSTRAINT fk_block_blocker FOREIGN KEY (blocker_id) REFERENCES users (user_id),
    CONSTRAINT fk_block_blocked FOREIGN KEY (blocked_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ===== 뱃지(Badge) =====
CREATE TABLE badges
(
    badge_id   BIGINT      NOT NULL AUTO_INCREMENT,
    badge_name VARCHAR(50) NOT NULL,
    PRIMARY KEY (badge_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE user_badges
(
    user_badge_id BIGINT    NOT NULL AUTO_INCREMENT,
    user_id       BIGINT    NOT NULL,
    badge_id      BIGINT    NOT NULL,
    is_equipped   BOOLEAN   NOT NULL DEFAULT FALSE,
    acquired_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_badge_id),
    CONSTRAINT fk_user_badge_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_user_badge_badge FOREIGN KEY (badge_id) REFERENCES badges (badge_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ===== 크루(Crew) =====
CREATE TABLE crews
(
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(50)  NOT NULL,
    bio         VARCHAR(150),
    profile_url VARCHAR(2083),
    leader_id   BIGINT       NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_crew_leader FOREIGN KEY (leader_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE crew_members
(
    id          BIGINT    NOT NULL AUTO_INCREMENT,
    crew_id     BIGINT    NOT NULL,
    user_id     BIGINT    NOT NULL,
    status      VARCHAR(20),
    approved_at TIMESTAMP NULL,
    joined_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_crew_member (crew_id, user_id),
    CONSTRAINT fk_crew_member_crew FOREIGN KEY (crew_id) REFERENCES crews (id),
    CONSTRAINT fk_crew_member_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE crew_videos
(
    crew_video_id BIGINT    NOT NULL AUTO_INCREMENT,
    crew_id       BIGINT    NOT NULL,
    user_id       BIGINT    NOT NULL,
    video_url     VARCHAR(2083),
    content       TEXT,
    created_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (crew_video_id),
    CONSTRAINT fk_crew_video_crew FOREIGN KEY (crew_id) REFERENCES crews (id),
    CONSTRAINT fk_crew_video_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE crew_chat_messages
(
    crew_chat_id BIGINT        NOT NULL AUTO_INCREMENT,
    crew_id      BIGINT        NOT NULL,
    user_id      BIGINT        NOT NULL,
    content      VARCHAR(1000) NOT NULL,
    created_at   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (crew_chat_id),
    CONSTRAINT fk_crew_chat_crew FOREIGN KEY (crew_id) REFERENCES crews (id),
    CONSTRAINT fk_crew_chat_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ===== 암장(Climbing Gym) =====
CREATE TABLE climbing_gyms
(
    gym_id         BIGINT       NOT NULL AUTO_INCREMENT,
    name           VARCHAR(100) NOT NULL,
    gym_image_url  VARCHAR(2083),
    total_problems INT          NOT NULL DEFAULT 0,
    address        VARCHAR(100),
    PRIMARY KEY (gym_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE sectors
(
    sector_id      BIGINT      NOT NULL AUTO_INCREMENT,
    gym_id         BIGINT      NOT NULL,
    name           VARCHAR(50) NOT NULL,
    total_problems INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (sector_id),
    CONSTRAINT fk_sector_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE gym_difficulties
(
    gym_difficulty_id      BIGINT      NOT NULL AUTO_INCREMENT,
    gym_id                 BIGINT      NOT NULL,
    standard_difficulty_id BIGINT,
    name                   VARCHAR(50) NOT NULL,
    sort_order             INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (gym_difficulty_id),
    CONSTRAINT fk_gym_diff_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id),
    CONSTRAINT fk_gym_diff_standard FOREIGN KEY (standard_difficulty_id) REFERENCES standard_difficulties (standard_difficulty_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE problems
(
    problem_id        BIGINT    NOT NULL AUTO_INCREMENT,
    sector_id         BIGINT    NOT NULL,
    gym_difficulty_id BIGINT    NOT NULL,
    attempt_count      INT       NOT NULL DEFAULT 0,
    long_url          VARCHAR(2083),
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at        TIMESTAMP NULL,
    PRIMARY KEY (problem_id),
    CONSTRAINT fk_problem_sector FOREIGN KEY (sector_id) REFERENCES sectors (sector_id),
    CONSTRAINT fk_problem_difficulty FOREIGN KEY (gym_difficulty_id) REFERENCES gym_difficulties (gym_difficulty_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ===== 기록/영상(Record) =====
CREATE TABLE records
(
    video_id       BIGINT    NOT NULL AUTO_INCREMENT,
    user_id        BIGINT    NOT NULL,
    problem_id     BIGINT    NOT NULL,
    url            VARCHAR(2083),
    thumbnail_url  VARCHAR(2083),
    content        VARCHAR(500),
    status         VARCHAR(20),
    is_answer_key  BOOLEAN   NOT NULL DEFAULT FALSE,
    views          INT       NOT NULL DEFAULT 0,
    created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    ai_score       INT,
    PRIMARY KEY (video_id),
    CONSTRAINT fk_record_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_record_problem FOREIGN KEY (problem_id) REFERENCES problems (problem_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE ai_feedbacks
(
    video_id BIGINT NOT NULL,
    PRIMARY KEY (video_id),
    CONSTRAINT fk_ai_feedback_record FOREIGN KEY (video_id) REFERENCES records (video_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE comments
(
    comment_id BIGINT        NOT NULL AUTO_INCREMENT,
    video_id   BIGINT        NOT NULL,
    user_id    BIGINT        NOT NULL,
    content    VARCHAR(1000) NOT NULL,
    is_deleted BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (comment_id),
    CONSTRAINT fk_comment_record FOREIGN KEY (video_id) REFERENCES records (video_id),
    CONSTRAINT fk_comment_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE record_likes
(
    like_id    BIGINT    NOT NULL AUTO_INCREMENT,
    video_id   BIGINT    NOT NULL,
    user_id    BIGINT    NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (like_id),
    UNIQUE KEY uk_record_like (video_id, user_id),
    CONSTRAINT fk_like_record FOREIGN KEY (video_id) REFERENCES records (video_id),
    CONSTRAINT fk_like_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ===== 알림(Notification) =====
CREATE TABLE notifications
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    user_id    BIGINT       NOT NULL,
    title      VARCHAR(100) NOT NULL,
    body       TEXT,
    type       VARCHAR(50),
    is_read    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ===== 신고/모더레이션(Report & Moderation) =====
CREATE TABLE reports
(
    report_id       BIGINT      NOT NULL AUTO_INCREMENT,
    reporter_id     BIGINT      NOT NULL,
    target_type     VARCHAR(255),
    target_id       BIGINT,
    reason_category VARCHAR(50),
    content         VARCHAR(500),
    status          VARCHAR(20),
    created_at      TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (report_id),
    CONSTRAINT fk_report_reporter FOREIGN KEY (reporter_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE moderation_logs
(
    moderation_log_id BIGINT    NOT NULL AUTO_INCREMENT,
    report_id         BIGINT    NOT NULL,
    reviewed_by       BIGINT    NOT NULL,
    target_type       VARCHAR(255),
    target_id         BIGINT,
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (moderation_log_id),
    CONSTRAINT fk_modlog_report FOREIGN KEY (report_id) REFERENCES reports (report_id),
    CONSTRAINT fk_modlog_reviewer FOREIGN KEY (reviewed_by) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE moderation_appeals
(
    moderation_appeal_id BIGINT    NOT NULL AUTO_INCREMENT,
    moderation_log_id    BIGINT    NOT NULL,
    user_id              BIGINT    NOT NULL,
    reason               TEXT,
    status               VARCHAR(20),
    created_at           TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (moderation_appeal_id),
    CONSTRAINT fk_appeal_modlog FOREIGN KEY (moderation_log_id) REFERENCES moderation_logs (moderation_log_id),
    CONSTRAINT fk_appeal_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ===== 정답지 지정 로그 =====
CREATE TABLE answer_key_assignment_log
(
    id          BIGINT NOT NULL AUTO_INCREMENT,
    actor_id    BIGINT NOT NULL,
    video_id    BIGINT NOT NULL,
    description VARCHAR(255),
    PRIMARY KEY (id),
    CONSTRAINT fk_answer_log_actor FOREIGN KEY (actor_id) REFERENCES users (user_id),
    CONSTRAINT fk_answer_log_record FOREIGN KEY (video_id) REFERENCES records (video_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
