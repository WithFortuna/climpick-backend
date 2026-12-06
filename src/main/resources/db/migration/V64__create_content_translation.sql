-- UGC 번역 캐시. 원문(records.content, comments.content 등)은 그대로 두고, 언어별 번역본만 여기 적재한다.
-- (content_type, content_id, target_lang) 당 한 건이며, 원문 수정은 content_hash 불일치로 감지해 재번역한다.
-- 이 테이블 전체가 재생성 가능한 파생 캐시라, 신선도 판정을 content_hash 로 처리하고 타임스탬프는 두지 않는다.
CREATE TABLE content_translation
(
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    content_type VARCHAR(20)  NOT NULL,
    content_id   BIGINT       NOT NULL,
    target_lang  VARCHAR(35)  NOT NULL,
    content_hash CHAR(64)     NOT NULL,
    translated   TEXT         NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_content_translation UNIQUE (content_type, content_id, target_lang)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
