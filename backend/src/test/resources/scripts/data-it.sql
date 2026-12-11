-- Dataset of the integration tests (*IT), reloaded before each test by AbstractIntegrationTest.
-- The schema comes from the production Liquibase changelog: this script only handles the data.
-- All data is INVENTED: no real IBAN, amount, label or identifier.
--
-- Readable fixed ids, one prefix per table (last digits: row number):
--   bank_consent 0c...  account 0a...  sync_run 05...  category 0ca...  rule 0e...  rule_condition 0d...
--   bank_transaction 07...  balance 0b...
--
-- Reference week: Monday 2030-03-04 to Sunday 2030-03-10.

-- ==========================
-- CLEANUP, foreign-key safe order. Seeded categories go too: the tests use the fixed ones below.
-- ==========================
DELETE FROM transaction_category;
DELETE FROM rule_condition;
DELETE FROM rule;
DELETE FROM budget;
DELETE FROM balance;
DELETE FROM bank_transaction;
DELETE FROM sync_run;
DELETE FROM account;
DELETE FROM bank_consent;
DELETE FROM category WHERE parent_id IS NOT NULL;
DELETE FROM category;

-- ==========================
-- CONSENT AND ACCOUNT
-- ==========================
INSERT INTO bank_consent (id, provider, bank_name, bank_country, external_session_id, status, valid_until, created_at)
VALUES ('0c000000-0000-7000-8000-000000000001', 'ENABLE_BANKING', 'Fake Bank', 'FR', 'fake-session-1', 'ACTIVE',
        '2030-08-28T10:00:00Z', '2030-03-01T10:00:00Z');

INSERT INTO account (id, provider, external_account_key, external_account_id, consent_id, display_name, masked_iban,
                     currency, created_at)
VALUES ('0a000000-0000-7000-8000-000000000001', 'ENABLE_BANKING', 'fake-identification-hash', 'fake-account-uid-1',
        '0c000000-0000-7000-8000-000000000001', 'Fake current account', 'FR76 **** 0000', 'EUR',
        '2030-03-01T10:00:00Z');

INSERT INTO sync_run (id, account_id, trigger_type, status, started_at, finished_at, fetched_count, inserted_count,
                      replaced_pending_count)
VALUES ('05000000-0000-7000-8000-000000000001', '0a000000-0000-7000-8000-000000000001', 'SCHEDULED', 'SUCCESS',
        '2030-03-10T06:00:00Z', '2030-03-10T06:00:05Z', 8, 7, 1);

INSERT INTO balance (id, account_id, balance_type, amount, currency, observed_at, sync_run_id)
VALUES ('0b000000-0000-7000-8000-000000000001', '0a000000-0000-7000-8000-000000000001', 'XPCD', 1234.56, 'EUR',
        '2030-03-10T06:00:05Z', '05000000-0000-7000-8000-000000000001');

-- ==========================
-- CATEGORIES, one per kind (fixed ids, unlike the seeded ones)
-- ==========================
INSERT INTO category (id, name, parent_id, kind, created_at)
VALUES ('0ca00000-0000-7000-8000-000000000001', 'Courses', NULL, 'STANDARD', '2030-03-01T10:00:00Z'),
       ('0ca00000-0000-7000-8000-000000000002', 'Restaurants', NULL, 'STANDARD', '2030-03-01T10:00:00Z'),
       ('0ca00000-0000-7000-8000-000000000003', 'Logement', NULL, 'FIXED_CHARGE', '2030-03-01T10:00:00Z'),
       ('0ca00000-0000-7000-8000-000000000004', 'Abonnements', NULL, 'SUBSCRIPTION', '2030-03-01T10:00:00Z'),
       ('0ca00000-0000-7000-8000-000000000005', 'Virements internes', NULL, 'INTERNAL_TRANSFER', '2030-03-01T10:00:00Z'),
       ('0ca00000-0000-7000-8000-000000000006', 'Revenus', NULL, 'INCOME', '2030-03-01T10:00:00Z');

-- ==========================
-- RULES, on the normalized label
-- ==========================
INSERT INTO rule (id, name, priority, category_id, enabled, created_at)
VALUES ('0e000000-0000-7000-8000-000000000001', 'Fake market', 10, '0ca00000-0000-7000-8000-000000000001', true,
        '2030-03-01T10:00:00Z'),
       ('0e000000-0000-7000-8000-000000000002', 'Fake landlord', 20, '0ca00000-0000-7000-8000-000000000003', true,
        '2030-03-01T10:00:00Z'),
       ('0e000000-0000-7000-8000-000000000003', 'Fake employer', 30, '0ca00000-0000-7000-8000-000000000006', true,
        '2030-03-01T10:00:00Z');

INSERT INTO rule_condition (id, rule_id, field, operator, value)
VALUES ('0d000000-0000-7000-8000-000000000001', '0e000000-0000-7000-8000-000000000001', 'LABEL', 'CONTAINS', 'FAKE MARKET'),
       ('0d000000-0000-7000-8000-000000000002', '0e000000-0000-7000-8000-000000000002', 'LABEL', 'CONTAINS', 'FAKE LANDLORD'),
       ('0d000000-0000-7000-8000-000000000003', '0e000000-0000-7000-8000-000000000003', 'LABEL', 'CONTAINS', 'FAKE EMPLOYER'),
       ('0d000000-0000-7000-8000-000000000004', '0e000000-0000-7000-8000-000000000003', 'DIRECTION', 'EQUALS', 'CREDIT');

