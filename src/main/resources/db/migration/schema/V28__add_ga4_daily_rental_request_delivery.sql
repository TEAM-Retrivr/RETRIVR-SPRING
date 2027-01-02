create table ga4_daily_rental_request_delivery
(
    aggregation_date     date        not null,
    organization_id      bigint      not null,
    rental_request_total bigint      not null check (rental_request_total > 0),
    status               varchar(16) not null
        check (status in ('SENDING', 'ACCEPTED', 'REJECTED', 'UNKNOWN')),
    claimed_at           timestamptz not null default current_timestamp,
    finished_at          timestamptz,
    primary key (aggregation_date, organization_id)
);

-- No FK: preserve deduplication history even if an organization is removed.
create index idx_rental_created_at_organization on rental (created_at, organization_id);
create index idx_locker_rental_created_at_organization on locker_rental (created_at, organization_id);
