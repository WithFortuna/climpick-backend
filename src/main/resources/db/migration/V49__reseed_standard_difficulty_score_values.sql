-- =====================================================================
-- 통합 난이도 점수 재설계 (HISTORY-004 ⑬, D10)
--
-- V7 이 넣은 값은 V0 100 · V1 200 … V10 1100 의 등간격 선형이었다. 선형 스케일에서는
-- 쉬운 문제를 많이 푸는 것과 어려운 문제를 깨는 것이 같은 속도로 점수를 올려서,
-- 상위 200 개 합으로 실력을 재는 레이팅(USER-003 ⑱ⓐ)이 볼륨 지표와 구분되지 않는다.
--
-- 등급 간 간격을 +15 씩 누적(35 50 65 … 185)해 하위 4 등급 대비 상위 4 등급 배율을
-- 10.0 배로 벌린다. 이 값은 레이팅뿐 아니라 난이도 가중 볼륨(HISTORY-004)과
-- 레벨 산정(HISTORY-006 ⑩)이 공유하며, 별도 스케일을 만들지 않는다.
--
-- [소급 적용] 과거 기록의 레이팅·볼륨이 이 값으로 다시 계산된다. 통합 난이도 자체를
-- 바꾸는 것이 아니라 점수만 바꾸므로 gym_difficulties 의 매핑은 그대로 유효하다.
-- =====================================================================
INSERT INTO standard_difficulties (name, score_value)
SELECT 'VB', 15
WHERE NOT EXISTS (SELECT 1 FROM standard_difficulties WHERE name = 'VB');

UPDATE standard_difficulties SET score_value =   15 WHERE name = 'VB';
UPDATE standard_difficulties SET score_value =   50 WHERE name = 'V0';
UPDATE standard_difficulties SET score_value =  100 WHERE name = 'V1';
UPDATE standard_difficulties SET score_value =  165 WHERE name = 'V2';
UPDATE standard_difficulties SET score_value =  245 WHERE name = 'V3';
UPDATE standard_difficulties SET score_value =  340 WHERE name = 'V4';
UPDATE standard_difficulties SET score_value =  450 WHERE name = 'V5';
UPDATE standard_difficulties SET score_value =  575 WHERE name = 'V6';
UPDATE standard_difficulties SET score_value =  715 WHERE name = 'V7';
UPDATE standard_difficulties SET score_value =  870 WHERE name = 'V8';
UPDATE standard_difficulties SET score_value = 1040 WHERE name = 'V9';
UPDATE standard_difficulties SET score_value = 1225 WHERE name = 'V10';
