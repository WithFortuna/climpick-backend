-- 티어 승급 연출(RANK-009). 사용자가 마지막으로 승급 연출을 본 티어를 성취 스냅샷 행에 둔다.
-- 레이팅 평가가 이 행을 FOR UPDATE 로 잠그고 있으므로 같은 행에 두면 자동 갱신(브론즈 배치·강등·언랭크)이
-- 추가 잠금 없이 같은 트랜잭션에서 끝난다. 디비전은 저장하지 않는다 — 연출은 티어 사이를 넘어갈 때만 보여 준다.
ALTER TABLE rank_achievement_snapshots
    ADD COLUMN celebrated_tier VARCHAR(10) NULL;
