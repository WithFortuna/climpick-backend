-- 운동 세션 삭제(DELETE /api/v1/workouts/{id})와, 기록 삭제로 세션이 비었을 때의 세션 정리를 소프트 삭제로 둔다.
-- 기록이 소프트 삭제라 세션 행을 물리 삭제할 수 없다 — 삭제된 기록도 fk_records_workout_session 으로 세션을 가리키고,
-- uq_records_session_client_record_id 와 영상 파기 예약(record_video_deletions)이 그 행을 전제로 한다.
ALTER TABLE workout_sessions
    ADD COLUMN deleted_at TIMESTAMP NULL AFTER version;
