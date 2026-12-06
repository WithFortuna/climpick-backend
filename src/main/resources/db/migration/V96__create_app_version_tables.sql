-- 앱 버전 정책. 플랫폼마다 한 행이며 애플리케이션은 수정만 한다.
-- 시드 값 0.0.0 은 "제한 없음"이라 배포 직후 어떤 앱도 업데이트 안내를 받지 않는다.
-- 버전은 major.minor.patch(앞자리 0 없음)로만 저장해 문자열 비교가 곧 동등 비교다.

CREATE TABLE app_version_policies
(
    id                        BIGINT       NOT NULL AUTO_INCREMENT,
    platform                  VARCHAR(10)  NOT NULL,
    minimum_supported_version VARCHAR(32)  NOT NULL,
    recommended_version       VARCHAR(32)  NOT NULL,
    store_url                 VARCHAR(500) NULL,
    created_at                TIMESTAMP(6) NOT NULL,
    updated_at                TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_app_version_policies_platform (platform)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

INSERT INTO app_version_policies (platform, minimum_supported_version, recommended_version, store_url, created_at, updated_at)
VALUES ('IOS', '0.0.0', '0.0.0', NULL, NOW(6), NOW(6)),
       ('ANDROID', '0.0.0', '0.0.0', NULL, NOW(6), NOW(6));

-- 최소 지원 버전 이상이어도 강제 업데이트 대상인 특정 버전.
CREATE TABLE blocked_app_versions
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    platform   VARCHAR(10)  NOT NULL,
    version    VARCHAR(32)  NOT NULL,
    reason     VARCHAR(255) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_blocked_app_versions_platform_version (platform, version)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- 서버 전체 점검 공지. 전역 한 행(id = 1)이며 서버는 점검 중에도 다른 API 를 막지 않는다.
CREATE TABLE app_maintenance
(
    id              BIGINT       NOT NULL,
    enabled         BOOLEAN      NOT NULL,
    message         VARCHAR(500) NULL,
    expected_end_at TIMESTAMP(6) NULL,
    created_at      TIMESTAMP(6) NOT NULL,
    updated_at      TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

INSERT INTO app_maintenance (id, enabled, message, expected_end_at, created_at, updated_at)
VALUES (1, FALSE, NULL, NULL, NOW(6), NOW(6));
