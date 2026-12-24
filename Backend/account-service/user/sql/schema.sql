-- ============================================================================
--  SplitPay - account-service (MS1)   database schema
--  Database : account_db      (created by docker-compose.infra.yml)
--  Owner    : splitpay        (host port 5441)
--
--  This script is the SOURCE OF TRUTH for the schema.
--  The service runs with spring.jpa.hibernate.ddl-auto=validate : Hibernate
--  never creates or alters anything, it only checks that the entities match
--  exactly what is defined below (table names, column names, types, lengths).
--
--  Run it with:
--    psql -h localhost -p 5441 -U splitpay -d account_db -f sql/schema.sql
--
--  Voluntarily NOT used: PostgreSQL ENUM types and TEXT columns.
--  @Enumerated(EnumType.STRING) maps to varchar and String maps to varchar(n),
--  so native enum/text types would make schema validation fail.
-- ============================================================================


-- ---------------------------------------------------------------------------
--  OPTIONAL - start from scratch.  Uncomment only if you accept losing data.
-- ---------------------------------------------------------------------------
-- DROP TABLE IF EXISTS group_members, kyc_requests, groups, processed_events, users CASCADE;


-- ---------------------------------------------------------------------------
--  users : one row per Keycloak identity (login/passwords live in Keycloak)
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    id             uuid         PRIMARY KEY,
    keycloak_id    varchar(255) NOT NULL,
    email          varchar(255) NOT NULL,
    first_name     varchar(100) NOT NULL,
    last_name      varchar(100) NOT NULL,
    phone          varchar(30),
    status         varchar(20)  NOT NULL,
    kyc_status     varchar(20)  NOT NULL,
    wallet_created boolean      NOT NULL DEFAULT false,
    created_at     timestamptz  NOT NULL DEFAULT now(),
    updated_at     timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_keycloak_id UNIQUE (keycloak_id),
    CONSTRAINT uq_users_email       UNIQUE (email),
    CONSTRAINT ck_users_status      CHECK (status     IN ('ACTIVE', 'CLOSED')),
    CONSTRAINT ck_users_kyc_status  CHECK (kyc_status IN ('NONE', 'PENDING', 'VALIDATED', 'REJECTED'))
);


-- ---------------------------------------------------------------------------
--  kyc_requests : KYC submissions, validated or rejected by an ADMIN
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS kyc_requests (
    id               uuid         PRIMARY KEY,
    user_id          uuid         NOT NULL,
    document_type    varchar(30)  NOT NULL,
    document_number  varchar(100) NOT NULL,
    status           varchar(20)  NOT NULL,
    rejection_reason varchar(500),
    reviewed_by      uuid,
    reviewed_at      timestamptz,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT fk_kyc_user     FOREIGN KEY (user_id)     REFERENCES users (id),
    CONSTRAINT fk_kyc_reviewer FOREIGN KEY (reviewed_by) REFERENCES users (id),
    CONSTRAINT ck_kyc_status   CHECK (status IN ('PENDING', 'VALIDATED', 'REJECTED'))
);

CREATE INDEX IF NOT EXISTS idx_kyc_requests_user_id ON kyc_requests (user_id);
CREATE INDEX IF NOT EXISTS idx_kyc_requests_status  ON kyc_requests (status);


-- ---------------------------------------------------------------------------
--  groups : shared apartments ("colocations")
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS groups (
    id          uuid         PRIMARY KEY,
    name        varchar(150) NOT NULL,
    description varchar(500),
    owner_id    uuid         NOT NULL,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT fk_groups_owner FOREIGN KEY (owner_id) REFERENCES users (id)
);

CREATE INDEX IF NOT EXISTS idx_groups_owner_id ON groups (owner_id);


-- ---------------------------------------------------------------------------
--  group_members : membership of a user in a group
--  NOTE: rows are kept when a member leaves (status = LEFT), see member_removed.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS group_members (
    id        uuid        PRIMARY KEY,
    group_id  uuid        NOT NULL,
    user_id   uuid        NOT NULL,
    role      varchar(20) NOT NULL,
    status    varchar(20) NOT NULL,
    joined_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_gm_group      FOREIGN KEY (group_id) REFERENCES groups (id) ON DELETE CASCADE,
    CONSTRAINT fk_gm_user       FOREIGN KEY (user_id)  REFERENCES users (id),
    CONSTRAINT uq_gm_group_user UNIQUE (group_id, user_id),
    CONSTRAINT ck_gm_role       CHECK (role   IN ('OWNER', 'MEMBER')),
    CONSTRAINT ck_gm_status     CHECK (status IN ('PENDING', 'ACTIVE', 'LEFT'))
);

-- Databases created before join requests existed only allow ACTIVE and LEFT.
ALTER TABLE group_members DROP CONSTRAINT IF EXISTS ck_gm_status;
ALTER TABLE group_members ADD CONSTRAINT ck_gm_status CHECK (status IN ('PENDING', 'ACTIVE', 'LEFT'));

CREATE INDEX IF NOT EXISTS idx_group_members_user_id ON group_members (user_id);


-- ---------------------------------------------------------------------------
--  processed_events : consumer idempotency (one row per already handled event)
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS processed_events (
    event_id     uuid        PRIMARY KEY,
    processed_at timestamptz NOT NULL DEFAULT now()
);


-- ============================================================================
--  DEV SEED - the 4 identities accepted by the dev profile (X-Dev-User header).
--  Re-runnable : ON CONFLICT (keycloak_id) DO NOTHING.
--  These exact UUIDs are the ones used in the Swagger examples / TESTING.md.
-- ============================================================================
INSERT INTO users (id, keycloak_id, email, first_name, last_name, phone, status, kyc_status, wallet_created)
VALUES
    ('11111111-1111-1111-1111-111111111111', 'dev-alice', 'alice@splitpay.tn', 'Alice', 'Moreau',   '+216 20 111 111', 'ACTIVE', 'NONE',      false),
    ('22222222-2222-2222-2222-222222222222', 'dev-bob',   'bob@splitpay.tn',   'Bob',   'Nguyen',   '+216 20 222 222', 'ACTIVE', 'NONE',      false),
    ('33333333-3333-3333-3333-333333333333', 'dev-chloe', 'chloe@splitpay.tn', 'Chloe', 'Ben Ali',  '+216 20 333 333', 'ACTIVE', 'NONE',      false),
    ('44444444-4444-4444-4444-444444444444', 'dev-admin', 'admin@splitpay.tn', 'Amine', 'Gharbi',   '+216 20 444 444', 'ACTIVE', 'VALIDATED', false)
ON CONFLICT (keycloak_id) DO NOTHING;
