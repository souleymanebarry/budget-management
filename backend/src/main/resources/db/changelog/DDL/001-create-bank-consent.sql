--liquibase formatted sql

--changeset sbarry:001-create-bank-consent
CREATE TABLE bank_consent (
    id                  uuid                     NOT NULL,
    provider            varchar(30)              NOT NULL,
    bank_name           varchar(100)             NOT NULL,
    bank_country        varchar(2)               NOT NULL,
    external_session_id varchar(255)             NOT NULL,
    status              varchar(20)              NOT NULL,
    valid_until         timestamp with time zone NOT NULL,
    created_at          timestamp with time zone NOT NULL,
    version             bigint                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_bank_consent PRIMARY KEY (id),
    CONSTRAINT uk_bank_consent_provider_session UNIQUE (provider, external_session_id)
);
COMMENT ON TABLE bank_consent IS 'Consent given to a data provider (Enable Banking session) for one bank';
--rollback DROP TABLE bank_consent;
