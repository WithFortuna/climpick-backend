-- =====================================================================
-- 프로필 레이팅 (USER-003 ⑱ⓐ)
--
--   레이팅 = ( Σ(최근 6개월 상위 200개 score_value) + 2000 × (1 − 0.99^n) ) ÷ 20
--
-- 프로필 조회마다 6개월 창을 스캔하는 것은 부담이라 user_stats 에 저장하고
-- 기록 변경 이벤트로 갱신한다. 값은 최종적 일관성을 가진다.
--
-- [rating_version] 낙관적 동시성 토큰이다. 팔로워 수 같은 카운트는
-- `count = count + delta` 상대 연산이라 순서가 바뀌어도 결과가 같지만, 레이팅은
-- 창 전체를 재계산한 절대값 대입이라 마지막에 쓴 값이 이긴다. 느린 계산이 나중에
-- 도착하면 낡은 스냅샷이 최신 값을 덮어쓰므로, 모집단이 바뀔 때마다 이 값을 올리고
-- 반영 시 `WHERE rating_version = :version` 으로 걸러낸다.
--
-- [rating_calculated_at] 판정에는 쓰지 않는다. 관측·디버깅용이다.
-- =====================================================================
ALTER TABLE user_stats
    ADD COLUMN rating_score         DECIMAL(10, 1) NULL,
    ADD COLUMN rating_sample_count  INT           NOT NULL DEFAULT 0,
    ADD COLUMN rating_version       BIGINT        NOT NULL DEFAULT 0,
    ADD COLUMN rating_calculated_at TIMESTAMP(6)  NULL;

-- stale 갱신 배치가 "6개월 창 밖으로 밀려난 기록을 가진 사용자"를 climb_date 단독으로 좁힌다.
-- V50 의 (user_id, climb_date) 는 선행 컬럼이 user_id 라 이 조회에 쓰이지 않는다.
--
-- user_id 를 뒤에 붙여 커버링 인덱스로 만든다 — 배치의 조회가 SELECT DISTINCT user_id 라
-- 테이블을 건드리지 않고 인덱스만으로 끝난다. 나머지 조건(status·deleted_at·url·climb_result)은
-- 전부 저카디널리티라 선행 컬럼으로 둘 이유가 없다.
CREATE INDEX idx_record_climb_date_user ON records (climb_date, user_id);
