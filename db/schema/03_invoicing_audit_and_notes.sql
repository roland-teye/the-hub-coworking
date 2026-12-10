-- Requires 01_core_entities.sql and 02_membership_and_booking.sql.

-- One invoice per member per month. It points to the plan version it charged, so the
-- plan and price behind it can always be explained (MODEL.md A-1, I-3).
CREATE TABLE invoice (
    invoice_id       bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    invoice_no       text        NOT NULL,
    member_id        bigint      NOT NULL,
    plan_version_id  bigint      NOT NULL,
    billing_month    date        NOT NULL,
    raised_at        timestamptz NOT NULL DEFAULT now(),
    status           text        NOT NULL DEFAULT 'ISSUED',
    CONSTRAINT invoice_no_uk UNIQUE (invoice_no),
    CONSTRAINT invoice_one_per_member_month UNIQUE (member_id, billing_month),
    CONSTRAINT invoice_month_is_first_day
        CHECK (billing_month = date_trunc('month', billing_month)::date),
    CONSTRAINT invoice_status_valid CHECK (status IN ('ISSUED', 'PAID')),
    CONSTRAINT invoice_member_fk FOREIGN KEY (member_id)
        REFERENCES member (member_id) ON DELETE RESTRICT,
    CONSTRAINT invoice_plan_version_fk FOREIGN KEY (plan_version_id)
        REFERENCES plan_version (plan_version_id) ON DELETE RESTRICT
);

CREATE INDEX invoice_plan_version_idx ON invoice (plan_version_id);

-- What an invoice charged. The total is the sum of its lines and is not stored.
-- unit_price_ghs records the price actually charged, so a later price change or a
-- discount never alters an invoice.
CREATE TABLE invoice_line (
    invoice_id      bigint        NOT NULL,
    line_no         integer       NOT NULL,
    line_type       text          NOT NULL,
    quantity        numeric(10,2) NOT NULL,
    unit_price_ghs  numeric(10,2) NOT NULL,
    CONSTRAINT invoice_line_pk PRIMARY KEY (invoice_id, line_no),
    CONSTRAINT invoice_line_no_positive CHECK (line_no > 0),
    CONSTRAINT invoice_line_type_valid
        CHECK (line_type IN ('MONTHLY_FEE', 'EXTRA_ROOM_HOURS')),
    CONSTRAINT invoice_line_quantity_positive CHECK (quantity > 0),
    CONSTRAINT invoice_line_price_not_negative CHECK (unit_price_ghs >= 0),
    CONSTRAINT invoice_line_invoice_fk FOREIGN KEY (invoice_id)
        REFERENCES invoice (invoice_id) ON DELETE CASCADE
);

CREATE UNIQUE INDEX invoice_line_one_monthly_fee
    ON invoice_line (invoice_id) WHERE line_type = 'MONTHLY_FEE';

-- An invoice raised in error may be removed before it is paid. A paid invoice is a
-- record of money received and is never deleted.
CREATE FUNCTION invoice_prevent_paid_delete() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.status = 'PAID' THEN
        RAISE EXCEPTION 'Invoice % is paid and cannot be deleted', OLD.invoice_no
            USING ERRCODE = 'check_violation', CONSTRAINT = 'invoice_paid_not_deletable';
    END IF;
    RETURN OLD;
END;
$$;

CREATE TRIGGER invoice_prevent_paid_delete
    BEFORE DELETE ON invoice
    FOR EACH ROW EXECUTE FUNCTION invoice_prevent_paid_delete();

-- Who changed what, and when (MODEL.md R-7, I-5). Rows are written only by the
-- audit trigger below and can never be changed or removed.
CREATE TABLE audit_entry (
    audit_id     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    table_name   text        NOT NULL,
    row_key      text        NOT NULL,
    action       text        NOT NULL,
    old_values   jsonb,
    new_values   jsonb,
    changed_by   bigint      NOT NULL,
    changed_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT audit_entry_action_valid CHECK (action IN ('INSERT', 'UPDATE', 'DELETE')),
    CONSTRAINT audit_entry_staff_fk FOREIGN KEY (changed_by)
        REFERENCES staff (staff_id) ON DELETE RESTRICT
);

CREATE INDEX audit_entry_row_idx ON audit_entry (table_name, row_key, changed_at);
CREATE INDEX audit_entry_staff_idx ON audit_entry (changed_by);

-- Records every change to an audited table. The application identifies the staff
-- member for the current transaction with:
--     SELECT set_config('app.staff_id', '<staff id>', true);
-- A change made without it is refused, so no change can go unattributed.
CREATE FUNCTION audit_record_change() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    staff_setting  text := current_setting('app.staff_id', true);
    old_row        jsonb;
    new_row        jsonb;
BEGIN
    IF staff_setting IS NULL OR staff_setting = '' THEN
        RAISE EXCEPTION 'Changes to % must identify a staff member (app.staff_id)', TG_TABLE_NAME
            USING ERRCODE = 'insufficient_privilege';
    END IF;

    IF TG_OP <> 'INSERT' THEN
        old_row := to_jsonb(OLD);
    END IF;
    IF TG_OP <> 'DELETE' THEN
        new_row := to_jsonb(NEW);
    END IF;

    INSERT INTO audit_entry (table_name, row_key, action, old_values, new_values, changed_by)
    VALUES (TG_TABLE_NAME,
            COALESCE(new_row, old_row) ->> TG_ARGV[0],
            TG_OP,
            old_row,
            new_row,
            staff_setting::bigint);

    RETURN NULL;
END;
$$;

CREATE TRIGGER booking_audit
    AFTER INSERT OR UPDATE OR DELETE ON booking
    FOR EACH ROW EXECUTE FUNCTION audit_record_change('booking_id');

CREATE TRIGGER plan_version_audit
    AFTER INSERT OR UPDATE OR DELETE ON plan_version
    FOR EACH ROW EXECUTE FUNCTION audit_record_change('plan_version_id');

CREATE TRIGGER membership_audit
    AFTER INSERT OR UPDATE OR DELETE ON membership
    FOR EACH ROW EXECUTE FUNCTION audit_record_change('membership_id');

CREATE TRIGGER invoice_audit
    AFTER INSERT OR UPDATE OR DELETE ON invoice
    FOR EACH ROW EXECUTE FUNCTION audit_record_change('invoice_id');

CREATE FUNCTION audit_entry_refuse_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'The audit trail cannot be changed or deleted'
        USING ERRCODE = 'insufficient_privilege';
END;
$$;

CREATE TRIGGER audit_entry_append_only
    BEFORE UPDATE OR DELETE ON audit_entry
    FOR EACH ROW EXECUTE FUNCTION audit_entry_refuse_change();

CREATE TABLE note (
    note_id     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id   bigint,
    company_id  bigint,
    body        text        NOT NULL,
    written_by  bigint      NOT NULL,
    written_at  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT note_about_exactly_one CHECK (num_nonnulls(member_id, company_id) = 1),
    CONSTRAINT note_body_not_blank CHECK (btrim(body) <> ''),
    CONSTRAINT note_member_fk FOREIGN KEY (member_id)
        REFERENCES member (member_id) ON DELETE CASCADE,
    CONSTRAINT note_company_fk FOREIGN KEY (company_id)
        REFERENCES company (company_id) ON DELETE CASCADE,
    CONSTRAINT note_written_by_fk FOREIGN KEY (written_by)
        REFERENCES staff (staff_id) ON DELETE RESTRICT
);

CREATE INDEX note_member_idx ON note (member_id);
CREATE INDEX note_company_idx ON note (company_id);
CREATE INDEX note_written_by_idx ON note (written_by);
