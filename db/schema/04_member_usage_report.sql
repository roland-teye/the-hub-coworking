-- The Hub Coworking: monthly member usage report (improvement beyond the brief).
-- For any month, shows each member's plan, the room hours it includes, the hours they
-- booked, the hours they left unused, and the extra hours and charge they owe.
-- Requires 01 to 03.
--
-- Usage:  SELECT * FROM member_usage_for_month(DATE '2025-02-01');

-- Speeds up the report's search for a month's active bookings as bookings accumulate.
-- Partial: cancelled bookings are never counted, so they are left out of the index.
CREATE INDEX booking_active_starts_at_idx ON booking (starts_at) WHERE status = 'ACTIVE';

CREATE FUNCTION member_usage_for_month(month_start date)
RETURNS TABLE (
    member               text,
    email                citext,
    plan                 text,
    monthly_fee_ghs      numeric,
    included_room_hours  integer,
    booked_room_hours    integer,
    unused_room_hours    integer,
    extra_room_hours     integer,
    extra_charge_ghs     numeric
)
LANGUAGE sql STABLE AS $$
    WITH month_room_hours AS (
        -- Active room bookings in the month, in hours, per member (MODEL.md A-2).
        SELECT b.member_id,
               sum(extract(epoch FROM b.ends_at - b.starts_at) / 3600)::integer AS hours
          FROM booking b
          JOIN resource r ON r.resource_id = b.resource_id
         WHERE r.resource_type = 'ROOM'
           AND b.status = 'ACTIVE'
           AND b.starts_at >= month_start
           AND b.starts_at <  month_start + INTERVAL '1 month'
         GROUP BY b.member_id
    ),
    usage AS (
        -- The plan and price held on the last day of the month, as invoices use (A-1).
        SELECT m.full_name,
               m.email,
               pl.code,
               pv.monthly_fee_ghs,
               pv.included_room_hours,
               pv.extra_room_hour_ghs,
               coalesce(mrh.hours, 0) AS booked
          FROM member m
          JOIN membership ms
            ON ms.member_id = m.member_id
           AND ms.valid_from <= (month_start + INTERVAL '1 month' - INTERVAL '1 day')::date
           AND (ms.valid_to IS NULL
                OR ms.valid_to > (month_start + INTERVAL '1 month' - INTERVAL '1 day')::date)
          JOIN plan pl ON pl.plan_id = ms.plan_id
          JOIN plan_version pv
            ON pv.plan_id = pl.plan_id
           AND pv.valid_from <= (month_start + INTERVAL '1 month' - INTERVAL '1 day')::date
           AND (pv.valid_to IS NULL
                OR pv.valid_to > (month_start + INTERVAL '1 month' - INTERVAL '1 day')::date)
          LEFT JOIN month_room_hours mrh ON mrh.member_id = m.member_id
    )
    SELECT full_name,
           email,
           code,
           monthly_fee_ghs,
           included_room_hours,
           booked,
           greatest(included_room_hours - booked, 0),
           greatest(booked - included_room_hours, 0),
           greatest(booked - included_room_hours, 0) * extra_room_hour_ghs
      FROM usage
     ORDER BY greatest(included_room_hours - booked, 0) DESC, full_name;
$$;
