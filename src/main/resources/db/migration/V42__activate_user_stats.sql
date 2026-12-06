-- =====================================================================
-- user_stats 를 프로필 카운트의 단일 소스로 활성화한다 (USER-003 ⑮).
--
-- V1 에서 만들어졌지만 지금까지 읽거나 쓰는 코드가 전혀 없는 고아 테이블이었다.
-- 팔로워/팔로잉 수는 COUNT(follows) 실시간 집계로 내고 있었는데, 이 경로를 걷어내고
-- user_stats 를 이벤트로 갱신하는 방식으로 통일한다.
-- =====================================================================

-- highest_difficulty 는 NOT NULL + FK 라서 최고 난이도가 없는 유저의 행을 만들 수 없다.
-- 경력/기록이 없는 신규 유저도 행을 가져야 하므로 NULL 을 허용한다.
ALTER TABLE user_stats
    MODIFY COLUMN highest_difficulty BIGINT NULL;

-- 기존 유저 백필. 지금까지 한 번도 쓰이지 않아 사실상 전부 없는 상태다.
INSERT INTO user_stats (user_id, highest_difficulty, post_count, follower_count,
                        following_count, completed_count, total_climbing_day, weekly_streak_count)
SELECT u.user_id, NULL, 0, 0, 0, 0, 0, 0
FROM users u
         LEFT JOIN user_stats s ON s.user_id = u.user_id
WHERE s.user_id IS NULL;

-- 팔로우 카운트 초기값 동기화. (follows 컬럼은 V2 에서 following_id → followee_id 로 바뀌었다)
UPDATE user_stats s
SET s.follower_count  = (SELECT COUNT(*) FROM follows f WHERE f.followee_id = s.user_id),
    s.following_count = (SELECT COUNT(*) FROM follows f WHERE f.follower_id = s.user_id);

-- 공개 영상 수 초기값 동기화.
-- 현 단계는 모든 영상이 공개라고 전제하므로, 후처리까지 끝난(COMPLETED) 미삭제 기록이 대상이다.
UPDATE user_stats s
SET s.post_count = (SELECT COUNT(*)
                    FROM records r
                    WHERE r.user_id = s.user_id
                      AND r.status = 'COMPLETED'
                      AND r.deleted_at IS NULL);
