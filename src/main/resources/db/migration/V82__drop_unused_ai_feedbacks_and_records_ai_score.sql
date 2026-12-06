-- V1 에 만들어졌지만 한 번도 쓰이지 않은 AI 관련 잔재를 정리한다.
-- - ai_feedbacks: video_id 만 있는 빈 껍데기. 6축 결과는 V78 의 record_ai_scorings 가 담는다.
-- - records.ai_score: 엔티티에 매핑된 적 없는 컬럼. 대표 점수는 record_ai_scorings.ai_score 로 옮겼다.
-- 되돌릴 수 없는 DDL 이므로 V78(테이블 생성)과 분리해 독립적으로 보류·적용할 수 있게 한다.

DROP TABLE IF EXISTS ai_feedbacks;

ALTER TABLE records DROP COLUMN ai_score;
