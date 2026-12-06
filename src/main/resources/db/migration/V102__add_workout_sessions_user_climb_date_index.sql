-- 운동 세션 목록(GET /api/v1/workouts)과 직전 세션 조회가 (user_id, climb_date desc, workout_session_id desc) 로 읽는다.
-- 기존 인덱스는 (user_id, idempotency_key) 뿐이라 사용자의 세션 전체를 filesort 했다.
ALTER TABLE workout_sessions
    ADD INDEX idx_workout_sessions_user_climb_date (user_id, climb_date, workout_session_id);
