-- Settlement-Service schema (MariaDB 10.7+ for the native UUID type)
CREATE DATABASE IF NOT EXISTS settlement_db
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE settlement_db;

CREATE TABLE IF NOT EXISTS debt (
  id               BIGINT AUTO_INCREMENT PRIMARY KEY,
  group_id         UUID          NOT NULL,   -- account-service group id
  expense_id       VARCHAR(64)   NULL,       -- expense-service id (MongoDB)
  creditor_id      UUID          NOT NULL,   -- SplitPay user id
  debtor_id        UUID          NOT NULL,
  original_amount  DECIMAL(12,3) NOT NULL,
  remaining_amount DECIMAL(12,3) NOT NULL,
  currency         CHAR(3)       NOT NULL DEFAULT 'TND',
  description      VARCHAR(255),
  due_date         DATE          NOT NULL,
  status           VARCHAR(20)   NOT NULL,
  created_at       DATETIME(6)   NOT NULL,
  settled_at       DATETIME(6)   NULL,
  version          BIGINT        NOT NULL DEFAULT 0,
  CONSTRAINT chk_debt_amounts CHECK (original_amount > 0
      AND remaining_amount >= 0 AND remaining_amount <= original_amount),
  CONSTRAINT chk_debt_parties CHECK (creditor_id <> debtor_id),
  CONSTRAINT uq_debt_expense UNIQUE (expense_id, debtor_id, creditor_id),
  INDEX idx_debt_group (group_id),
  INDEX idx_debt_debtor (debtor_id, status),
  INDEX idx_debt_creditor (creditor_id, status),
  INDEX idx_debt_due (status, due_date)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS repayment (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  debt_id         BIGINT        NOT NULL,
  payer_id        UUID          NOT NULL,
  amount          DECIMAL(12,3) NOT NULL,
  payment_date    DATETIME(6)   NOT NULL,
  payment_method  VARCHAR(20)   NOT NULL,
  transaction_id  VARCHAR(64)   NULL,
  status          VARCHAR(20)   NOT NULL,
  failure_reason  VARCHAR(255)  NULL,
  idempotency_key VARCHAR(64)   NOT NULL,
  created_at      DATETIME(6)   NOT NULL,
  CONSTRAINT fk_repayment_debt FOREIGN KEY (debt_id) REFERENCES debt(id),
  CONSTRAINT chk_repayment_amount CHECK (amount > 0),
  CONSTRAINT uq_repayment_idem UNIQUE (idempotency_key),
  CONSTRAINT uq_repayment_tx UNIQUE (transaction_id),
  INDEX idx_repayment_debt (debt_id, status)
) ENGINE=InnoDB;

-- Phase 1: if Hibernate created the tables first (ddl-auto: update), add the CHECK constraints by hand
-- (the entities declare them with @Check, so a fresh database already has them; these are idempotent-safe to skip):
-- ALTER TABLE debt ADD CONSTRAINT chk_debt_amounts CHECK (original_amount > 0 AND remaining_amount >= 0 AND remaining_amount <= original_amount);
-- ALTER TABLE debt ADD CONSTRAINT chk_debt_parties CHECK (creditor_id <> debtor_id);
-- ALTER TABLE repayment ADD CONSTRAINT chk_repayment_amount CHECK (amount > 0);

-- Database user expected by application.yml (run as root if you installed MariaDB without Docker):
-- CREATE USER IF NOT EXISTS 'settlement'@'%' IDENTIFIED BY 'settlement';
-- CREATE USER IF NOT EXISTS 'settlement'@'localhost' IDENTIFIED BY 'settlement';
-- GRANT ALL PRIVILEGES ON settlement_db.* TO 'settlement'@'%';
-- GRANT ALL PRIVILEGES ON settlement_db.* TO 'settlement'@'localhost';
-- FLUSH PRIVILEGES;
