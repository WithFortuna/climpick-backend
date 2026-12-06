alter table follows drop foreign key fk_follow_following;

alter table follows change column following_id followee_id BIGINT NOT NULL;

alter table follows add constraint fk_follow_followee foreign key (followee_id) references users (user_id);
