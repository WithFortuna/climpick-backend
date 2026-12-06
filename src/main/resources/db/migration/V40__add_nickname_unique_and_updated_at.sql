-- =====================================================================
-- USER-003 ②③⑥ 닉네임 제약
--  1) 닉네임 UNIQUE. 탈퇴 후 30일 재사용 제한(③)을 겸한다.
--     탈퇴 유저의 users 행은 파기 전까지 30일간 닉네임을 보유한 채 남아 있으므로
--     (V30 파기 파이프라인), 이 UNIQUE 인덱스가 곧 30일 선점 장치가 된다.
--     별도 닉네임 예약 테이블은 두지 않는다.
--  2) 닉네임 변경 주기(30일 1회, ⑥) 판정 기준 컬럼
-- =====================================================================

-- 파기(PURGED) 유저는 지금까지 모두 '탈퇴한 사용자' 로 익명화되어 있어
-- 그대로 UNIQUE 를 걸면 중복으로 실패한다. 유저별 유일값으로 먼저 치환한다.
-- (UserJpaEntity.anonymize() 도 같은 규칙으로 함께 수정한다)
UPDATE users
SET nickname = CONCAT('탈퇴한사용자_', user_id)
WHERE account_status = 'PURGED';

-- 지금까지 UNIQUE 가 없었으므로 일반 유저끼리도 닉네임이 겹쳐 있을 수 있다.
-- 겹치는 그룹에서 가장 먼저 가입한 유저(user_id 최소)가 원래 닉네임을 유지하고,
-- 나머지는 user_id 를 붙여 밀어낸다. user_id 가 유일하므로 결과도 유일하다.
-- 밀려난 쪽은 다음 로그인 때 닉네임을 다시 정하게 된다(변경 이력이 없어 30일 제한에 걸리지 않는다).
UPDATE users u
    JOIN (SELECT user_id,
                 ROW_NUMBER() OVER (PARTITION BY nickname ORDER BY user_id) AS seq
          FROM users) d ON d.user_id = u.user_id
SET u.nickname = CONCAT(
        LEFT(u.nickname, GREATEST(1, 20 - CHAR_LENGTH(CONCAT('중복닉네임_', u.user_id)))),
        '중복닉네임_', u.user_id)
WHERE d.seq > 1;

ALTER TABLE users
    ADD CONSTRAINT uk_users_nickname UNIQUE (nickname);

-- NULL = 닉네임 변경 이력 없음
ALTER TABLE users
    ADD COLUMN nickname_updated_at TIMESTAMP NULL AFTER nickname;
