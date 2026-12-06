-- 티어 승급 연출(RANK-009) 기준선 백필. 기존 레이팅 보유자의 celebrated_tier 를 현재 티어로 채워, 배포 직후
-- 전원에게 연출이 뜨는 것을 막는다. 언랭크(표본 0 또는 미산출)는 NULL 그대로 둔다.
--
-- 티어 하한은 config/profile.yml 의 limbing.profile.tier.cuts 와 같아야 한다(배포 시점 값). 런타임 판정
-- (TierResolver)과의 패리티는 AchievementBackfillParityIntegrationTest 가 고정한다. 디비전 하한은 쓰지 않는다 —
-- 티어의 첫 디비전(III) 하한이 곧 티어 하한이다.
--
-- 재실행 가능하다: 이미 있는 행은 celebrated_tier 만 현재 티어로 덮어쓰고 다른 컬럼은 건드리지 않는다.
INSERT INTO rank_achievement_snapshots (user_id, celebrated_tier)
SELECT src.user_id, src.celebrated_tier
FROM (SELECT r.user_id,
             CASE
                 WHEN r.rating_score >= 11000 THEN 'MASTER'
                 WHEN r.rating_score >= 7000 THEN 'RUBY'
                 WHEN r.rating_score >= 3500 THEN 'DIAMOND'
                 WHEN r.rating_score >= 1500 THEN 'EMERALD'
                 WHEN r.rating_score >= 600 THEN 'GOLD'
                 WHEN r.rating_score >= 200 THEN 'SILVER'
                 ELSE 'BRONZE'
             END AS celebrated_tier
      FROM rank_user_ratings r
      WHERE r.rating_score IS NOT NULL
        AND r.rating_sample_count >= 1) AS src
ON DUPLICATE KEY UPDATE celebrated_tier = src.celebrated_tier;
