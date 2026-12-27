-- V15 created the locker tables without data for organizations that already existed.
-- Defaults: 14 rental days, one 7-day extension. Administrators can revise these values later.
insert into locker_policy (
    id, organization_id, rental_days, max_extension_count, extension_days,
    terms, terms_version, version, created_at, updated_at
)
select gen_random_uuid(), o.organization_id, 30, 1, 30,
       '사물함 대여 기간은 30일이며, 1회에 한해 30일 연장을 신청할 수 있습니다.',
       1, 0, now(), now()
from organization o
where not exists (
    select 1 from locker_policy p where p.organization_id = o.organization_id
);
