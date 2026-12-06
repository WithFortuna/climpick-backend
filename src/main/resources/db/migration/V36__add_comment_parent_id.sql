alter table comments
    add column parent_id bigint null after content,
    add constraint fk_comment_parent foreign key (parent_id) references comments (comment_id);

create index idx_comment_parent on comments (parent_id);
