--liquibase formatted sql

--changeset sbarry:009-create-transaction-category
CREATE TABLE transaction_category (
    transaction_id uuid                     NOT NULL,
    category_id    uuid                     NOT NULL,
    origin         varchar(20)              NOT NULL,
    rule_id        uuid,
    assigned_at    timestamp with time zone NOT NULL,
    CONSTRAINT pk_transaction_category PRIMARY KEY (transaction_id),
    CONSTRAINT fk_transaction_category_transaction FOREIGN KEY (transaction_id)
        REFERENCES bank_transaction (id) ON DELETE CASCADE,
    CONSTRAINT fk_transaction_category_category FOREIGN KEY (category_id) REFERENCES category (id),
    CONSTRAINT fk_transaction_category_rule FOREIGN KEY (rule_id) REFERENCES rule (id)
);
CREATE INDEX ix_transaction_category_category ON transaction_category (category_id);
CREATE INDEX ix_transaction_category_rule ON transaction_category (rule_id);
COMMENT ON TABLE transaction_category IS 'Category assigned to a transaction, kept apart from the raw bank data';
COMMENT ON COLUMN transaction_category.origin IS 'RULE (replayable) or MANUAL (kept when rules are replayed)';
--rollback DROP TABLE transaction_category;
