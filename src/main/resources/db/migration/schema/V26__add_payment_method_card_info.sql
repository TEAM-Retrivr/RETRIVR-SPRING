ALTER TABLE payment_method ADD COLUMN masked_card_number VARCHAR(32);
ALTER TABLE payment_method ADD COLUMN card_issuer VARCHAR(64);
