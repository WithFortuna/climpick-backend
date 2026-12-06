alter table crew_members
    add column expelled_at timestamp null after approved_at;
