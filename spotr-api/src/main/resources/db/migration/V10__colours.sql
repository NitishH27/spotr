-- PRD-010: brand colours. Four optional colours (main + accent, for light and dark) on three tables:
-- gyms = the gym's brand, staff and members = a person's own override. NULL = not set.
-- The CHECK accepts only '#' + 6 hex digits, so nothing else can ever be stored.
ALTER TABLE gyms ADD
    light_main NVARCHAR(7) NULL CONSTRAINT ck_gyms_light_main CHECK (light_main LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'),
    light_accent NVARCHAR(7) NULL CONSTRAINT ck_gyms_light_accent CHECK (light_accent LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'),
    dark_main NVARCHAR(7) NULL CONSTRAINT ck_gyms_dark_main CHECK (dark_main LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'),
    dark_accent NVARCHAR(7) NULL CONSTRAINT ck_gyms_dark_accent CHECK (dark_accent LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]');
GO
ALTER TABLE staff ADD
    light_main NVARCHAR(7) NULL CONSTRAINT ck_staff_light_main CHECK (light_main LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'),
    light_accent NVARCHAR(7) NULL CONSTRAINT ck_staff_light_accent CHECK (light_accent LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'),
    dark_main NVARCHAR(7) NULL CONSTRAINT ck_staff_dark_main CHECK (dark_main LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'),
    dark_accent NVARCHAR(7) NULL CONSTRAINT ck_staff_dark_accent CHECK (dark_accent LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]');
GO
ALTER TABLE members ADD
    light_main NVARCHAR(7) NULL CONSTRAINT ck_members_light_main CHECK (light_main LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'),
    light_accent NVARCHAR(7) NULL CONSTRAINT ck_members_light_accent CHECK (light_accent LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'),
    dark_main NVARCHAR(7) NULL CONSTRAINT ck_members_dark_main CHECK (dark_main LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'),
    dark_accent NVARCHAR(7) NULL CONSTRAINT ck_members_dark_accent CHECK (dark_accent LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]');
GO
