-- The Hub Coworking: removes every table, function and extension so the schema and
-- seed scripts can be run again from scratch. Development use only: it deletes all data.

DROP SCHEMA IF EXISTS public CASCADE;
CREATE SCHEMA public;
