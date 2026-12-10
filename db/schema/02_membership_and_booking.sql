-- Requires 01_core_entities.sql.

-- One row per period a member held a plan. A plan change closes the current row
-- (sets valid_to) and opens a new one, so past plans are never lost (MODEL.md I-1).
-- valid_to is exclusive and NULL means "still current".
CREATE TABLE membership (
    membership_id  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id      bigint NOT NULL,
    plan_id        bigint NOT NULL,
    valid_from     date   NOT NULL,
    valid_to       date,
    CONSTRAINT membership_period_valid CHECK (valid_to IS NULL OR valid_to > valid_from),
    -- A member holds at most one plan on any date.
    CONSTRAINT membership_no_overlap EXCLUDE USING gist (
        member_id WITH =,
        daterange(valid_from, valid_to, '[)') WITH &&
    ),
    CONSTRAINT membership_member_fk FOREIGN KEY (member_id)
        REFERENCES member (member_id) ON DELETE RESTRICT,
    CONSTRAINT membership_plan_fk FOREIGN KEY (plan_id)
        REFERENCES plan (plan_id) ON DELETE RESTRICT
);

CREATE INDEX membership_plan_idx ON membership (plan_id);

-- A booking holds one resource for whole hours on one day.
CREATE TABLE booking (
    booking_id    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id     bigint      NOT NULL,
    resource_id   bigint      NOT NULL,
    starts_at     timestamp   NOT NULL,
    ends_at       timestamp   NOT NULL,
    status        text        NOT NULL DEFAULT 'ACTIVE',
    cancelled_at  timestamptz,
    created_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT booking_status_valid CHECK (status IN ('ACTIVE', 'CANCELLED')),
    CONSTRAINT booking_cancelled_at_matches_status
        CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL)),
    CONSTRAINT booking_starts_on_the_hour CHECK (starts_at = date_trunc('hour', starts_at)),
    CONSTRAINT booking_ends_on_the_hour CHECK (ends_at = date_trunc('hour', ends_at)),
    CONSTRAINT booking_ends_after_start CHECK (ends_at > starts_at),
    CONSTRAINT booking_within_one_day CHECK (ends_at::date = starts_at::date),
    CONSTRAINT booking_no_double_booking EXCLUDE USING gist (
        resource_id WITH =,
        tsrange(starts_at, ends_at, '[)') WITH &&
    ) WHERE (status = 'ACTIVE'),
    CONSTRAINT booking_member_fk FOREIGN KEY (member_id)
        REFERENCES member (member_id) ON DELETE RESTRICT,
    CONSTRAINT booking_resource_fk FOREIGN KEY (resource_id)
        REFERENCES resource (resource_id) ON DELETE RESTRICT
);

CREATE INDEX booking_member_idx ON booking (member_id);

-- Rules that span several tables, which a CHECK constraint cannot express:
-- the member must hold a plan on the booking date, the resource must be in use,
-- and a desk may only be booked on a plan that includes desk access (so a
-- virtual-office member can book a meeting room but not a desk; MODEL.md A-16).
CREATE FUNCTION booking_check_entitlement() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    plan_includes_desk  boolean;
    booked_type         text;
    resource_in_use     boolean;
BEGIN
    IF NEW.status <> 'ACTIVE' THEN
        RETURN NEW;
    END IF;

    SELECT r.resource_type, r.is_active
      INTO booked_type, resource_in_use
      FROM resource r
     WHERE r.resource_id = NEW.resource_id;

    IF NOT resource_in_use THEN
        RAISE EXCEPTION 'Resource % is no longer in use', NEW.resource_id
            USING ERRCODE = 'check_violation', CONSTRAINT = 'booking_resource_in_use';
    END IF;

    SELECT p.includes_desk_access
      INTO plan_includes_desk
      FROM membership ms
      JOIN plan p ON p.plan_id = ms.plan_id
     WHERE ms.member_id = NEW.member_id
       AND daterange(ms.valid_from, ms.valid_to, '[)') @> NEW.starts_at::date;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Member % holds no plan on %', NEW.member_id, NEW.starts_at::date
            USING ERRCODE = 'check_violation', CONSTRAINT = 'booking_member_has_plan';
    END IF;

    IF booked_type = 'DESK' AND NOT plan_includes_desk THEN
        RAISE EXCEPTION 'Member % is on a plan without desk access', NEW.member_id
            USING ERRCODE = 'check_violation', CONSTRAINT = 'booking_desk_needs_desk_plan';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER booking_check_entitlement
    BEFORE INSERT OR UPDATE OF member_id, resource_id, starts_at, status ON booking
    FOR EACH ROW EXECUTE FUNCTION booking_check_entitlement();
