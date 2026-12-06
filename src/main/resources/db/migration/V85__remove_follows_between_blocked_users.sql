-- =====================================================================
-- 차단 관계에 남아 있는 팔로우를 정리한다.
--
-- 이전에는 차단해도 follows 행이 남아, 목록에서는 숨겨지는데 user_stats 의
-- 팔로워/팔로잉 수는 그대로였다. 이제 차단 시 양방향 팔로우를 끊으므로,
-- 그 이전에 차단한 쌍의 잔여 행도 같은 상태로 맞춘다.
-- =====================================================================

-- 삭제하면 어느 쌍이었는지 알 수 없으므로, 카운트를 다시 셀 유저를 먼저 모아 둔다.
CREATE TEMPORARY TABLE tmp_blocked_follow_users
(
    user_id BIGINT NOT NULL PRIMARY KEY
);

-- OR 조인은 uk_follow / uk_block 인덱스를 못 타므로 방향별로 나눈다.
-- 차단자 -> 대상 팔로우
INSERT IGNORE INTO tmp_blocked_follow_users (user_id)
SELECT f.follower_id
FROM follows f
         JOIN user_blocks b ON b.blocker_id = f.follower_id AND b.blocked_id = f.followee_id;
INSERT IGNORE INTO tmp_blocked_follow_users (user_id)
SELECT f.followee_id
FROM follows f
         JOIN user_blocks b ON b.blocker_id = f.follower_id AND b.blocked_id = f.followee_id;

-- 대상 -> 차단자 팔로우
INSERT IGNORE INTO tmp_blocked_follow_users (user_id)
SELECT f.follower_id
FROM follows f
         JOIN user_blocks b ON b.blocker_id = f.followee_id AND b.blocked_id = f.follower_id;
INSERT IGNORE INTO tmp_blocked_follow_users (user_id)
SELECT f.followee_id
FROM follows f
         JOIN user_blocks b ON b.blocker_id = f.followee_id AND b.blocked_id = f.follower_id;

DELETE f
FROM follows f
         JOIN user_blocks b ON b.blocker_id = f.follower_id AND b.blocked_id = f.followee_id;

DELETE f
FROM follows f
         JOIN user_blocks b ON b.blocker_id = f.followee_id AND b.blocked_id = f.follower_id;

-- 영향받은 유저의 카운트만 다시 센다. 나머지는 이미 맞다.
UPDATE user_stats s
SET s.follower_count  = (SELECT COUNT(*) FROM follows f WHERE f.followee_id = s.user_id),
    s.following_count = (SELECT COUNT(*) FROM follows f WHERE f.follower_id = s.user_id)
WHERE s.user_id IN (SELECT user_id FROM tmp_blocked_follow_users);

DROP TEMPORARY TABLE tmp_blocked_follow_users;
