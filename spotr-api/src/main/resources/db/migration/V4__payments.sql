-- PRD-003: money on memberships (joining fee, discount) and the payments made against them.
-- Balances are never stored: due = price + joining fee − discount; balance = due − sum(non-voided payments).

ALTER TABLE memberships ADD
    joining_fee_minor BIGINT NOT NULL CONSTRAINT df_memberships_joining_fee DEFAULT 0,
    discount_minor    BIGINT NOT NULL CONSTRAINT df_memberships_discount DEFAULT 0;
GO
ALTER TABLE memberships ADD CONSTRAINT ck_memberships_money
    CHECK (joining_fee_minor >= 0 AND discount_minor >= 0 AND discount_minor <= price_minor + joining_fee_minor);
GO

CREATE TABLE payments (
    id            UNIQUEIDENTIFIER NOT NULL CONSTRAINT pk_payments PRIMARY KEY DEFAULT NEWSEQUENTIALID(),
    gym_id        UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_payments_gym REFERENCES gyms (id),
    membership_id UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_payments_membership REFERENCES memberships (id),
    member_id     UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_payments_member REFERENCES members (id),  -- copy, PRD-003 Q23
    amount_minor  BIGINT           NOT NULL CONSTRAINT ck_payments_amount CHECK (amount_minor > 0),  -- paise
    method        NVARCHAR(10)     NOT NULL CONSTRAINT ck_payments_method CHECK (method IN ('UPI', 'CASH')),
    paid_on       DATE             NOT NULL,                                -- the gym's local date
    note          NVARCHAR(200)    NULL,
    recorded_by   UNIQUEIDENTIFIER NOT NULL CONSTRAINT fk_payments_recorded_by REFERENCES staff (id),
    created_at    DATETIMEOFFSET(3) NOT NULL CONSTRAINT df_payments_created_at DEFAULT SYSUTCDATETIME(),
    -- Wrong payments are voided, never deleted (PRD-003 Q9). All three are filled together, or none.
    voided_at     DATETIMEOFFSET(3) NULL,
    voided_by     UNIQUEIDENTIFIER NULL CONSTRAINT fk_payments_voided_by REFERENCES staff (id),
    void_reason   NVARCHAR(200)    NULL,
    CONSTRAINT ck_payments_void CHECK ((voided_at IS NULL AND voided_by IS NULL AND void_reason IS NULL)
                                    OR (voided_at IS NOT NULL AND voided_by IS NOT NULL AND void_reason IS NOT NULL))
);
-- "all payments of this membership" (balance, member page)
CREATE INDEX ix_payments_gym_membership ON payments (gym_id, membership_id);
-- "payments of this gym in this month" (collected report)
CREATE INDEX ix_payments_gym_paid_on ON payments (gym_id, paid_on);
