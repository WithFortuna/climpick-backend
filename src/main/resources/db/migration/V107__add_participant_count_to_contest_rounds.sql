-- 정산 시점의 참가자 수(최종 순위를 받은 후보 수) 스냅샷. 정산 뒤 회원 파기로 후보 행이 지워져도 결과 화면의 참가자 수를 유지한다.
-- 정산 전 회차와 이 컬럼 도입 전에 정산된 회차는 NULL 이다.
ALTER TABLE contest_rounds ADD COLUMN participant_count INT NULL;
