alter table locker_rental alter column borrower_phone drop not null;

alter table locker_rental add constraint ck_locker_borrower_contact
    check ((borrower_phone is not null) <> (borrower_email is not null));

-- 잠금 검증과 함께 DB에서도 중복 신청을 차단한다.
create unique index uk_locker_active_rental
    on locker_rental (locker_id) where status in ('REQUESTED', 'APPROVED');

create unique index uk_locker_pending_extension
    on locker_rental_extension (rental_id) where status = 'REQUESTED';
