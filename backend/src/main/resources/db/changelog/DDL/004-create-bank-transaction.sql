--liquibase formatted sql

--changeset sbarry:004-create-bank-transaction
CREATE TABLE bank_transaction (
    id              uuid                     NOT NULL,
    account_id      uuid                     NOT NULL,
    status          varchar(20)              NOT NULL,
    direction       varchar(10)              NOT NULL,
    amount          numeric(12, 2)           NOT NULL,
    currency        varchar(3)               NOT NULL,
    booking_date    date                     NOT NULL,
    raw_label       text                     NOT NULL,
    label           text                     NOT NULL,
    operation_type  varchar(50),
    entry_reference varchar(255),
    raw_payload     jsonb,
    sync_run_id     uuid,
    created_at      timestamp with time zone NOT NULL,
    CONSTRAINT pk_bank_transaction PRIMARY KEY (id),
    CONSTRAINT fk_bank_transaction_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT fk_bank_transaction_sync_run FOREIGN KEY (sync_run_id) REFERENCES sync_run (id),
    CONSTRAINT ck_bank_transaction_amount_positive CHECK (amount >= 0),
    -- Without a reference, a booked transaction would escape deduplication (NULLs are never equal).
    CONSTRAINT ck_bank_transaction_booked_reference CHECK (status <> 'BOOKED' OR entry_reference IS NOT NULL)
);
CREATE INDEX ix_bank_transaction_sync_run ON bank_transaction (sync_run_id);
CREATE INDEX ix_bank_transaction_account_booking_date ON bank_transaction (account_id, booking_date);
-- Booked transactions are deduplicated by entry_reference; pending ones have none.
CREATE UNIQUE INDEX uk_bank_transaction_booked_reference
    ON bank_transaction (account_id, entry_reference)
    WHERE status = 'BOOKED';
COMMENT ON TABLE bank_transaction IS 'Transaction as received from the bank, never modified by categorization';
COMMENT ON COLUMN bank_transaction.amount IS 'Always positive, the sign is given by direction';
COMMENT ON COLUMN bank_transaction.raw_label IS 'Label lines as received, joined with a line feed';
COMMENT ON COLUMN bank_transaction.entry_reference IS 'Stable bank reference, present on booked transactions only';
--rollback DROP TABLE bank_transaction;
