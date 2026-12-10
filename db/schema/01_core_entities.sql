-- Run order: 01_core_entities.sql, then 02 and 03.

CREATE EXTENSION IF NOT EXISTS citext;
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE company (
    company_id  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        citext NOT NULL,
    CONSTRAINT company_name_uk UNIQUE (name),
    CONSTRAINT company_name_not_blank CHECK (btrim(name) <> '')
);

CREATE TABLE member (
    member_id   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name   text   NOT NULL,
    email       citext NOT NULL,
    company_id  bigint,
    joined_on   date   NOT NULL DEFAULT CURRENT_DATE,
    CONSTRAINT member_email_uk UNIQUE (email),
    CONSTRAINT member_full_name_not_blank CHECK (btrim(full_name) <> ''),
    CONSTRAINT member_email_format CHECK (email ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$'),
    CONSTRAINT member_company_fk FOREIGN KEY (company_id)
        REFERENCES company (company_id) ON DELETE RESTRICT
);

CREATE INDEX member_company_idx ON member (company_id);

CREATE TABLE staff (
    staff_id    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name   text    NOT NULL,
    email       citext  NOT NULL,
    role        text    NOT NULL,
    is_active   boolean NOT NULL DEFAULT true,
    CONSTRAINT staff_email_uk UNIQUE (email),
    CONSTRAINT staff_role_valid CHECK (role IN ('MANAGER', 'FRONT_DESK'))
);

CREATE TABLE plan (
    plan_id                    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code                       text    NOT NULL,
    name                       text    NOT NULL,
    category                   text    NOT NULL,
    includes_desk_access       boolean NOT NULL,
    includes_business_address  boolean NOT NULL DEFAULT false,
    includes_mail_handling     boolean NOT NULL DEFAULT false,
    CONSTRAINT plan_code_uk UNIQUE (code),
    CONSTRAINT plan_code_upper CHECK (code = upper(code)),
    CONSTRAINT plan_category_valid CHECK (category IN ('PHYSICAL', 'VIRTUAL')),
    CONSTRAINT plan_virtual_has_no_desk
        CHECK (category <> 'VIRTUAL' OR NOT includes_desk_access)
);

CREATE TABLE plan_version (
    plan_version_id      bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    plan_id              bigint        NOT NULL,
    monthly_fee_ghs      numeric(10,2) NOT NULL,
    included_room_hours  integer       NOT NULL,
    extra_room_hour_ghs  numeric(10,2) NOT NULL,
    valid_from           date          NOT NULL,
    valid_to             date,
    CONSTRAINT plan_version_fee_not_negative CHECK (monthly_fee_ghs >= 0),
    CONSTRAINT plan_version_hours_not_negative CHECK (included_room_hours >= 0),
    CONSTRAINT plan_version_extra_not_negative CHECK (extra_room_hour_ghs >= 0),
    CONSTRAINT plan_version_period_valid CHECK (valid_to IS NULL OR valid_to > valid_from),
    -- A plan has exactly one price on any date.
    CONSTRAINT plan_version_no_overlap EXCLUDE USING gist (
        plan_id WITH =,
        daterange(valid_from, valid_to, '[)') WITH &&
    ),
    CONSTRAINT plan_version_plan_fk FOREIGN KEY (plan_id)
        REFERENCES plan (plan_id) ON DELETE RESTRICT
);

CREATE TABLE resource (
    resource_id    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name           citext  NOT NULL,
    resource_type  text    NOT NULL,
    is_active      boolean NOT NULL DEFAULT true,
    CONSTRAINT resource_name_uk UNIQUE (name),
    CONSTRAINT resource_type_valid CHECK (resource_type IN ('ROOM', 'DESK'))
);
