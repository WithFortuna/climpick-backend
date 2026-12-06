CREATE TABLE gym_locations (
    gym_id   BIGINT    NOT NULL,
    location POINT     NOT NULL /*!80003 SRID 0 */,
    PRIMARY KEY (gym_id),
    SPATIAL INDEX idx_gym_location (location),
    CONSTRAINT fk_gym_location_gym
        FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO gym_locations (gym_id, location)
SELECT gym_id, POINT(longitude, latitude)
FROM climbing_gyms
WHERE latitude IS NOT NULL AND longitude IS NOT NULL;
