-- PRD-002: membership plans, members, and memberships (a member on a plan for a date range).
-- Every table carries gym_id and an index that starts with gym_id (ARCHITECTURE.md §4, multi-tenancy).

CREATE TABLE plans (
    id              UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_plans PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    gym_id          UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_plans_gym REFERENCES gyms (id),
    name            NVARCHAR(40)     NOT NULL,
    duration_count  SMALLINT         NOT NULL,
    duration_unit   NVARCHAR(10)     NOT NULL,
    price_minor     BIGINT           NOT NULL,          -- paise: ₹1,200 = 120000
    archived        BIT              NOT NULL CONSTRAINT df_plans_archived DEFAULT 0,
    created_at      DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_plans_created_at DEFAULT SYSUTCDATETIME(),
    updated_at      DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_plans_updated_at DEFAULT SYSUTCDATETIME(),
    version         INT              NOT NULL CONSTRAINT df_plans_version DEFAULT 0,
    -- 1–365 days or 1–24 months (grill Q2); ₹0 – ₹10,00,000 (grill Q12)
    CONSTRAINT ck_plans_duration CHECK ((duration_unit = 'DAYS' AND duration_count BETWEEN 1 AND 365)
                                     OR (duration_unit = 'MONTHS' AND duration_count BETWEEN 1 AND 24)),
    CONSTRAINT ck_plans_price CHECK (price_minor BETWEEN 0 AND 100000000)
);
CREATE INDEX ix_plans_gym ON plans (gym_id);
-- A name is unique among a gym's active plans only; archived plans may reuse it (grill Q12).
CREATE UNIQUE INDEX ux_plans_gym_name ON plans (gym_id, name) WHERE archived = 0;

CREATE TABLE members (
    id              UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_members PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    gym_id          UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_members_gym REFERENCES gyms (id),
    name            NVARCHAR(60)     NOT NULL,
    phone           NVARCHAR(16)     NOT NULL,          -- E.164, e.g. +919876543210
    gender          NVARCHAR(12)     NULL CONSTRAINT ck_members_gender CHECK (gender IN ('MALE', 'FEMALE', 'OTHER', 'UNSPECIFIED')),
    date_of_birth   DATE             NULL,
    emergency_phone NVARCHAR(16)     NULL,
    notes           NVARCHAR(500)    NULL,
    archived        BIT              NOT NULL CONSTRAINT df_members_archived DEFAULT 0,
    created_at      DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_members_created_at DEFAULT SYSUTCDATETIME(),
    updated_at      DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_members_updated_at DEFAULT SYSUTCDATETIME(),
    version         INT              NOT NULL CONSTRAINT df_members_version DEFAULT 0
);
-- One member per phone per gym, archived members included (grill Q6).
CREATE UNIQUE INDEX ux_members_gym_phone ON members (gym_id, phone);
-- Serves the member list: "this gym's non-archived members, by name".
CREATE INDEX ix_members_gym_name ON members (gym_id, archived, name);

CREATE TABLE memberships (
    id              UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_memberships PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    gym_id          UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_memberships_gym REFERENCES gyms (id),
    member_id       UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_memberships_member REFERENCES members (id),
    plan_id         UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_memberships_plan REFERENCES plans (id),
    -- Copies of the plan at the time of joining, so editing the plan never rewrites history (grill Q3).
    plan_name       NVARCHAR(40)     NOT NULL,
    duration_count  SMALLINT         NOT NULL,
    duration_unit   NVARCHAR(10)     NOT NULL,
    price_minor     BIGINT           NOT NULL,
    start_date      DATE             NOT NULL,          -- gym's local date (Asia/Kolkata)
    end_date        DATE             NOT NULL,          -- inclusive
    created_by      UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_memberships_staff REFERENCES staff (id),
    created_at      DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_memberships_created_at DEFAULT SYSUTCDATETIME(),
    CONSTRAINT ck_memberships_dates CHECK (end_date >= start_date)
);
-- Serves "this member's latest membership" (TOP 1 ... ORDER BY end_date DESC) for every status lookup.
CREATE INDEX ix_memberships_gym_member_end ON memberships (gym_id, member_id, end_date DESC);
