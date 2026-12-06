ALTER TABLE user_stats
    ADD COLUMN unmapped_gym_ids JSON NULL AFTER rating_calculated_at;
