ALTER TABLE gym_difficulty_reports
    ADD COLUMN standard_difficulty_ids JSON NULL AFTER payload;
