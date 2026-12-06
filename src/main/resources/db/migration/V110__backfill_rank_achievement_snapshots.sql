-- 랭크 성취 알림(RANK-008) 기준선 백필. 새 인스턴스가 트래픽을 받기 전에 현재값을 스냅샷으로 적재해, 배포 직후
-- 기존 레이팅 보유자가 "빈 스냅샷 < 현재" 로 판정돼 알림을 받지 않게 한다(AC8).
--
-- 런타임 판독기(RatingSnapshotStateReader)와 같은 규칙이어야 한다. AchievementBackfillParityIntegrationTest 가 고정한다.
--   rating_score     : rating_sample_count >= 1 이고 rating_score 가 있을 때만(TierResolver 의 언랭크 판정과 같음).
--   leaderboard_rank : 본인이 ACTIVE·레이팅 보유이고 1 + (ACTIVE 이면서 점수가 더 높은 보유자 수) <= 100 일 때 그 값.
--                      100 은 limbing.rank.achievement.leaderboard-bands 기본 최대 구간이다. RANK() 는 동점 동순위라
--                      LeaderboardPopulation.countHigher + 1 과 같다.
--   pb_score_value   : 영상 있는 완등(COMPLETED·SUCCESS·미삭제) 중 활성 암장·통합 난이도 매핑 기록의 score_value 최고값.
--                      난이도 확정 여부와 계정 상태는 보지 않는다(런타임 StandardDifficultyApi 와 같음).
--
-- 재실행 가능하다: 이미 있는 행은 세 값만 현재값으로 덮어쓰고 achievement_seq(알림 dedup 발생 번호)는 건드리지 않는다.
-- 롤백 후 재배포 직전에 같은 문장을 수동으로 다시 돌린다(docs/runbook/rank-achievement-rollback.md).
INSERT INTO rank_achievement_snapshots (user_id, rating_score, leaderboard_rank, pb_score_value)
SELECT src.user_id, src.rating_score, src.leaderboard_rank, src.pb_score_value
FROM (WITH personal_best AS (SELECT r.user_id, MAX(sd.score_value) AS pb_score_value
                             FROM records r
                                      JOIN climbing_gyms g ON g.gym_id = r.gym_id AND g.is_active = TRUE
                                      JOIN gym_difficulties gd ON gd.gym_difficulty_id = r.gym_difficulty_id
                                      JOIN standard_difficulties sd
                                           ON sd.standard_difficulty_id = gd.standard_difficulty_id
                             WHERE r.status = 'COMPLETED'
                               AND r.climb_result = 'SUCCESS'
                               AND r.deleted_at IS NULL
                               AND r.url IS NOT NULL
                             GROUP BY r.user_id),
           rated AS (SELECT user_id, rating_score
                     FROM rank_user_ratings
                     WHERE rating_score IS NOT NULL
                       AND rating_sample_count >= 1),
           leaderboard AS (SELECT rated.user_id, RANK() OVER (ORDER BY rated.rating_score DESC) AS leaderboard_rank
                           FROM rated
                                    JOIN users u ON u.user_id = rated.user_id AND u.account_status = 'ACTIVE'),
           candidate AS (SELECT user_id FROM rank_user_ratings
                         UNION
                         SELECT user_id FROM personal_best)
      SELECT candidate.user_id,
             rated.rating_score,
             CASE WHEN leaderboard.leaderboard_rank <= 100 THEN leaderboard.leaderboard_rank END AS leaderboard_rank,
             personal_best.pb_score_value
      FROM candidate
               LEFT JOIN rated ON rated.user_id = candidate.user_id
               LEFT JOIN leaderboard ON leaderboard.user_id = candidate.user_id
               LEFT JOIN personal_best ON personal_best.user_id = candidate.user_id) AS src
ON DUPLICATE KEY UPDATE rating_score     = src.rating_score,
                        leaderboard_rank = src.leaderboard_rank,
                        pb_score_value   = src.pb_score_value;
