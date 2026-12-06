-- 채팅 시각 컬럼만 DATETIME(6) 이었다. 나머지 119 개 컬럼은 전부 TIMESTAMP 다.
--
-- [왜 바꾸나] 시각 필드를 Instant 로 옮기면서 타입을 맞춘다. DATETIME 은 타임존이 없는
-- 벽시계 값이라 드라이버가 세션 타임존으로 해석하는데, TIMESTAMP 는 UTC 로 저장하고
-- 읽을 때 변환하므로 Instant 와 의미가 일치한다.
--
-- [기존 행] MySQL 은 DATETIME → TIMESTAMP 변환 시 기존 값을 세션 타임존의 벽시계로
-- 해석해 UTC 로 환산한다. 그 행들을 쓴 시점의 JVM 타임존과 마이그레이션 실행 시점의
-- 세션 타임존이 다르면 그만큼 어긋난다. 채팅 이력 표시 시각이 밀릴 수 있음을 감수하고
-- 진행하기로 했다(2026-08-05 결정) — 이후 시각 체계를 하나로 맞추는 편이 낫다는 판단이다.
ALTER TABLE chat_rooms
    MODIFY COLUMN created_at TIMESTAMP(6) NOT NULL,
    MODIFY COLUMN deactivated_at TIMESTAMP(6) NULL;

ALTER TABLE chat_messages
    MODIFY COLUMN created_at TIMESTAMP(6) NOT NULL;
