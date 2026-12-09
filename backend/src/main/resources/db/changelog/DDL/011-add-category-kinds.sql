--liquibase formatted sql

--changeset sbarry:011-add-category-kinds
-- No check constraint on kind: the new SUBSCRIPTION and INCOME values only need the documentation updated.
COMMENT ON COLUMN category.kind IS 'STANDARD, INTERNAL_TRANSFER (excluded from spending), FIXED_CHARGE, SUBSCRIPTION or INCOME (excluded from spending)';
--rollback COMMENT ON COLUMN category.kind IS 'STANDARD, INTERNAL_TRANSFER (excluded from spending) or FIXED_CHARGE';
