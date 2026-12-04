--liquibase formatted sql

--changeset sbarry:010-create-budget
CREATE TABLE budget (
    id          uuid                     NOT NULL,
    category_id uuid                     NOT NULL,
    period      varchar(20)              NOT NULL,
    amount      numeric(12, 2)           NOT NULL,
    start_date  date                     NOT NULL,
    end_date    date,
    created_at  timestamp with time zone NOT NULL,
    version     bigint                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_budget PRIMARY KEY (id),
    CONSTRAINT fk_budget_category FOREIGN KEY (category_id) REFERENCES category (id),
    CONSTRAINT ck_budget_amount_positive CHECK (amount > 0)
);
CREATE INDEX ix_budget_category ON budget (category_id);
--rollback DROP TABLE budget;
