
ALTER TABLE standard_difficulties ADD CONSTRAINT uk_standard_difficulties_name UNIQUE (name);
UPDATE standard_difficulties
SET name = 'Vb'
WHERE name = 'VB';
INSERT INTO standard_difficulties (name, score_value)
SELECT 'V0-', 999
    WHERE NOT EXISTS (SELECT 1 FROM standard_difficulties WHERE name = 'V0-');

INSERT INTO standard_difficulties (name, score_value)
SELECT 'V0+', 9999
    WHERE NOT EXISTS (SELECT 1 FROM standard_difficulties WHERE name = 'V0+');


UPDATE standard_difficulties SET score_value =   15 WHERE name = 'Vb';
UPDATE standard_difficulties SET score_value =   50 WHERE name = 'V0-';
UPDATE standard_difficulties SET score_value =  100 WHERE name = 'V0';
UPDATE standard_difficulties SET score_value =  165 WHERE name = 'V0+';
UPDATE standard_difficulties SET score_value =  245 WHERE name = 'V1';
UPDATE standard_difficulties SET score_value =  340 WHERE name = 'V2';
UPDATE standard_difficulties SET score_value =  450 WHERE name = 'V3';
UPDATE standard_difficulties SET score_value =  575 WHERE name = 'V4';
UPDATE standard_difficulties SET score_value =  715 WHERE name = 'V5';
UPDATE standard_difficulties SET score_value =  870 WHERE name = 'V6';
UPDATE standard_difficulties SET score_value = 1040 WHERE name = 'V7';
UPDATE standard_difficulties SET score_value = 1225 WHERE name = 'V8';
UPDATE standard_difficulties SET score_value = 1425 WHERE name = 'V9';
UPDATE standard_difficulties SET score_value = 1640 WHERE name = 'V10';