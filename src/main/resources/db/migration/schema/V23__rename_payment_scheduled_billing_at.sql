alter table payment
    rename column scheduled_at to scheduled_billing_at;

alter index if exists idx_payment_status_scheduled_at
    rename to idx_payment_status_scheduled_billing_at;
