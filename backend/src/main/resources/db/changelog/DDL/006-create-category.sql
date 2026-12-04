--liquibase formatted sql

--changeset sbarry:006-create-category
CREATE TABLE category (
    id         uuid                     NOT NULL,
    name       varchar(100)             NOT NULL,
    parent_id  uuid,
    kind       varchar(30)              NOT NULL,
    created_at timestamp with time zone NOT NULL,
    version    bigint                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_category PRIMARY KEY (id),
    CONSTRAINT fk_category_parent FOREIGN KEY (parent_id) REFERENCES category (id),
    -- Unique name among siblings, root categories included (NULL parent).
    CONSTRAINT uk_category_parent_name UNIQUE NULLS NOT DISTINCT (parent_id, name)
);
COMMENT ON TABLE category IS 'Category tree; only leaves are used at first';
COMMENT ON COLUMN category.kind IS 'STANDARD, INTERNAL_TRANSFER (excluded from spending) or FIXED_CHARGE';
--rollback DROP TABLE category;
