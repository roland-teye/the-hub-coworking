-- Runs as one transaction: either all of it loads or none of it does.

BEGIN;

-- The person recorded as "Manager" in plan_changes.csv (F-10, A-11). Every change is
-- audited, so the load itself is attributed to her.
INSERT INTO staff (full_name, email, role)
VALUES ('Hub Manager', 'manager@thehub.example', 'MANAGER');

SELECT set_config('app.staff_id',
                  (SELECT staff_id::text FROM staff WHERE email = 'manager@thehub.example'),
                  true);

-- "Freelance" is not a company (A-9).
INSERT INTO company (name)
VALUES ('Volta Labs'),
       ('Owusu & Co'),
       ('Armah Digital'),
       ('Sahel Foods'),
       ('Bello Logistics');

-- One row per person (F-2, F-3). Efua's name and company are not in any file; her
-- name is taken from her email address (A-6). Join dates are assumed (A-8).
INSERT INTO member (full_name, email, company_id, joined_on)
SELECT m.full_name, m.email, c.company_id, DATE '2025-01-01'
  FROM (VALUES ('Bright Asare', 'bright@voltalabs.com',     'Volta Labs'),
               ('Kojo Anane',   'kojo.anane@example.com',   NULL),
               ('Linda Owusu',  'linda@owusuco.com',        'Owusu & Co'),
               ('Naa Dedei',    'naa.dedei@example.com',    NULL),
               ('Nii Armah',    'nii@armahdigital.com',     'Armah Digital'),
               ('Zainab Musah', 'zainab@sahelfoods.com',    'Sahel Foods'),
               ('Tunde Bello',  'tunde@bellologistics.com', 'Bello Logistics'),
               ('Efua',         'efua@greenghana.org',      NULL)
       ) AS m (full_name, email, company_name)
  LEFT JOIN company c ON c.name = m.company_name::citext;

INSERT INTO plan (code, name, category, includes_desk_access)
VALUES ('FLEX',     'Flex',     'PHYSICAL', true),
       ('RESIDENT', 'Resident', 'PHYSICAL', true),
       ('STUDIO',   'Studio',   'PHYSICAL', true);

-- Prices from plans.csv, in force from the first invoiced month.
INSERT INTO plan_version (plan_id, monthly_fee_ghs, included_room_hours,
                          extra_room_hour_ghs, valid_from)
SELECT p.plan_id, v.fee, v.hours, v.extra, DATE '2025-01-01'
  FROM (VALUES ('FLEX',      300,  4, 60),
               ('RESIDENT',  900, 10, 50),
               ('STUDIO',   2000, 30, 40)
       ) AS v (code, fee, hours, extra)
  JOIN plan p ON p.code = v.code;

-- Room C has no bookings. It is test data, added so the utilization query can show
-- a room nobody booked (A-5).
INSERT INTO resource (name, resource_type)
VALUES ('Room A', 'ROOM'),
       ('Room B', 'ROOM'),
       ('Room C', 'ROOM'),
       ('Desk 1', 'DESK'),
       ('Desk 2', 'DESK'),
       ('Desk 3', 'DESK');

-- Plan history rebuilt from plan_changes.csv (F-4). Earliest plans are assumed to start
-- on 2025-01-01 (A-8); Efua's plan is inferred from her invoice amount (A-6).
INSERT INTO membership (member_id, plan_id, valid_from, valid_to)
SELECT m.member_id, p.plan_id, h.valid_from, h.valid_to
  FROM (VALUES ('bright@voltalabs.com',     'RESIDENT', DATE '2025-01-01', DATE '2025-01-15'),
               ('bright@voltalabs.com',     'STUDIO',   DATE '2025-01-15', NULL),
               ('zainab@sahelfoods.com',    'RESIDENT', DATE '2025-01-01', DATE '2025-02-01'),
               ('zainab@sahelfoods.com',    'FLEX',     DATE '2025-02-01', NULL),
               ('kojo.anane@example.com',   'FLEX',     DATE '2025-01-01', NULL),
               ('linda@owusuco.com',        'RESIDENT', DATE '2025-01-01', NULL),
               ('naa.dedei@example.com',    'FLEX',     DATE '2025-01-01', NULL),
               ('nii@armahdigital.com',     'RESIDENT', DATE '2025-01-01', NULL),
               ('tunde@bellologistics.com', 'RESIDENT', DATE '2025-01-01', NULL),
               ('efua@greenghana.org',      'STUDIO',   DATE '2025-01-01', NULL)
       ) AS h (email, plan_code, valid_from, valid_to)
  JOIN member m ON m.email = h.email::citext
  JOIN plan p ON p.code = h.plan_code;

