-- Migration depuis l'ancien modele savings_accounts/savings_goals/round_ups.
-- Faire une sauvegarde avant execution. Les anciennes tables sont renommees,
-- jamais supprimees; les objectifs sans compte correspondant restent archivees.
BEGIN;

ALTER TABLE savings_goals RENAME TO savings_goals_legacy;
ALTER TABLE savings_accounts RENAME TO savings_accounts_legacy;
ALTER TABLE round_ups RENAME TO round_ups_legacy;

ALTER TABLE savings_goals_legacy
    RENAME CONSTRAINT pk_savings_goals TO pk_savings_goals_legacy;
ALTER INDEX IF EXISTS idx_savings_goals_account_status
    RENAME TO idx_savings_goals_account_status_legacy;

CREATE TABLE savings_goals (
    id             UUID           NOT NULL,
    user_id        UUID           NOT NULL,
    name           VARCHAR(50)    NOT NULL,
    description    VARCHAR(1000),
    target_amount  NUMERIC(19, 2) NOT NULL,
    deadline       DATE,
    status         VARCHAR(20)    NOT NULL DEFAULT 'IN_PROGRESS',
    created_at     TIMESTAMP(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_savings_goals PRIMARY KEY (id),
    CONSTRAINT ck_savings_goals_target_amount CHECK (target_amount > 0),
    CONSTRAINT ck_savings_goals_status
        CHECK (status IN ('IN_PROGRESS', 'REACHED', 'CANCELLED'))
);

CREATE UNIQUE INDEX uk_savings_goals_user_name
    ON savings_goals (user_id, LOWER(name));
CREATE INDEX idx_savings_goals_user_status
    ON savings_goals (user_id, status);

INSERT INTO savings_goals (id, user_id, name, description, target_amount, deadline, status, created_at)
SELECT g.id,
       a.user_id,
       g.name,
       NULL,
       g.target_amount,
       g.deadline,
       g.status,
       CURRENT_TIMESTAMP
FROM savings_goals_legacy g
JOIN savings_accounts_legacy a ON a.id = g.account_id;

CREATE TABLE savings_contributions (
    id                UUID           NOT NULL,
    goal_id           UUID           NOT NULL,
    amount            NUMERIC(19, 2) NOT NULL,
    contribution_date DATE           NOT NULL DEFAULT CURRENT_DATE,
    transaction_id    UUID,
    description       VARCHAR(1000),
    status            VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    CONSTRAINT pk_savings_contributions PRIMARY KEY (id),
    CONSTRAINT fk_savings_contributions_goal
        FOREIGN KEY (goal_id) REFERENCES savings_goals (id) ON DELETE RESTRICT,
    CONSTRAINT uk_savings_contributions_transaction UNIQUE (transaction_id),
    CONSTRAINT ck_savings_contributions_amount CHECK (amount > 0),
    CONSTRAINT ck_savings_contributions_status
        CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED', 'CANCELLED'))
);

CREATE INDEX idx_savings_contributions_goal_date
    ON savings_contributions (goal_id, contribution_date);
CREATE INDEX idx_savings_contributions_status
    ON savings_contributions (status);

-- Preserve la progression historique, qui n'avait pas de journal de contributions.
INSERT INTO savings_contributions (
    id, goal_id, amount, contribution_date, transaction_id, description, status
)
SELECT gen_random_uuid(),
       id,
       current_amount,
       CURRENT_DATE,
       NULL,
       'Contribution migree depuis le montant cumule de l ancien objectif.',
       'COMPLETED'
FROM savings_goals_legacy
WHERE current_amount > 0
  AND EXISTS (SELECT 1 FROM savings_goals WHERE savings_goals.id = savings_goals_legacy.id);

COMMIT;
