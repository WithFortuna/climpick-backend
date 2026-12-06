INSERT INTO gym_locations (gym_id, location)
SELECT g.gym_id, POINT(g.longitude, g.latitude)
FROM climbing_gyms g
WHERE g.latitude IS NOT NULL AND g.longitude IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM gym_locations gl WHERE gl.gym_id = g.gym_id
  );
