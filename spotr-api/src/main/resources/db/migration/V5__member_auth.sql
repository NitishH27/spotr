-- PRD-004: one-time codes for member sign-in, and members' "stay signed in" tokens.

-- No gym_id on purpose (PRD-004 Q10): a code belongs to a phone number before we know which gym.
CREATE TABLE member_otps (
    id           UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_member_otps PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    phone        NVARCHAR(16)     NOT NULL,                 -- E.164
    code_hash    CHAR(64)         NOT NULL,                 -- HMAC-SHA256 hex; the code itself is never stored (Q5)
    expires_at   DATETIMEOFFSET(3) NOT NULL,                -- 5 minutes after created_at
    attempts     INT              NOT NULL CONSTRAINT df_member_otps_attempts DEFAULT 0,
    consumed_at  DATETIMEOFFSET(3) NULL,                    -- set when used to sign in (single use)
    created_at   DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_member_otps_created_at DEFAULT SYSUTCDATETIME()
);
-- "this number's latest code" and "how many codes in the last hour" (rate limits, Q4)
CREATE INDEX ix_member_otps_phone_created ON member_otps (phone, created_at DESC);

CREATE TABLE member_refresh_tokens (
    id          UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_member_refresh_tokens PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    member_id   UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_member_refresh_tokens_member REFERENCES members (id) ON DELETE CASCADE,
    token_hash  CHAR(64)         NOT NULL,
    expires_at  DATETIMEOFFSET(3) NOT NULL,
    revoked_at  DATETIMEOFFSET(3) NULL,
    created_at  DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_member_refresh_tokens_created_at DEFAULT SYSUTCDATETIME()
);
CREATE UNIQUE INDEX ux_member_refresh_tokens_token_hash ON member_refresh_tokens (token_hash);
CREATE INDEX ix_member_refresh_tokens_member_id ON member_refresh_tokens (member_id);
