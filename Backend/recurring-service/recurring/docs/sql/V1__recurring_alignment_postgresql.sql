-- =============================================================================
-- recurring-service : migration d'alignement au cahier des charges (PostgreSQL)
-- Base cible : recurring_db (docker-compose.infra.yml, port hote 5445)
--
-- Contexte : ce script s'applique a une base creee par la version precedente du
-- service (colonnes recurring_id / scheduled_for, statuts PENDING/TRIGGERED/
-- COMPLETED). Pour une base neuve, laisser Hibernate (ddl-auto=update) creer
-- directement le schema cible ; lancer alors uniquement la section "schema neuf".
-- =============================================================================

-- 1) recurring_expenses : nouvelle colonne description
ALTER TABLE recurring_expenses
    ADD COLUMN IF NOT EXISTS description VARCHAR(255);

-- 2) recurring_occurrences : renommage des colonnes (FK + date planifiee)
ALTER TABLE recurring_occurrences RENAME COLUMN recurring_id TO recurring_expense_id;
ALTER TABLE recurring_occurrences RENAME COLUMN scheduled_for TO scheduled_date;

-- 3) recurring_occurrences : nouvelles colonnes amount + observations
ALTER TABLE recurring_occurrences
    ADD COLUMN IF NOT EXISTS amount NUMERIC(19, 2);
ALTER TABLE recurring_occurrences
    ADD COLUMN IF NOT EXISTS observations VARCHAR(500);

-- 4) Backfill du montant depuis la regle parente, puis passage en NOT NULL
UPDATE recurring_occurrences o
SET amount = r.amount
FROM recurring_expenses r
WHERE o.recurring_expense_id = r.id
  AND o.amount IS NULL;

ALTER TABLE recurring_occurrences ALTER COLUMN amount SET NOT NULL;

-- 5) Migration des valeurs de statut (ancien -> nouveau)
UPDATE recurring_occurrences SET status = 'PLANNED'   WHERE status = 'PENDING';
UPDATE recurring_occurrences SET status = 'CONFIRMED' WHERE status = 'TRIGGERED';
UPDATE recurring_occurrences SET status = 'CREATED'   WHERE status = 'COMPLETED';

-- 6) Nouvelle contrainte d'unicite (recurring_expense_id, scheduled_date)
ALTER TABLE recurring_occurrences DROP CONSTRAINT IF EXISTS uk_recurring_occurrence_date;
ALTER TABLE recurring_occurrences
    ADD CONSTRAINT uk_recurring_occurrence_date UNIQUE (recurring_expense_id, scheduled_date);

-- =============================================================================
-- Section "schema neuf" : DDL de reference (idempotent, base vide)
-- =============================================================================
CREATE TABLE IF NOT EXISTS recurring_expenses (
    id            UUID PRIMARY KEY,
    group_id      UUID         NOT NULL,
    payer_id      UUID         NOT NULL,
    title         VARCHAR(100) NOT NULL,
    description   VARCHAR(255),
    amount        NUMERIC(19, 2) NOT NULL,
    currency      VARCHAR(3)   NOT NULL DEFAULT 'TND',
    split_type    VARCHAR(255) NOT NULL,
    frequency     VARCHAR(255) NOT NULL,
    next_due_date DATE         NOT NULL,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL
);

CREATE TABLE IF NOT EXISTS recurring_occurrences (
    id                  UUID PRIMARY KEY,
    recurring_expense_id UUID         NOT NULL REFERENCES recurring_expenses (id),
    scheduled_date      DATE          NOT NULL,
    amount              NUMERIC(19, 2) NOT NULL,
    status              VARCHAR(255)  NOT NULL,
    expense_id          VARCHAR(255),
    observations        VARCHAR(500),
    notified_at         TIMESTAMPTZ,
    triggered_at        TIMESTAMPTZ,
    CONSTRAINT uk_recurring_occurrence_date UNIQUE (recurring_expense_id, scheduled_date)
);

CREATE INDEX IF NOT EXISTS idx_recurring_occurrences_rule
    ON recurring_occurrences (recurring_expense_id);
