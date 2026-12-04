--liquibase formatted sql

--changeset sbarry:008-create-rule-condition
CREATE TABLE rule_condition (
    id       uuid         NOT NULL,
    rule_id  uuid         NOT NULL,
    field    varchar(30)  NOT NULL,
    operator varchar(30)  NOT NULL,
    value    varchar(255) NOT NULL,
    CONSTRAINT pk_rule_condition PRIMARY KEY (id),
    CONSTRAINT fk_rule_condition_rule FOREIGN KEY (rule_id) REFERENCES rule (id) ON DELETE CASCADE
);
CREATE INDEX ix_rule_condition_rule ON rule_condition (rule_id);
--rollback DROP TABLE rule_condition;
