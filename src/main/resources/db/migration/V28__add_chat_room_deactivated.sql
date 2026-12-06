-- 크루 해산 시 채팅방 비활성화 시각. null 이면 활성 상태.
-- 비활성화 후 30일 보관이 지나면 방과 메시지를 물리 삭제한다 (ChatRoomRetentionScheduler).
ALTER TABLE chat_rooms
    ADD COLUMN deactivated_at DATETIME(6) NULL AFTER crew_id;
