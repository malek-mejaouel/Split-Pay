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
