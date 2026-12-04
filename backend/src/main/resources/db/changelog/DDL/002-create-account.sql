--liquibase formatted sql

--changeset sbarry:002-create-account
CREATE TABLE account (
    id                   uuid                     NOT NULL,
    provider             varchar(30)              NOT NULL,
    external_account_key varchar(255)             NOT NULL,
    external_account_id  varchar(255),
    consent_id           uuid,
    display_name         varchar(100),
    masked_iban          varchar(34),
    currency             varchar(3)               NOT NULL,
    created_at           timestamp with time zone NOT NULL,
    version              bigint                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_account PRIMARY KEY (id),
    CONSTRAINT uk_account_provider_key UNIQUE (provider, external_account_key),
    CONSTRAINT fk_account_consent FOREIGN KEY (consent_id) REFERENCES bank_consent (id)
);
CREATE INDEX ix_account_consent ON account (consent_id);
COMMENT ON TABLE account IS 'Bank account, identified by a key that is stable across consents';
COMMENT ON COLUMN account.external_account_key IS 'Stable key across consents (Enable Banking identification_hash)';
COMMENT ON COLUMN account.external_account_id IS 'Id within the current consent only (Enable Banking uid), never a key';
--rollback DROP TABLE account;
