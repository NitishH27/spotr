-- PRD-005: each gym's secret check-in code (inside the QR poster), and members' daily check-ins.

-- 1) add the column empty, 2) give every existing gym a random code, 3) then make it required and unique.
ALTER TABLE gyms ADD checkin_code NVARCHAR(16) NULL;
GO
-- NEWID() is a fresh random GUID per row; its first 10 hex characters make a hard-to-guess code.
UPDATE gyms SET checkin_code = LOWER(LEFT(REPLACE(CONVERT(NVARCHAR(36), NEWID()), '-', ''), 10)) WHERE checkin_code IS NULL;
GO
ALTER TABLE gyms ALTER COLUMN checkin_code NVARCHAR(16) NOT NULL;
CREATE UNIQUE INDEX ux_gyms_checkin_code ON gyms (checkin_code);
GO

CREATE TABLE check_ins (
    id             UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_check_ins PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    gym_id         UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_check_ins_gym REFERENCES gyms (id),
    member_id      UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_check_ins_member REFERENCES members (id),
    checked_in_on  DATE             NOT NULL,                 -- the gym's local date
    checked_in_at  DATETIMEOFFSET(3) NOT NULL,                -- exact moment, UTC
    source         NVARCHAR(10)     NOT NULL CONSTRAINT ck_check_ins_source CHECK (source IN ('MEMBER', 'STAFF')),
    recorded_by    UNIQUEIDENTIFIER NULL CONSTRAINT fk_check_ins_staff REFERENCES staff (id)   -- desk check-ins only
);
-- one check-in per member per day (PRD-005 Q2): the database refuses a second one even if two scans race
CREATE UNIQUE INDEX ux_check_ins_member_day ON check_ins (member_id, checked_in_on);
-- "today's check-ins at this gym" and monthly counts
CREATE INDEX ix_check_ins_gym_day ON check_ins (gym_id, checked_in_on);