-- Bookings from bookings.csv, each one hour long, in the order they were recorded.
-- Booking 45 (Zainab, Room A, 2025-02-20 11:00) is left out: it double-books Room A
-- with booking 44, which was recorded first (F-1, A-3). See 02_double_booking_check.sql.
-- Booking 46 keeps its upper-case email; citext matches it to Linda Owusu (F-2, A-7).
-- The ::citext casts matter: comparing citext with plain text is case-sensitive.
INSERT INTO booking (member_id, resource_id, starts_at, ends_at)
SELECT m.member_id, r.resource_id,
       b.starts_at::timestamp, b.starts_at::timestamp + INTERVAL '1 hour'
  FROM (VALUES
        ( 1, 'bright@voltalabs.com',      'Room B', '2025-02-03 09:00'),
        ( 2, 'bright@voltalabs.com',      'Room B', '2025-02-03 13:00'),
        ( 3, 'kojo.anane@example.com',    'Desk 1', '2025-02-04 13:00'),
        ( 4, 'bright@voltalabs.com',      'Room B', '2025-02-04 14:00'),
        ( 5, 'linda@owusuco.com',         'Room B', '2025-02-04 15:00'),
        ( 6, 'linda@owusuco.com',         'Desk 1', '2025-02-05 12:00'),
        ( 7, 'naa.dedei@example.com',     'Room A', '2025-02-05 16:00'),
        ( 8, 'naa.dedei@example.com',     'Desk 1', '2025-02-06 14:00'),
        ( 9, 'kojo.anane@example.com',    'Desk 1', '2025-02-06 15:00'),
        (10, 'naa.dedei@example.com',     'Room A', '2025-02-07 11:00'),
        (11, 'naa.dedei@example.com',     'Desk 1', '2025-02-07 16:00'),
        (12, 'kojo.anane@example.com',    'Desk 3', '2025-02-10 10:00'),
        (13, 'linda@owusuco.com',         'Room A', '2025-02-10 12:00'),
        (14, 'nii@armahdigital.com',      'Desk 3', '2025-02-10 13:00'),
        (15, 'naa.dedei@example.com',     'Desk 1', '2025-02-10 14:00'),
        (16, 'naa.dedei@example.com',     'Room B', '2025-02-10 15:00'),
        (17, 'zainab@sahelfoods.com',     'Desk 1', '2025-02-10 16:00'),
        (18, 'zainab@sahelfoods.com',     'Desk 2', '2025-02-11 09:00'),
        (19, 'zainab@sahelfoods.com',     'Room B', '2025-02-11 12:00'),
        (20, 'linda@owusuco.com',         'Room A', '2025-02-11 14:00'),
        (21, 'zainab@sahelfoods.com',     'Desk 1', '2025-02-11 16:00'),
        (22, 'zainab@sahelfoods.com',     'Desk 1', '2025-02-12 14:00'),
        (23, 'nii@armahdigital.com',      'Desk 1', '2025-02-12 15:00'),
        (24, 'linda@owusuco.com',         'Room B', '2025-02-13 11:00'),
        (25, 'naa.dedei@example.com',     'Room B', '2025-02-14 09:00'),
        (26, 'nii@armahdigital.com',      'Desk 1', '2025-02-14 12:00'),
        (27, 'kojo.anane@example.com',    'Room B', '2025-02-14 13:00'),
        (28, 'bright@voltalabs.com',      'Desk 2', '2025-02-17 14:00'),
        (29, 'kojo.anane@example.com',    'Room B', '2025-02-19 11:00'),
        (30, 'zainab@sahelfoods.com',     'Desk 3', '2025-02-19 15:00'),
        (31, 'naa.dedei@example.com',     'Desk 2', '2025-02-20 11:00'),
        (32, 'naa.dedei@example.com',     'Desk 3', '2025-02-20 12:00'),
        (33, 'nii@armahdigital.com',      'Room B', '2025-02-20 14:00'),
        (34, 'nii@armahdigital.com',      'Desk 3', '2025-02-21 11:00'),
        (35, 'nii@armahdigital.com',      'Room B', '2025-02-21 13:00'),
        (36, 'nii@armahdigital.com',      'Desk 2', '2025-02-21 16:00'),
        (37, 'naa.dedei@example.com',     'Desk 2', '2025-02-24 09:00'),
        (38, 'nii@armahdigital.com',      'Desk 2', '2025-02-24 15:00'),
        (39, 'linda@owusuco.com',         'Room A', '2025-02-26 13:00'),
        (40, 'bright@voltalabs.com',      'Room B', '2025-02-26 16:00'),
        (41, 'bright@voltalabs.com',      'Desk 3', '2025-02-27 11:00'),
        (42, 'naa.dedei@example.com',     'Desk 1', '2025-02-27 15:00'),
        (43, 'tunde@bellologistics.com',  'Room B', '2025-02-05 10:00'),
        (44, 'nii@armahdigital.com',      'Room A', '2025-02-20 11:00'),
        (46, 'LINDA@owusuco.com',         'Desk 2', '2025-02-26 09:00')
       ) AS b (source_row, email, resource_name, starts_at)
  JOIN member m ON m.email = b.email::citext
  JOIN resource r ON r.name = b.resource_name::citext
 ORDER BY b.source_row;

