-- SYSTEM-005 / GYM-007 / GYM-008: 난이도·홀드 체계 상태 및 디폴트 체계 백필.
-- status: CONFIRMED(확정, 암장 상세 노출) / PENDING_REVIEW(유저 제보로 제안됨, 상세 비노출·기록 참조 가능) / INACTIVE(교체로 비활성, FK 보존용)
ALTER TABLE gym_difficulties
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'CONFIRMED' AFTER sort_order;

ALTER TABLE gym_hold_colors
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'CONFIRMED' AFTER sort_order;

-- 난이도/홀드 체계가 없는 기존 암장에 서비스 디폴트 체계를 백필한다.
-- 디폴트 정의는 DefaultGymScheme(Java 상수)와 동일해야 한다.
INSERT INTO gym_difficulties (gym_id, name, sort_order, status)
SELECT g.gym_id, d.name, d.sort_order, 'CONFIRMED'
FROM climbing_gyms g
         JOIN (SELECT '흰색' AS name, 0 AS sort_order
               UNION ALL SELECT '노랑', 1
               UNION ALL SELECT '주황', 2
               UNION ALL SELECT '초록', 3
               UNION ALL SELECT '파랑', 4
               UNION ALL SELECT '빨강', 5
               UNION ALL SELECT '보라', 6
               UNION ALL SELECT '회색', 7
               UNION ALL SELECT '갈색', 8
               UNION ALL SELECT '검정', 9) d
WHERE NOT EXISTS (SELECT 1 FROM gym_difficulties gd WHERE gd.gym_id = g.gym_id);

INSERT INTO gym_hold_colors (gym_id, name, hex_code, sort_order, status)
SELECT g.gym_id, h.name, h.hex_code, h.sort_order, 'CONFIRMED'
FROM climbing_gyms g
         JOIN (SELECT '빨강' AS name, '#FF0000' AS hex_code, 0 AS sort_order
               UNION ALL SELECT '주황', '#FF8000', 1
               UNION ALL SELECT '노랑', '#FFD400', 2
               UNION ALL SELECT '초록', '#00A652', 3
               UNION ALL SELECT '민트', '#3EB489', 4
               UNION ALL SELECT '파랑', '#0066FF', 5
               UNION ALL SELECT '남색', '#1B1464', 6
               UNION ALL SELECT '보라', '#8E44AD', 7
               UNION ALL SELECT '분홍', '#FF6FA5', 8
               UNION ALL SELECT '갈색', '#8B4513', 9
               UNION ALL SELECT '회색', '#9E9E9E', 10
               UNION ALL SELECT '흰색', '#FFFFFF', 11
               UNION ALL SELECT '검정', '#000000', 12) h
WHERE NOT EXISTS (SELECT 1 FROM gym_hold_colors ghc WHERE ghc.gym_id = g.gym_id);
