-- PRD-007: free-trial requests ("leads") from the public gym page.
CREATE TABLE leads (
    id              UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_leads PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    gym_id          UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_leads_gym REFERENCES gyms (id),
    name            NVARCHAR(50)     NOT NULL,
    phone           NVARCHAR(16)     NOT NULL,          -- E.164, e.g. +919876543210
    preferred_date  DATE             NOT NULL,          -- gym's local date the visitor wants to come
    note            NVARCHAR(200)    NULL,
    status          NVARCHAR(10)     NOT NULL CONSTRAINT df_leads_status DEFAULT 'NEW'
                    CONSTRAINT ck_leads_status CHECK (status IN ('NEW', 'CONTACTED', 'JOINED', 'LOST')),
    created_at      DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_leads_created_at DEFAULT SYSUTCDATETIME(),
    updated_at      DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_leads_updated_at DEFAULT SYSUTCDATETIME()
);
GO
-- The owner's list (newest first) and "how many requests did this gym get today".
CREATE INDEX ix_leads_gym_created ON leads (gym_id, created_at DESC);
-- "How many times did this phone ask this gym today" (spam guard).
CREATE INDEX ix_leads_gym_phone_created ON leads (gym_id, phone, created_at);
GO
