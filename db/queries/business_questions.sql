-- The Hub Coworking: answers to the questions in BUSINESS_QUESTIONS.md.
-- Today is 2025-02-28; "last month" is February 2025.


-- Q1. How well is each room used?
-- Booked hours in February as a share of opening hours (weekdays 09:00 to 17:00),
-- for every room, including rooms nobody booked.
WITH available AS (
    SELECT count(*) * 8 AS hours
      FROM generate_series(DATE '2025-02-01', DATE '2025-02-28', INTERVAL '1 day') AS day
     WHERE extract(isodow FROM day) <= 5
)
SELECT r.name                                                         AS room,
       coalesce(sum(extract(epoch FROM b.ends_at - b.starts_at) / 3600), 0)::integer
                                                                      AS booked_hours,
       a.hours                                                        AS available_hours,
       round(100 * coalesce(sum(extract(epoch FROM b.ends_at - b.starts_at) / 3600), 0)
             / a.hours, 1)                                            AS utilization_pct
  FROM resource r
 CROSS JOIN available a
  LEFT JOIN booking b
         ON b.resource_id = r.resource_id
        AND b.status = 'ACTIVE'
        AND b.starts_at >= DATE '2025-02-01'
        AND b.starts_at <  DATE '2025-03-01'
 WHERE r.resource_type = 'ROOM'
 GROUP BY r.name, a.hours
 ORDER BY utilization_pct DESC, room;


-- Q2. How much revenue does each member bring?
-- Invoiced amounts per member for January and February, listing every member.
SELECT m.full_name                                                         AS member,
       coalesce(sum(il.quantity * il.unit_price_ghs)
                FILTER (WHERE inv.billing_month = DATE '2025-01-01'), 0)  AS january_ghs,
       coalesce(sum(il.quantity * il.unit_price_ghs)
                FILTER (WHERE inv.billing_month = DATE '2025-02-01'), 0)  AS february_ghs,
       coalesce(sum(il.quantity * il.unit_price_ghs), 0)                   AS total_ghs
  FROM member m
  LEFT JOIN invoice inv
         ON inv.member_id = m.member_id
        AND inv.billing_month IN (DATE '2025-01-01', DATE '2025-02-01')
  LEFT JOIN invoice_line il ON il.invoice_id = inv.invoice_id
 GROUP BY m.full_name
 ORDER BY total_ghs DESC, member;


-- Q3. Which members are barely using what they pay for?
-- Members who booked fewer room hours in February than the plan they held on
-- 2025-02-28 includes. Members with no bookings at all are listed with zero hours.
WITH february_room_hours AS (
    SELECT b.member_id,
           sum(extract(epoch FROM b.ends_at - b.starts_at) / 3600)::integer AS hours
      FROM booking b
      JOIN resource r ON r.resource_id = b.resource_id
     WHERE r.resource_type = 'ROOM'
       AND b.status = 'ACTIVE'
       AND b.starts_at >= DATE '2025-02-01'
       AND b.starts_at <  DATE '2025-03-01'
     GROUP BY b.member_id
)
SELECT m.full_name                             AS member,
       pl.code                                 AS plan,
       pv.included_room_hours,
       coalesce(frh.hours, 0)                  AS booked_room_hours,
       pv.included_room_hours - coalesce(frh.hours, 0) AS unused_hours
  FROM member m
  JOIN membership ms
    ON ms.member_id = m.member_id
   AND ms.valid_from <= DATE '2025-02-28'
   AND (ms.valid_to IS NULL OR ms.valid_to > DATE '2025-02-28')
  JOIN plan pl ON pl.plan_id = ms.plan_id
  JOIN plan_version pv
    ON pv.plan_id = pl.plan_id
   AND pv.valid_from <= DATE '2025-02-28'
   AND (pv.valid_to IS NULL OR pv.valid_to > DATE '2025-02-28')
  LEFT JOIN february_room_hours frh ON frh.member_id = m.member_id
 WHERE coalesce(frh.hours, 0) < pv.included_room_hours
 ORDER BY unused_hours DESC, member;


-- Q4a. Reconstruct an invoice for a dispute: Zainab Musah's January and February
-- invoices, with the plan and fee each one charged and its total.
SELECT inv.invoice_no,
       inv.billing_month,
       inv.status,
       pl.code                                AS plan_charged,
       pv.monthly_fee_ghs                     AS plan_fee_ghs,
       sum(il.quantity * il.unit_price_ghs)   AS invoice_total_ghs
  FROM member m
  JOIN invoice inv        ON inv.member_id = m.member_id
  JOIN plan_version pv    ON pv.plan_version_id = inv.plan_version_id
  JOIN plan pl            ON pl.plan_id = pv.plan_id
  JOIN invoice_line il    ON il.invoice_id = inv.invoice_id
 WHERE m.email = 'zainab@sahelfoods.com'
   AND inv.billing_month IN (DATE '2025-01-01', DATE '2025-02-01')
 GROUP BY inv.invoice_no, inv.billing_month, inv.status, pl.code, pv.monthly_fee_ghs
 ORDER BY inv.billing_month;


-- Q4b. Why the amounts differ: Zainab Musah's plan history, showing the plan change
-- between the two invoices.
SELECT pl.code       AS plan,
       ms.valid_from AS held_from,
       ms.valid_to   AS held_until
  FROM member m
  JOIN membership ms ON ms.member_id = m.member_id
  JOIN plan pl       ON pl.plan_id = ms.plan_id
 WHERE m.email = 'zainab@sahelfoods.com'
 ORDER BY ms.valid_from;


-- Q5. Which plan was a member on, on a given date?
-- Bright Asare on 2025-01-10: the plan period containing that date.
SELECT m.full_name   AS member,
       pl.code       AS plan,
       ms.valid_from AS held_from,
       ms.valid_to   AS held_until
  FROM member m
  JOIN membership ms ON ms.member_id = m.member_id
  JOIN plan pl       ON pl.plan_id = ms.plan_id
 WHERE m.email = 'bright@voltalabs.com'
   AND ms.valid_from <= DATE '2025-01-10'
   AND (ms.valid_to IS NULL OR ms.valid_to > DATE '2025-01-10');