-- Invoices from invoices.csv. Each invoice charges the plan version the member held on
-- the last day of the billing month, which is when it was raised (F-7, A-1).
INSERT INTO invoice (invoice_no, member_id, plan_version_id, billing_month, raised_at, status)
SELECT i.invoice_no, m.member_id, pv.plan_version_id, i.billing_month,
       (i.billing_month + INTERVAL '1 month' - INTERVAL '1 day' + TIME '17:00') AT TIME ZONE 'UTC',
       i.status
  FROM (VALUES ('INV-001', 'nii@armahdigital.com',     DATE '2025-01-01', 'PAID'),
               ('INV-002', 'nii@armahdigital.com',     DATE '2025-02-01', 'ISSUED'),
               ('INV-003', 'zainab@sahelfoods.com',    DATE '2025-01-01', 'PAID'),
               ('INV-004', 'zainab@sahelfoods.com',    DATE '2025-02-01', 'ISSUED'),
               ('INV-005', 'kojo.anane@example.com',   DATE '2025-01-01', 'PAID'),
               ('INV-006', 'kojo.anane@example.com',   DATE '2025-02-01', 'ISSUED'),
               ('INV-007', 'linda@owusuco.com',        DATE '2025-01-01', 'PAID'),
               ('INV-008', 'linda@owusuco.com',        DATE '2025-02-01', 'ISSUED'),
               ('INV-009', 'bright@voltalabs.com',     DATE '2025-01-01', 'PAID'),
               ('INV-010', 'bright@voltalabs.com',     DATE '2025-02-01', 'ISSUED'),
               ('INV-011', 'naa.dedei@example.com',    DATE '2025-01-01', 'PAID'),
               ('INV-012', 'naa.dedei@example.com',    DATE '2025-02-01', 'ISSUED'),
               ('INV-013', 'tunde@bellologistics.com', DATE '2025-01-01', 'PAID'),
               ('INV-014', 'tunde@bellologistics.com', DATE '2025-02-01', 'ISSUED'),
               ('INV-015', 'efua@greenghana.org',      DATE '2025-01-01', 'PAID'),
               ('INV-016', 'efua@greenghana.org',      DATE '2025-02-01', 'ISSUED')
       ) AS i (invoice_no, email, billing_month, status)
  JOIN member m ON m.email = i.email::citext
  JOIN membership ms
    ON ms.member_id = m.member_id
   AND daterange(ms.valid_from, ms.valid_to, '[)')
       @> (i.billing_month + INTERVAL '1 month' - INTERVAL '1 day')::date
  JOIN plan_version pv
    ON pv.plan_id = ms.plan_id
   AND daterange(pv.valid_from, pv.valid_to, '[)')
       @> (i.billing_month + INTERVAL '1 month' - INTERVAL '1 day')::date;

