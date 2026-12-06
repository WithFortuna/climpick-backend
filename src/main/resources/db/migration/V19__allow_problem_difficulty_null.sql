-- 난이도 미지정("난이도 미지수") 문제를 표현하기 위해 gym_difficulty_id 를 NULL 허용으로 변경.
-- NULL = 난이도 미지정. FK(fk_problem_difficulty)는 nullable 컬럼에도 유효하므로 유지한다.
ALTER TABLE problems
    MODIFY gym_difficulty_id BIGINT NULL;
