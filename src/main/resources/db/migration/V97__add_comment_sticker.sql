-- 댓글 스티커. 이미지는 앱에 번들로 넣고 서버는 코드(CommentSticker enum 이름)만 저장한다.
-- 스티커만 있는 댓글은 본문이 없으므로 content 를 NULL 허용으로 바꾼다.
ALTER TABLE comments
    MODIFY COLUMN content VARCHAR(1000) NULL,
    ADD COLUMN sticker VARCHAR(30) NULL AFTER content;
