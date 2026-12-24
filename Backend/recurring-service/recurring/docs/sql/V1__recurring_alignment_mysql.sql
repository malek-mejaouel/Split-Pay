-- =============================================================================
-- recurring-service : migration d'alignement au cahier des charges (MySQL)
-- Base cible : recurring_db (docker-compose.infra.yml, MySQL, port hote 3308)
--
-- Contexte : ce script s'applique a une base creee par la version precedente du
-- service (colonnes recurring_id / scheduled_for, statuts PENDING/TRIGGERED/
-- COMPLETED). Pour une base neuve, laisser Hibernate (ddl-auto=update) creer
-- directement le schema cible ; lancer alors uniquement la section "schema neuf".
-- Requiert MySQL 8.0+ ou MariaDB 10.5.2+ (syntaxe RENAME COLUMN).
-- =============================================================================

-- 1) recurring_expenses : nouvelle colonne description
ALTER TABLE recurring_expenses
    ADD COLUMN description VARCHAR(255);

-- 2) recurring_occurrences : renommage des colonnes (FK + date planifiee)
ALTER TABLE recurring_occurrences RENAME COLUMN recurring_id TO recurring_expense_id;
ALTER TABLE recurring_occurrences RENAME COLUMN scheduled_for TO scheduled_date;

-- 3) recurring_occurrences : nouvelles colonnes amount + observations
ALTER TABLE recurring_occurrences
    ADD COLUMN amount DECIMAL(19, 2) NULL;
ALTER TABLE recurring_occurrences
    ADD COLUMN observations VARCHAR(500) NULL;

-- 4) Backfill du montant depuis la regle parente, puis passage en NOT NULL
UPDATE recurring_occurrences o
    JOIN recurring_expenses r ON o.recurring_expense_id = r.id
SET o.amount = r.amount
WHERE o.amount IS NULL;

ALTER TABLE recurring_occurrences MODIFY COLUMN amount DECIMAL(19, 2) NOT NULL;

-- 5) Migration des valeurs de statut (ancien -> nouveau)
UPDATE recurring_occurrences SET status = 'PLANNED'   WHERE status = 'PENDING';
UPDATE recurring_occurrences SET status = 'CONFIRMED' WHERE status = 'TRIGGERED';
UPDATE recurring_occurrences SET status = 'CREATED'   WHERE status = 'COMPLETED';

-- 6) Nouvelle contrainte d'unicite (recurring_expense_id, scheduled_date)
ALTER TABLE recurring_occurrences DROP INDEX uk_recurring_occurrence_date;
ALTER TABLE recurring_occurrences
    ADD CONSTRAINT uk_recurring_occurrence_date UNIQUE (recurring_expense_id, scheduled_date);

-- =============================================================================
-- Section "schema neuf" : DDL de reference (base vide)
-- =============================================================================
CREATE TABLE IF NOT EXISTS recurring_expenses (
    id            BINARY(16)     NOT NULL,
    group_id      BINARY(16)     NOT NULL,
    payer_id      BINARY(16)     NOT NULL,
    title         VARCHAR(100)   NOT NULL,
    description   VARCHAR(255),
    amount        DECIMAL(19, 2) NOT NULL,
    currency      VARCHAR(3)     NOT NULL DEFAULT 'TND',
    split_type    VARCHAR(255)   NOT NULL,
    frequency     VARCHAR(255)   NOT NULL,
    next_due_date DATE           NOT NULL,
    active        BIT            NOT NULL DEFAULT b'1',
    created_at    DATETIME(6)    NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS recurring_occurrences (
    id                   BINARY(16)     NOT NULL,
    recurring_expense_id BINARY(16)     NOT NULL,
    scheduled_date       DATE           NOT NULL,
    amount               DECIMAL(19, 2) NOT NULL,
    status               VARCHAR(255)   NOT NULL,
    expense_id           VARCHAR(255),
    observations         VARCHAR(500),
    notified_at          DATETIME(6),
    triggered_at         DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_recurring_occurrence_date UNIQUE (recurring_expense_id, scheduled_date),
    CONSTRAINT fk_recurring_occurrence_rule
        FOREIGN KEY (recurring_expense_id) REFERENCES recurring_expenses (id)
);
