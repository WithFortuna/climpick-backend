CREATE TABLE regions (
    region_id   BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(50)  NOT NULL,
    sort_order  INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (region_id),
    CONSTRAINT uk_region_name UNIQUE (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO regions (name, sort_order) VALUES
    ('서울', 1),
    ('경기', 2),
    ('인천', 3),
    ('부산', 4),
    ('대구', 5),
    ('대전', 6),
    ('광주', 7),
    ('울산', 8),
    ('세종', 9),
    ('강원', 10),
    ('충북', 11),
    ('충남', 12),
    ('전북', 13),
    ('전남', 14),
    ('경북', 15),
    ('경남', 16),
    ('제주', 17);
