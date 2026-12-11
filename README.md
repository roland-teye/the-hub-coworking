# The Hub Coworking

The Hub rents meeting rooms and desks by the hour to
members on monthly plans. This project replaces its calendar and spreadsheet with a
PostgreSQL database that answers the manager's questions, can never double-book a room
or desk, and can reconstruct any booking or invoice, including who changed it and the
plan the member was on at the time.

## Where to find each deliverable

| Deliverable | Location |
|---|---|
| Requirements, data findings, ambiguity log, conceptual and logical ERDs | [docs/MODEL.md](docs/MODEL.md) |
| Design rationale, virtual-office plan, notes recommendation | [docs/DESIGN.md](docs/DESIGN.md) |
| Schema (DDL), in run order | [db/schema/](db/schema) |
| Seed data and the double-booking check | [db/seed/](db/seed) |
| Answers to the business questions | [db/queries/business_questions.sql](db/queries/business_questions.sql) |
| Java data-access layer, demo and tests | [app/](app) |
| Improvement: monthly member usage report | [db/schema/04_member_usage_report.sql](db/schema/04_member_usage_report.sql) |
| The questions and original data from the business | [BUSINESS_QUESTIONS.md](BUSINESS_QUESTIONS.md), [data/](data) |

## Prerequisites

- PostgreSQL 17 (the steps below run it in Docker)
- JDK 21 and Maven 3.9 or later
- A SQL client such as pgAdmin, or `psql`

## 1. Start PostgreSQL

```bash
docker run --name labdb -e POSTGRES_PASSWORD=<choose a password> -p 5433:5432 -d postgres:17
```

The database is then reachable on `localhost:5433` as user `postgres`.
Use password chosen here in environment variable password

## 2. Build the database

Run these scripts in this order against your database (in pgAdmin: Query Tool, open the
file, Execute):

1. `db/reset.sql` (removes everything; development use only)
2. `db/schema/01_core_entities.sql`
3. `db/schema/02_membership_and_booking.sql`
4. `db/schema/03_invoicing_audit_and_notes.sql`
5. `db/schema/04_member_usage_report.sql`
6. `db/seed/01_seed_data.sql`
7. `db/seed/02_double_booking_check.sql`

The last script tries to load the double-booking found in the original data and should
report: `Refused as expected: conflicting key value violates exclusion constraint
"booking_no_double_booking"`.

The seed script runs as one transaction and checks its own row counts, so it either
loads completely or not at all.

## 3. Answer the business questions

Run `db/queries/business_questions.sql`. Each query has a one-line note above it. The improvement report runs
for any month:

```sql
SELECT * FROM member_usage_for_month(DATE '2025-02-01');
```

## 4. Configure the Java application

Settings come from environment variables, so no credentials are stored in the code.

| Variable | Purpose |
|---|---|
| `HUB_DB_URL`, `HUB_DB_USER`, `HUB_DB_PASSWORD` | The database the demo uses, for example `jdbc:postgresql://localhost:5433/postgres` |
| `HUB_TEST_DB_URL`, `HUB_TEST_DB_USER`, `HUB_TEST_DB_PASSWORD` | A separate database for the tests; its name must contain `test` |

`.env` is listed in `.gitignore` and must never be committed. Load it into your shell
before running Maven:

```bash
set -a; source .env; set +a
```

## 5. Run the demo

```bash
cd app
mvn -q compile exec:java
```

The demo creates, reads, updates and deletes a member, and creates, reads, moves and
cancels a booking. It also shows the database refusing a duplicate email, deleting a
member with history, a booking not on the hour, and the double-booking from the original
data. It can be run repeatedly.

## 6. Run the tests

Create the test database once:

```bash
docker exec -it labdb psql -U postgres -c "CREATE DATABASE hub_test;"
```
assuming the container name from when creating main database.
Then, with the `HUB_TEST_DB_*` variables loaded:

```bash
cd app
mvn test
```

Before every test, the test database is rebuilt from the scripts in `db/`, so each test
starts from the seed data and the tests check the real schema and constraints. The tests
refuse to run against a database whose name does not contain `test`.

## Repository layout

```
data/           the business's original exports, unchanged
docs/           MODEL.md (data model) and DESIGN.md (rationale)
db/
  reset.sql     drops everything, for a clean rebuild
  schema/       tables, constraints, triggers and the usage report, in run order
  seed/         cleaned seed data and the double-booking check
  queries/      answers to the business questions
app/            Java 21 data-access layer (JDBC), demo and tests
  src/main/java/com/amalitech/hub/
    config/       settings from environment variables
    model/        records for members and bookings
    persistence/  DAO interfaces and their JDBC implementations
    HubDemo.java  the runnable demo
  src/test/java/  unit tests and DAO tests against a real database
```