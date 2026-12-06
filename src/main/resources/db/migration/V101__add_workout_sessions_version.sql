-- 세션 수정(PUT /api/v1/workouts/{id})의 낙관적 잠금 토큰.
-- 기록만 바뀌어도 OPTIMISTIC_FORCE_INCREMENT 로 올려, 같은 세션을 겹쳐 고친 두 트랜잭션 중
-- 뒤에 커밋하는 쪽이 UPDATE ... WHERE version = ? 0건으로 실패한다. 행 락을 트랜잭션 동안 쥐지 않는다.
ALTER TABLE workout_sessions
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0 AFTER duration_seconds;