-- The amount actually charged, from invoices.csv. No member exceeded their included
-- room hours, so every invoice has only the monthly fee (F-11).
INSERT INTO invoice_line (invoice_id, line_no, line_type, quantity, unit_price_ghs)
SELECT inv.invoice_id, 1, 'MONTHLY_FEE', 1, a.amount_ghs
  FROM (VALUES ('INV-001',  900), ('INV-002',  900), ('INV-003',  900), ('INV-004',  300),
               ('INV-005',  300), ('INV-006',  300), ('INV-007',  900), ('INV-008',  900),
               ('INV-009', 2000), ('INV-010', 2000), ('INV-011',  300), ('INV-012',  300),
               ('INV-013',  900), ('INV-014',  900), ('INV-015', 2000), ('INV-016', 2000)
       ) AS a (invoice_no, amount_ghs)
  JOIN invoice inv ON inv.invoice_no = a.invoice_no;

-- Notes from the member_notes column, one per member instead of one per booking row.
INSERT INTO note (member_id, body, written_by)
SELECT m.member_id, n.body, current_setting('app.staff_id')::bigint
  FROM (VALUES ('kojo.anane@example.com',   'Brings a dog on Fridays (approved)'),
               ('linda@owusuco.com',        'Invoice to the company, attention accounts'),
               ('naa.dedei@example.com',    'Prefers the window desk'),
               ('nii@armahdigital.com',     'Needs a quiet room for client calls'),
               ('tunde@bellologistics.com', 'Team of four, books Room B weekly')
       ) AS n (email, body)
  JOIN member m ON m.email = n.email::citext;

-- The load must match the source files exactly. If any count is wrong, the whole
-- transaction is rolled back rather than leaving half-loaded data.
DO $$
DECLARE
    expected_counts CONSTANT jsonb := '{"member": 8, "membership": 10, "booking": 45,
                                        "invoice": 16, "invoice_line": 16, "note": 5}';
    actual_counts jsonb;
    mismatched_fees integer;
BEGIN
    SELECT jsonb_build_object(
               'member',       (SELECT count(*) FROM member),
               'membership',   (SELECT count(*) FROM membership),
               'booking',      (SELECT count(*) FROM booking),
               'invoice',      (SELECT count(*) FROM invoice),
               'invoice_line', (SELECT count(*) FROM invoice_line),
               'note',         (SELECT count(*) FROM note))
      INTO actual_counts;

    IF actual_counts <> expected_counts THEN
        RAISE EXCEPTION 'Seed counts % do not match expected %', actual_counts, expected_counts;
    END IF;

    -- Checks the billing rule in A-1 against the business's own invoices: the amount
    -- charged must equal the fee of the plan version each invoice points to.
    SELECT count(*)
      INTO mismatched_fees
      FROM invoice inv
      JOIN invoice_line il ON il.invoice_id = inv.invoice_id AND il.line_type = 'MONTHLY_FEE'
      JOIN plan_version pv ON pv.plan_version_id = inv.plan_version_id
     WHERE il.unit_price_ghs <> pv.monthly_fee_ghs;

    IF mismatched_fees > 0 THEN
        RAISE EXCEPTION '% invoice(s) charge a fee different from their plan version',
            mismatched_fees;
    END IF;
END;
$$;

COMMIT;
