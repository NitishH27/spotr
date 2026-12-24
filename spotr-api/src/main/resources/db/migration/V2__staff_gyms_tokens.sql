-- PRD-001: owners (staff), their gym, and refresh tokens for staying signed in.
-- SQL Server types follow docs/ARCHITECTURE.md §4.

CREATE TABLE gyms (
    id             UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_gyms PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    name           NVARCHAR(60)     NOT NULL,
    slug           NVARCHAR(40)     NOT NULL,
    address_line   NVARCHAR(120)    NOT NULL,
    area           NVARCHAR(80)     NULL,
    city           NVARCHAR(60)     NOT NULL,
    pincode        CHAR(6)          NOT NULL,
    upi_id         NVARCHAR(100)    NULL,          -- optional at setup (grill Q4)
    contact_phone  NVARCHAR(16)     NOT NULL,      -- E.164, e.g. +919876543210
    timezone       NVARCHAR(40)     NOT NULL CONSTRAINT df_gyms_timezone DEFAULT 'Asia/Kolkata',
    opening_hours  NVARCHAR(MAX)    NOT NULL CONSTRAINT ck_gyms_opening_hours_json CHECK (ISJSON(opening_hours) = 1),
    created_at     DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_gyms_created_at DEFAULT SYSUTCDATETIME(),
    updated_at     DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_gyms_updated_at DEFAULT SYSUTCDATETIME(),
    version        INT              NOT NULL CONSTRAINT df_gyms_version DEFAULT 0
);
CREATE UNIQUE INDEX ux_gyms_slug ON gyms (slug);

CREATE TABLE staff (
    id             UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_staff PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    gym_id         UNIQUEIDENTIFIER NULL CONSTRAINT fk_staff_gym REFERENCES gyms (id),  -- null until gym setup
    name           NVARCHAR(50)     NOT NULL,
    email          NVARCHAR(254)    NOT NULL,      -- stored lowercase; collation is case-insensitive anyway
    phone          NVARCHAR(16)     NOT NULL,      -- E.164; contact detail only (grill Q2a)
    password_hash  NVARCHAR(100)    NOT NULL,      -- BCrypt
    role           NVARCHAR(20)     NOT NULL CONSTRAINT ck_staff_role CHECK (role IN ('OWNER')),
    created_at     DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_staff_created_at DEFAULT SYSUTCDATETIME(),
    updated_at     DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_staff_updated_at DEFAULT SYSUTCDATETIME()
);
CREATE UNIQUE INDEX ux_staff_email ON staff (email);
CREATE UNIQUE INDEX ux_staff_phone ON staff (phone);   -- grill Q11
CREATE INDEX ix_staff_gym_id ON staff (gym_id);
-- One owner per gym and one gym per owner (grill Q3), enforced by the database too.
CREATE UNIQUE INDEX ux_staff_owner_gym ON staff (gym_id) WHERE role = 'OWNER' AND gym_id IS NOT NULL;

CREATE TABLE staff_refresh_tokens (
    id             UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_staff_refresh_tokens PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    -- Cascade is safe: tokens are the only thing hanging off staff here.
    staff_id       UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_staff_refresh_tokens_staff REFERENCES staff (id) ON DELETE CASCADE,
    token_hash     CHAR(64)         NOT NULL,      -- SHA-256 hex of the token; the token itself is never stored
    expires_at     DATETIMEOFFSET(3) NOT NULL,
    revoked_at     DATETIMEOFFSET(3) NULL,
    created_at     DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_staff_refresh_tokens_created_at DEFAULT SYSUTCDATETIME()
);
CREATE UNIQUE INDEX ux_staff_refresh_tokens_token_hash ON staff_refresh_tokens (token_hash);
CREATE INDEX ix_staff_refresh_tokens_staff_id ON staff_refresh_tokens (staff_id);