-- ==========================
-- TRANSACTIONS of the reference week, plus one the week before and one pending
-- ==========================
INSERT INTO bank_transaction (id, account_id, status, direction, amount, currency, booking_date, raw_label, label,
                              operation_type, entry_reference, sync_run_id, created_at)
VALUES ('07000000-0000-7000-8000-000000000001', '0a000000-0000-7000-8000-000000000001', 'BOOKED', 'DEBIT', 42.10,
        'EUR', '2030-03-04', 'ACHAT CB FAKE MARKET', 'ACHAT CB FAKE MARKET', 'ACHAT CB', 'fake-ref-001',
        '05000000-0000-7000-8000-000000000001', '2030-03-10T06:00:01Z'),
       ('07000000-0000-7000-8000-000000000002', '0a000000-0000-7000-8000-000000000001', 'BOOKED', 'DEBIT', 650.00,
        'EUR', '2030-03-05', 'PRELEVEMENT DE FAKE LANDLORD', 'PRELEVEMENT DE FAKE LANDLORD', 'PRELEVEMENT DE',
        'fake-ref-002', '05000000-0000-7000-8000-000000000001', '2030-03-10T06:00:01Z'),
       ('07000000-0000-7000-8000-000000000003', '0a000000-0000-7000-8000-000000000001', 'BOOKED', 'DEBIT', 23.00,
        'EUR', '2030-03-06', 'ACHAT CB FAKE BISTRO', 'ACHAT CB FAKE BISTRO', 'ACHAT CB', 'fake-ref-003',
        '05000000-0000-7000-8000-000000000001', '2030-03-10T06:00:01Z'),
       ('07000000-0000-7000-8000-000000000004', '0a000000-0000-7000-8000-000000000001', 'BOOKED', 'DEBIT', 300.00,
        'EUR', '2030-03-07', 'VIREMENT POUR FAKE SAVINGS', 'VIREMENT POUR FAKE SAVINGS', 'VIREMENT POUR',
        'fake-ref-004', '05000000-0000-7000-8000-000000000001', '2030-03-10T06:00:01Z'),
       ('07000000-0000-7000-8000-000000000005', '0a000000-0000-7000-8000-000000000001', 'BOOKED', 'CREDIT', 1800.00,
        'EUR', '2030-03-08', 'VIREMENT DE FAKE EMPLOYER', 'VIREMENT DE FAKE EMPLOYER', 'VIREMENT DE',
        'fake-ref-005', '05000000-0000-7000-8000-000000000001', '2030-03-10T06:00:01Z'),
       ('07000000-0000-7000-8000-000000000006', '0a000000-0000-7000-8000-000000000001', 'BOOKED', 'DEBIT', 12.50,
        'EUR', '2030-03-09', 'ACHAT CB FAKE KIOSK', 'ACHAT CB FAKE KIOSK', 'ACHAT CB', 'fake-ref-006',
        '05000000-0000-7000-8000-000000000001', '2030-03-10T06:00:01Z'),
       -- The week before the reference week.
       ('07000000-0000-7000-8000-000000000007', '0a000000-0000-7000-8000-000000000001', 'BOOKED', 'DEBIT', 99.00,
        'EUR', '2030-03-03', 'ACHAT CB FAKE MARKET', 'ACHAT CB FAKE MARKET', 'ACHAT CB', 'fake-ref-007',
        '05000000-0000-7000-8000-000000000001', '2030-03-10T06:00:01Z'),
       -- Pending: no reference, not counted in the recap.
       ('07000000-0000-7000-8000-000000000008', '0a000000-0000-7000-8000-000000000001', 'PENDING', 'DEBIT', 15.00,
        'EUR', '2030-03-10', 'ACHAT CB FAKE BAKERY', 'ACHAT CB FAKE BAKERY', 'ACHAT CB', NULL,
        '05000000-0000-7000-8000-000000000001', '2030-03-10T06:00:01Z');

-- ==========================
-- CATEGORIES ASSIGNED: by rule, by hand, and one transaction left uncategorized (fake-ref-006)
-- ==========================
INSERT INTO transaction_category (transaction_id, category_id, origin, rule_id, assigned_at)
VALUES ('07000000-0000-7000-8000-000000000001', '0ca00000-0000-7000-8000-000000000001', 'RULE',
        '0e000000-0000-7000-8000-000000000001', '2030-03-10T06:00:06Z'),
       ('07000000-0000-7000-8000-000000000002', '0ca00000-0000-7000-8000-000000000003', 'RULE',
        '0e000000-0000-7000-8000-000000000002', '2030-03-10T06:00:06Z'),
       ('07000000-0000-7000-8000-000000000003', '0ca00000-0000-7000-8000-000000000002', 'MANUAL', NULL,
        '2030-03-10T08:00:00Z'),
       ('07000000-0000-7000-8000-000000000004', '0ca00000-0000-7000-8000-000000000005', 'MANUAL', NULL,
        '2030-03-10T08:00:00Z'),
       ('07000000-0000-7000-8000-000000000005', '0ca00000-0000-7000-8000-000000000006', 'RULE',
        '0e000000-0000-7000-8000-000000000003', '2030-03-10T06:00:06Z'),
       ('07000000-0000-7000-8000-000000000007', '0ca00000-0000-7000-8000-000000000001', 'RULE',
        '0e000000-0000-7000-8000-000000000001', '2030-03-10T06:00:06Z');
