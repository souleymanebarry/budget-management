--liquibase formatted sql

--changeset sbarry:012-seed-categories
-- Initial flat list (no parent). Renamed or completed later from the interface: rules reference the id, not the name.
-- No "uncategorized" category: a transaction without category has no transaction_category row.
INSERT INTO category (id, name, parent_id, kind, created_at, version)
SELECT uuidv7(), name, NULL, kind, now(), 0
FROM (VALUES ('Courses', 'STANDARD'),
             ('Restaurants', 'STANDARD'),
             ('Transport', 'STANDARD'),
             ('Santé', 'STANDARD'),
             ('Loisirs', 'STANDARD'),
             ('Shopping', 'STANDARD'),
             ('Frais bancaires', 'STANDARD'),
             ('Revenus', 'INCOME'),
             ('Divers', 'STANDARD'),
             ('Logement', 'FIXED_CHARGE'),
             ('Énergie', 'FIXED_CHARGE'),
             ('Assurances', 'FIXED_CHARGE'),
             ('Impôts', 'FIXED_CHARGE'),
             ('Télécom', 'FIXED_CHARGE'),
             ('Abonnements', 'SUBSCRIPTION'),
             ('Virements internes', 'INTERNAL_TRANSFER')) AS seed(name, kind);
--rollback DELETE FROM category WHERE parent_id IS NULL AND name IN ('Courses', 'Restaurants', 'Transport', 'Santé', 'Loisirs', 'Shopping', 'Frais bancaires', 'Revenus', 'Divers', 'Logement', 'Énergie', 'Assurances', 'Impôts', 'Télécom', 'Abonnements', 'Virements internes');
