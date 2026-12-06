alter table crews
    add column join_type varchar(20) not null default 'OPEN' after leader_id,
    add column capacity  int         not null default 30 after join_type,
    add column status    varchar(20) not null default 'ACTIVE' after capacity;

alter table crew_members
    add column role varchar(20) not null default 'MEMBER' after user_id;

create index idx_crew_member_user_status on crew_members (user_id, status);
