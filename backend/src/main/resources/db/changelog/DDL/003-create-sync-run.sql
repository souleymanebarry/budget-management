--liquibase formatted sql

--changeset sbarry:003-create-sync-run
CREATE TABLE sync_run (
    id                     uuid                     NOT NULL,
    account_id             uuid,
    trigger_type           varchar(20)              NOT NULL,
    status                 varchar(20)              NOT NULL,
    started_at             timestamp with time zone NOT NULL,
    finished_at            timestamp with time zone,
    error_message          text,
    fetched_count          int                      NOT NULL DEFAULT 0,
    inserted_count         int                      NOT NULL DEFAULT 0,
    replaced_pending_count int                      NOT NULL DEFAULT 0,
    version                bigint                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_sync_run PRIMARY KEY (id),
    CONSTRAINT fk_sync_run_account FOREIGN KEY (account_id) REFERENCES account (id)
);
CREATE INDEX ix_sync_run_account ON sync_run (account_id);
CREATE INDEX ix_sync_run_status_started_at ON sync_run (status, started_at);
COMMENT ON TABLE sync_run IS 'State of each synchronization, successful or not';
--rollback DROP TABLE sync_run;
