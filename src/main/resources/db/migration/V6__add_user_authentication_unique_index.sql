ALTER TABLE user_authentications
    ADD UNIQUE uk_users_authentications_social_provider_and_social_user_id (social_provider, social_user_id);
