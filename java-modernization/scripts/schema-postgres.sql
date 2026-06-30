-- Aurora Bank - PostgreSQL schema + seed data (mirrors schema-oracle.sql)

DROP TABLE IF EXISTS ledger_entry;
DROP TABLE IF EXISTS transfer;
DROP TABLE IF EXISTS account;
DROP TABLE IF EXISTS customer;

CREATE TABLE customer (
    customer_id  BIGSERIAL    PRIMARY KEY,
    full_name    VARCHAR(200) NOT NULL,
    email        VARCHAR(200),
    status       VARCHAR(20)  NOT NULL
);

CREATE TABLE account (
    account_id      BIGSERIAL     PRIMARY KEY,
    account_number  VARCHAR(40)   NOT NULL,
    customer_id     BIGINT        NOT NULL REFERENCES customer(customer_id),
    account_type    VARCHAR(20)   NOT NULL,
    currency        VARCHAR(3)    NOT NULL,
    balance         DOUBLE PRECISION NOT NULL,
    status          VARCHAR(20)   NOT NULL,
    opened_at       TIMESTAMP     NOT NULL
);

CREATE TABLE ledger_entry (
    entry_id     BIGSERIAL     PRIMARY KEY,
    account_id   BIGINT        NOT NULL REFERENCES account(account_id),
    entry_type   VARCHAR(10)   NOT NULL,
    amount       DOUBLE PRECISION NOT NULL,
    description  VARCHAR(400),
    posted_at    TIMESTAMP     NOT NULL
);

CREATE TABLE transfer (
    transfer_id      BIGSERIAL     PRIMARY KEY,
    reference        VARCHAR(60)   NOT NULL,
    from_account_id  BIGINT        NOT NULL,
    to_account_id    BIGINT        NOT NULL,
    amount           DOUBLE PRECISION NOT NULL,
    status           VARCHAR(20)   NOT NULL,
    created_at       TIMESTAMP     NOT NULL
);

-- Override the serial sequences so that hand-inserted IDs (1-x) don't collide
-- with future auto-generated ones.
ALTER SEQUENCE customer_customer_id_seq  RESTART WITH 1000;
ALTER SEQUENCE account_account_id_seq   RESTART WITH 1000;
ALTER SEQUENCE ledger_entry_entry_id_seq RESTART WITH 1000;
ALTER SEQUENCE transfer_transfer_id_seq  RESTART WITH 1000;

-- ---- Seed data ---------------------------------------------------------------

INSERT INTO customer (customer_id, full_name, email, status)
    OVERRIDING SYSTEM VALUE
    VALUES (1, 'Anna Schmidt',   'anna.schmidt@example.com',  'ACTIVE'),
           (2, 'Marco Rossi',    'marco.rossi@example.com',   'ACTIVE'),
           (3, 'Sophie Laurent', 'sophie.laurent@example.com','ACTIVE');

INSERT INTO account (account_id, account_number, customer_id, account_type, currency, balance, status, opened_at)
    OVERRIDING SYSTEM VALUE
    VALUES (10, 'ACC-1001', 1, 'CHECKING', 'EUR', 2500.00,  'ACTIVE', '2021-03-01 09:00:00'),
           (11, 'ACC-1002', 1, 'SAVINGS',  'EUR', 18000.00, 'ACTIVE', '2021-03-01 09:05:00'),
           (12, 'ACC-2001', 2, 'CHECKING', 'EUR', 540.50,   'ACTIVE', '2022-07-12 14:30:00'),
           (13, 'ACC-3001', 3, 'SAVINGS',  'EUR', 75.00,    'FROZEN', '2023-01-20 11:15:00');

INSERT INTO ledger_entry (entry_id, account_id, entry_type, amount, description, posted_at)
    OVERRIDING SYSTEM VALUE
    VALUES (100, 10, 'CREDIT', 2500.00,  'Opening deposit', '2021-03-01 09:00:00'),
           (101, 11, 'CREDIT', 18000.00, 'Opening deposit', '2021-03-01 09:05:00');

INSERT INTO transfer (transfer_id, reference, from_account_id, to_account_id, amount, status, created_at)
    OVERRIDING SYSTEM VALUE
    VALUES (500, 'TRF-SEED-1', 11, 10, 500.00, 'POSTED', '2024-02-10 10:00:00');
