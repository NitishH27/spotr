-- Per-IP limits (review fix after testing, 2026-12-29): remember which IP asked, so one person can't
-- lock a member out of sign-in or switch off a gym's trial form. NULL for rows made before this.
ALTER TABLE member_otps ADD request_ip NVARCHAR(45) NULL;   -- 45 = longest IPv6 text form
ALTER TABLE leads ADD request_ip NVARCHAR(45) NULL;
GO
-- "codes this IP asked for in the last hour" and "trial requests from this IP today"
CREATE INDEX ix_member_otps_ip_created ON member_otps (request_ip, created_at);
CREATE INDEX ix_leads_ip_created ON leads (request_ip, created_at);
GO
