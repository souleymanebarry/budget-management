--liquibase formatted sql

--changeset sbarry:007-create-rule
CREATE TABLE rule (
    id          uuid                     NOT NULL,
    name        varchar(100)             NOT NULL,
    priority    int                      NOT NULL,
    category_id uuid                     NOT NULL,
    enabled     boolean                  NOT NULL DEFAULT true,
    created_at  timestamp with time zone NOT NULL,
    version     bigint                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_rule PRIMARY KEY (id),
    CONSTRAINT fk_rule_category FOREIGN KEY (category_id) REFERENCES category (id)
);
CREATE INDEX ix_rule_category ON rule (category_id);
COMMENT ON TABLE rule IS 'Categorization rule; all its conditions must match';
COMMENT ON COLUMN rule.priority IS 'Lowest value is evaluated first';
--rollback DROP TABLE rule;
