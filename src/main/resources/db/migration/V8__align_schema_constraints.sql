ALTER TABLE climbing_gyms DROP INDEX idx_gym_is_active;
ALTER TABLE climbing_gyms DROP INDEX idx_gym_name;
ALTER TABLE climbing_gyms DROP INDEX idx_gym_name_chosung;
ALTER TABLE climbing_gyms DROP INDEX idx_gym_region;
ALTER TABLE climbing_gyms DROP INDEX idx_gym_lat_lng;

CREATE INDEX idx_gym_facility_type_gym_id
    ON gym_facilities (facility_type, gym_id);

ALTER TABLE users
    MODIFY COLUMN nickname VARCHAR(20) NOT NULL,
    ADD CONSTRAINT chk_users_role
        CHECK (role IS NULL OR role IN ('TEMP', 'USER', 'ADMIN')),
    ADD CONSTRAINT chk_users_account_status
        CHECK (account_status IS NULL OR account_status IN ('ACTIVE', 'SUSPENDED', 'DELETED'));

ALTER TABLE user_authentications
    ADD CONSTRAINT chk_user_authentications_social_provider
        CHECK (social_provider IN ('GOOGLE', 'APPLE', 'NAVER', 'KAKAO', 'FAKE_PROVIDER'));

ALTER TABLE gym_facilities
    ADD CONSTRAINT chk_gym_facilities_facility_type
        CHECK (facility_type IN ('PARKING', 'SHOWER', 'CAFE', 'LOCKER', 'PRO_SHOP', 'WIFI', 'KIDS_ZONE'));
