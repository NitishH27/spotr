-- PRD-006: trainers (a second staff role), trainer invites, PT packages and sessions, PT payments.

-- staff: allow TRAINER, add on/off and weekly shifts
ALTER TABLE staff DROP CONSTRAINT ck_staff_role;
ALTER TABLE staff ADD CONSTRAINT ck_staff_role CHECK (role IN ('OWNER', 'TRAINER'));
ALTER TABLE staff ADD
    active BIT NOT NULL CONSTRAINT df_staff_active DEFAULT 1,            -- turned off = can't sign in (Q4)
    shifts NVARCHAR(MAX) NULL CONSTRAINT ck_staff_shifts_json CHECK (shifts IS NULL OR ISJSON(shifts) = 1);  -- Q5
GO

CREATE TABLE trainer_invites (
    id          UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_trainer_invites PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    gym_id      UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_trainer_invites_gym REFERENCES gyms (id),
    name        NVARCHAR(50)     NOT NULL,
    phone       NVARCHAR(16)     NOT NULL,
    token_hash  CHAR(64)         NOT NULL,            -- SHA-256 of the link token; the token itself is never stored
    expires_at  DATETIMEOFFSET(3) NOT NULL,           -- 7 days (Q2)
    accepted_at DATETIMEOFFSET(3) NULL,               -- single use
    created_by  UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_trainer_invites_staff REFERENCES staff (id),
    created_at  DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_trainer_invites_created_at DEFAULT SYSUTCDATETIME()
);
CREATE UNIQUE INDEX ux_trainer_invites_token_hash ON trainer_invites (token_hash);
CREATE INDEX ix_trainer_invites_gym ON trainer_invites (gym_id);

CREATE TABLE pt_packages (
    id             UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_pt_packages PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    gym_id         UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_pt_packages_gym REFERENCES gyms (id),
    member_id      UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_pt_packages_member REFERENCES members (id),
    trainer_id     UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_pt_packages_trainer REFERENCES staff (id),
    sessions_total SMALLINT         NOT NULL CONSTRAINT ck_pt_packages_sessions CHECK (sessions_total BETWEEN 1 AND 200),
    price_minor    BIGINT           NOT NULL CONSTRAINT ck_pt_packages_price CHECK (price_minor BETWEEN 0 AND 100000000),
    start_date     DATE             NOT NULL,
    created_by     UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_pt_packages_created_by REFERENCES staff (id),
    created_at     DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_pt_packages_created_at DEFAULT SYSUTCDATETIME()
);
CREATE INDEX ix_pt_packages_gym_member ON pt_packages (gym_id, member_id);
CREATE INDEX ix_pt_packages_gym_trainer ON pt_packages (gym_id, trainer_id);

CREATE TABLE pt_sessions (
    id          UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_pt_sessions PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    gym_id      UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_pt_sessions_gym REFERENCES gyms (id),
    package_id  UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_pt_sessions_package REFERENCES pt_packages (id),
    session_on  DATE             NOT NULL,
    logged_by   UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_pt_sessions_staff REFERENCES staff (id),
    created_at  DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_pt_sessions_created_at DEFAULT SYSUTCDATETIME()
);
CREATE INDEX ix_pt_sessions_gym_package ON pt_sessions (gym_id, package_id);
GO

-- payments: a payment is now for a membership OR a PT package (Q11). SQL Server won't change a column's
-- NULL-ability while an index or foreign key uses it, so drop them, change it, and put them back.
DROP INDEX ix_payments_gym_membership ON payments;
ALTER TABLE payments DROP CONSTRAINT fk_payments_membership;
ALTER TABLE payments ALTER COLUMN membership_id UNIQUEIDENTIFIER NULL;
GO
ALTER TABLE payments ADD CONSTRAINT fk_payments_membership FOREIGN KEY (membership_id) REFERENCES memberships (id);
CREATE INDEX ix_payments_gym_membership ON payments (gym_id, membership_id);
ALTER TABLE payments ADD pt_package_id UNIQUEIDENTIFIER NULL CONSTRAINT fk_payments_pt_package REFERENCES pt_packages (id);
GO
ALTER TABLE payments ADD CONSTRAINT ck_payments_target
    CHECK ((membership_id IS NOT NULL AND pt_package_id IS NULL) OR (membership_id IS NULL AND pt_package_id IS NOT NULL));
CREATE INDEX ix_payments_gym_pt_package ON payments (gym_id, pt_package_id);
