--liquibase formatted sql

--changeset sbarry:005-create-balance
CREATE TABLE balance (
    id           uuid                     NOT NULL,
    account_id   uuid                     NOT NULL,
    balance_type varchar(10)              NOT NULL,
    amount       numeric(12, 2)           NOT NULL,
    currency     varchar(3)               NOT NULL,
    observed_at  timestamp with time zone NOT NULL,
    sync_run_id  uuid,
    CONSTRAINT pk_balance PRIMARY KEY (id),
    CONSTRAINT fk_balance_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT fk_balance_sync_run FOREIGN KEY (sync_run_id) REFERENCES sync_run (id)
);
CREATE INDEX ix_balance_sync_run ON balance (sync_run_id);
CREATE INDEX ix_balance_account_observed_at ON balance (account_id, observed_at);
COMMENT ON TABLE balance IS 'Balance read at each sync, timestamped with the sync time';
COMMENT ON COLUMN balance.balance_type IS 'ISO 20022 balance type (XPCD, CLBD...)';
COMMENT ON COLUMN balance.amount IS 'Signed, negative when overdrawn';
--rollback DROP TABLE balance;
