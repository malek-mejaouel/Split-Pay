-- Schema cible pour budget-service (PostgreSQL, base budget_db)
-- Deux entites : Budget et BudgetCategory (relation 1-N).
-- group_id et created_by sont des references externes (user-service) : pas de FK.
-- Le script est idempotent (IF NOT EXISTS) : il est rejoue a chaque demarrage.

CREATE TABLE IF NOT EXISTS budgets (
    id                      UUID           NOT NULL,
    group_id                UUID           NOT NULL, -- reference externe (groupe, user-service)
    created_by              UUID           NOT NULL, -- reference externe (utilisateur, claim JWT)
    name                    VARCHAR(100)   NOT NULL,
    total_amount            NUMERIC(19, 2) NOT NULL,
    start_date              DATE           NOT NULL,
    end_date                DATE           NOT NULL,
    status                  VARCHAR(20)    NOT NULL DEFAULT 'ACTIVE',
    alert_threshold_percent INTEGER        NOT NULL DEFAULT 80,
    created_at              TIMESTAMPTZ    NOT NULL DEFAULT now(),

    CONSTRAINT pk_budgets PRIMARY KEY (id),
    CONSTRAINT ck_budgets_total_amount CHECK (total_amount > 0),
    CONSTRAINT ck_budgets_period CHECK (end_date >= start_date),
    CONSTRAINT ck_budgets_status CHECK (status IN ('ACTIVE', 'CLOSED', 'CANCELLED')),
    CONSTRAINT ck_budgets_threshold CHECK (alert_threshold_percent BETWEEN 1 AND 100)
);

CREATE INDEX IF NOT EXISTS idx_budgets_group_status
    ON budgets (group_id, status);

CREATE TABLE IF NOT EXISTS budget_categories (
    id                 UUID           NOT NULL,
    budget_id          UUID           NOT NULL,
    category_name      VARCHAR(100)   NOT NULL,
    allocated_amount   NUMERIC(19, 2) NOT NULL,
    spent_amount       NUMERIC(19, 2) NOT NULL DEFAULT 0, -- cumul tenu a jour par expense.created / expense.cancelled
    description        VARCHAR(255),
    threshold_notified BOOLEAN        NOT NULL DEFAULT FALSE,

    CONSTRAINT pk_budget_categories PRIMARY KEY (id),
    CONSTRAINT fk_budget_categories_budget
        FOREIGN KEY (budget_id) REFERENCES budgets (id) ON DELETE CASCADE,
    CONSTRAINT ck_budget_categories_allocated CHECK (allocated_amount > 0),
    CONSTRAINT ck_budget_categories_spent CHECK (spent_amount >= 0)
);

-- Un nom de categorie par budget (casse ignoree).
CREATE UNIQUE INDEX IF NOT EXISTS uk_budget_categories_name
    ON budget_categories (budget_id, LOWER(category_name));

-- Idempotence des evenements RabbitMQ consommes (expense.created / expense.cancelled) :
-- un event_id deja present est ignore, ce qui rend les redeliveries inoffensives.
CREATE TABLE IF NOT EXISTS processed_events (
    event_id     UUID        NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_processed_events PRIMARY KEY (event_id)
);

-- ===== Wallet =====
-- user_id and counterparty_id are external references (account-service): no foreign key.

CREATE TABLE IF NOT EXISTS wallets (
    id         UUID           NOT NULL,
    user_id    UUID           NOT NULL,
    balance    NUMERIC(19, 3) NOT NULL DEFAULT 0,
    currency   VARCHAR(3)     NOT NULL DEFAULT 'TND',
    created_at TIMESTAMPTZ    NOT NULL DEFAULT now(),

    CONSTRAINT pk_wallets PRIMARY KEY (id),
    CONSTRAINT uk_wallets_user UNIQUE (user_id),
    CONSTRAINT ck_wallets_balance CHECK (balance >= 0)
);

CREATE TABLE IF NOT EXISTS wallet_transactions (
    id              UUID           NOT NULL,
    wallet_id       UUID           NOT NULL,
    user_id         UUID           NOT NULL,
    direction       VARCHAR(3)     NOT NULL,
    type            VARCHAR(20)    NOT NULL,
    amount          NUMERIC(19, 3) NOT NULL,
    balance_after   NUMERIC(19, 3) NOT NULL,
    currency        VARCHAR(3)     NOT NULL,
    title           VARCHAR(255)   NOT NULL,
    note            VARCHAR(255),
    counterparty_id UUID,
    reference       VARCHAR(100),
    idempotency_key VARCHAR(100),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),

    CONSTRAINT pk_wallet_transactions PRIMARY KEY (id),
    CONSTRAINT fk_wallet_transactions_wallet FOREIGN KEY (wallet_id) REFERENCES wallets (id),
    CONSTRAINT ck_wallet_transactions_amount CHECK (amount > 0),
    CONSTRAINT ck_wallet_transactions_direction CHECK (direction IN ('IN', 'OUT'))
);

CREATE INDEX IF NOT EXISTS idx_wallet_transactions_wallet_date
    ON wallet_transactions (wallet_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_wallet_transactions_reference
    ON wallet_transactions (reference);

-- The same request sent twice moves the money once.
CREATE UNIQUE INDEX IF NOT EXISTS uk_wallet_transactions_idempotency
    ON wallet_transactions (wallet_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

-- Events already handled by the wallet. Separate from processed_events: budgets and wallet both read the
-- expense events, and each must handle them once.
CREATE TABLE IF NOT EXISTS wallet_processed_events (
    event_id     UUID        NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_wallet_processed_events PRIMARY KEY (event_id)
);
