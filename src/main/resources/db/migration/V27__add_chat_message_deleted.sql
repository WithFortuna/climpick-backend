-- 채팅 메시지 soft delete 플래그. 삭제된 메시지는 목록에서 deleted=true, content=null 로 내려간다.
ALTER TABLE chat_messages
    ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT FALSE AFTER content;
