-- The Hub Coworking: proof that the database refuses a double-booking.
-- Tries to load booking 45 from bookings.csv (Zainab Musah, Room A, 2025-02-20 11:00),
-- which clashes with booking 44 (Nii Armah, same room and hour). Run after the seed.
-- Succeeds only if the database refuses the booking; changes nothing either way.

BEGIN;

SELECT set_config('app.staff_id',
                  (SELECT staff_id::text FROM staff WHERE email = 'manager@thehub.example'),
                  true);

DO $$
DECLARE
    zainab_id  bigint := (SELECT member_id FROM member WHERE email = 'zainab@sahelfoods.com');
    room_a_id  bigint := (SELECT resource_id FROM resource WHERE name = 'Room A');
BEGIN
    IF zainab_id IS NULL OR room_a_id IS NULL THEN
        RAISE EXCEPTION 'Seed data is not loaded: run 01_seed_data.sql first';
    END IF;

    INSERT INTO booking (member_id, resource_id, starts_at, ends_at)
    VALUES (zainab_id, room_a_id, TIMESTAMP '2025-02-20 11:00', TIMESTAMP '2025-02-20 12:00');

    RAISE EXCEPTION 'Double-booking of Room A was accepted: the constraint is missing';
EXCEPTION
    WHEN exclusion_violation THEN
        RAISE NOTICE 'Refused as expected: %', SQLERRM;
END;
$$;

ROLLBACK;
