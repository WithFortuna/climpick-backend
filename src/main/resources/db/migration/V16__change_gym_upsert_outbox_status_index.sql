alter table gym_upsert_outbox drop index idx_gym_upsert_outbox_status_id;
create index idx_gym_upsert_outbox_status_updated_at on gym_upsert_outbox (status, updated_at);
