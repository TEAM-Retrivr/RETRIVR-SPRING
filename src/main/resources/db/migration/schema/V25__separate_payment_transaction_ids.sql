-- Existing values can contain either a PortOne transaction ID or a PG transaction ID.
alter table payment
    rename column provider_payment_key to legacy_provider_payment_key;

alter table payment
    add column port_one_transaction_id varchar(255),
    add column pg_transaction_id varchar(255);
