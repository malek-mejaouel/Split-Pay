-- Schema cible pour savings-service (PostgreSQL)
-- Deux entites uniquement : SavingsGoal et SavingsContribution.
-- Les soldes et mouvements d'argent relevent du Wallet Service.

CREATE TABLE IF NOT EXISTS savings_goals (
    id             UUID           NOT NULL,
    user_id        UUID           NOT NULL, -- reference externe, pas de FK vers User
    name           VARCHAR(100)   NOT NULL,
    description    TEXT,
    target_amount  NUMERIC(19, 2) NOT NULL,
    deadline       DATE,
    status         VARCHAR(20)    NOT NULL DEFAULT 'IN_PROGRESS',
    created_at     TIMESTAMP(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_savings_goals PRIMARY KEY (id),
    CONSTRAINT ck_savings_goals_target_amount CHECK (target_amount > 0),
    CONSTRAINT ck_savings_goals_status
        CHECK (status IN ('IN_PROGRESS', 'REACHED', 'CANCELLED'))
);

-- Unicite du nom d'objectif par utilisateur (casse ignoree).
CREATE UNIQUE INDEX IF NOT EXISTS uk_savings_goals_user_name
    ON savings_goals (user_id, LOWER(name));

CREATE INDEX IF NOT EXISTS idx_savings_goals_user_status
    ON savings_goals (user_id, status);

CREATE TABLE IF NOT EXISTS savings_contributions (
    id                UUID           NOT NULL,
    goal_id           UUID           NOT NULL,
    amount            NUMERIC(19, 2) NOT NULL,
    contribution_date DATE           NOT NULL DEFAULT CURRENT_DATE,
    transaction_id    UUID, -- nullable tant que la transaction Wallet n'est pas confirmee
    description       TEXT,
    status            VARCHAR(20)    NOT NULL DEFAULT 'PENDING',

    CONSTRAINT pk_savings_contributions PRIMARY KEY (id),
    CONSTRAINT fk_savings_contributions_goal
        FOREIGN KEY (goal_id) REFERENCES savings_goals (id) ON DELETE RESTRICT,
    CONSTRAINT ck_savings_contributions_amount CHECK (amount > 0),
    CONSTRAINT ck_savings_contributions_status
        CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED', 'CANCELLED'))
);

CREATE INDEX IF NOT EXISTS idx_savings_contributions_goal_date
    ON savings_contributions (goal_id, contribution_date);

CREATE INDEX IF NOT EXISTS idx_savings_contributions_status
    ON savings_contributions (status);

-- Evite de comptabiliser deux fois la meme transaction Wallet.
CREATE UNIQUE INDEX IF NOT EXISTS uk_savings_contributions_transaction
    ON savings_contributions (transaction_id)
    WHERE transaction_id IS NOT NULL;

-- Idempotence des evenements RabbitMQ consommes (ex. user.registered publie par
-- le user-service) : un event_id deja present est ignore, ce qui rend les
-- redeliveries inoffensives. Meme table cote user-service.
CREATE TABLE IF NOT EXISTS processed_events (
    event_id     UUID        NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_processed_events PRIMARY KEY (event_id)
);
