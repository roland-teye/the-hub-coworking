# The Hub Coworking: Design Rationale


## 1. What the design had to achieve

The manager asked for three things: answers to her questions, a database that can never
double-book, and the ability to reconstruct any booking and invoice, including who changed
it and the plan the member was on at the time. Her current records fail all three because
they store each fact many times and overwrite history (F-3, F-4). Every decision below
serves one of those three goals.

---

## 2. Key modelling decisions

### 2.1 History is stored as dated rows, never overwritten

A member's plan and a plan's price both depend on **the date**. Storing them as single
columns (`member.plan`, `plan.monthly_fee`) is what lost the business its history: when
Zainab moved to FLEX, her old plan disappeared and her January invoice could no longer be
explained.

- `membership` holds one row per period a member held a plan (`valid_from`, `valid_to`).
- `plan_version` holds one row per period a plan had a given price and included hours.
- A change closes the current row and opens a new one. Nothing is updated in place.

Both use half-open periods (`valid_to` excluded, NULL meaning "current"), so one period
ends exactly where the next begins, with no gap and no overlap. An exclusion constraint
guarantees a member holds at most one plan, and a plan has at most one price, on any date.
That guarantee is what makes "which plan was Bright on, on 2025-01-10?" (Q5) a simple
lookup with exactly one answer.

### 2.2 Invoices are snapshots

An invoice points to the `plan_version` it charged, and its lines record the amounts
actually charged. A later price change or plan change cannot alter an invoice already
raised. The billing rule (the plan held on the last day of the month, A-1) was taken from
the business's own invoices.

This is what settles Zainab's dispute (Q4): January's invoice points to RESIDENT at
900 GHS, February's to FLEX at 300 GHS, and her membership history shows the change on
1 February.

### 2.3 A booking is a time range, and the database refuses overlaps

The export stores one row per booked hour. I store a booking as a start and an end on the
hour (A-14), because members book, cancel and dispute a 09:00 to 12:00 booking as one
thing. The no-double-booking rule then becomes "no two active bookings of the same
resource overlap in time", enforced by an exclusion constraint:

```sql
EXCLUDE USING gist (resource_id WITH =, tsrange(starts_at, ends_at, '[)') WITH &&)
    WHERE (status = 'ACTIVE')
```

The rule lives in the database, not in Java, because an application check
("is the room free? then insert") has a race: two staff members booking at the same
moment both see the room free and both insert. That is how the existing double-booking
happened (F-1). The constraint is checked by PostgreSQL itself, so the second booking
always fails, whatever application or tool sends it. `db/seed/02_double_booking_check.sql`
replays the real double-booking from the data and shows it refused.

### 2.4 Bookings are cancelled, never deleted

A cancelled booking keeps its row with a status of CANCELLED and the time it was
cancelled (A-4). Disputes include "I cancelled that", which cannot be answered once the
row is gone. Because the exclusion constraint only counts active bookings, a cancelled
hour can be booked again. In the Java layer, `cancel` is therefore the delete operation
for bookings.

### 2.5 The audit trail is written by the database

Every insert, update and delete on `booking`, `plan_version`, `membership` and `invoice`
is recorded by a trigger in `audit_entry`, with the old and new row, the time and the
staff member. The application names the staff member for each transaction
(`set_config('app.staff_id', ..., true)`), and a change that names no one is refused.

### 2.6 Keys and identity

Every table has a surrogate key (`GENERATED ALWAYS AS IDENTITY`), and the business's own
identifiers (email, plan code, room name, invoice number) are protected by unique
constraints. Emails and names use `citext`, so
`LINDA@owusuco.com` and `linda@owusuco.com` are the same value and cannot both exist.

---

## 3. Normalization

Two deliberate choices look like exceptions and are not:

- `invoice_line.unit_price_ghs` repeats the price from the plan version. It records what
  was **charged**, which is a separate fact from what the price list says: it allows a
  discount or correction and keeps the invoice fixed whatever happens to prices later.
- `audit_entry` stores old and new rows as `jsonb`. The audit records rows from several
  tables, including columns added in future, is written once, never updated and read by
  people rather than joined.

---

## 4. Constraints that make the rules true by design

| Business rule | Enforced by |
|---|---|
| A room or desk is never booked twice for the same hour | Exclusion constraint on `booking` |
| Bookings are whole hours on one day | Check constraints |
| A member holds one plan at a time; a plan has one price at a time | Exclusion constraints |
| One member per email, in any letter case | `citext` and a unique constraint |
| A booking needs a plan on that date; desks need a plan with desk access | Trigger on `booking` |
| A virtual plan never includes a desk | Check constraint on `plan` |
| One invoice per member per month, one monthly fee per invoice | Unique constraints |
| Paid invoices and the audit trail cannot be deleted | Triggers |
| Every change names the staff member who made it | Audit trigger |


## 4. Taking on the virtual-office membership without a rebuild

The brief says a virtual-office membership is coming: a business address and mail
handling, but no physical desk. The design was shaped so that this is **new data, not
new structure**.

**What is already in place**

- A plan is a row, not a column or a table, with a category (`PHYSICAL` or `VIRTUAL`) and
  flags for desk access, business address and mail handling.
- A check constraint already forbids a virtual plan with desk access.
- The booking trigger already refuses a desk booking on a plan without desk access, and
  still allows meeting rooms (A-16).

**What launching it takes**

```sql
INSERT INTO plan (code, name, category, includes_desk_access,
                  includes_business_address, includes_mail_handling)
VALUES ('VIRTUAL_OFFICE', 'Virtual Office', 'VIRTUAL', false, true, true);

INSERT INTO plan_version (plan_id, monthly_fee_ghs, included_room_hours,
                          extra_room_hour_ghs, valid_from)
SELECT plan_id, 250, 0, 60, DATE '2025-04-01'
  FROM plan WHERE code = 'VIRTUAL_OFFICE';
```

(The fee and rates are placeholders until the manager sets them.) A member joins or moves
to it with a `membership` row, exactly like any other plan change.

## 5. Where the free-form notes should live

**Recommendation: keep them in PostgreSQL, in the `note` table, not in a separate
document store.**

### What the notes are

The notes in the data are short sentences about a member or a company: a preference
("prefers the window desk"), a special arrangement ("brings a dog on Fridays
(approved)"), a billing instruction ("invoice to the company, attention accounts"). Their
shape varies, which is why the manager wondered whether they belong in the main database.

### Why PostgreSQL

1. **They belong to rows that already live here.** Every note is about a member or a
   company. In PostgreSQL a foreign key guarantees a note always points to a real member,
   and a check constraint guarantees it is about exactly one of them. A document store
   would hold copies of member ids with nothing to stop them going stale.
2. **Varying shape does not need a document store.** A `text` body holds any sentence.
3. **The volume is tiny.** A coworking space has tens or hundreds of members and a few
   notes each. Document stores earn their place at large scale or with very high write
   rates; neither applies here.
4. **One system to run and protect.** Notes contain personal information. Keeping them
   in the same database means one backup, one set of access rules and one place to
   answer a data-protection request. A second database adds running cost, a second
   backup and a second security boundary for no gain.
5. **No question depends on them.** None of the business questions reads the notes, and
   the data shows they are unreliable as data (Tunde's note says he books weekly; he
   booked once, F-9). They are context for staff, not inputs to reports.

### When a document store would be the right call

If notes became large, independent documents (scanned contracts, long call transcripts)
with their own search needs and no joins to members, or if volumes grew by orders of
magnitude, a document store or file storage would be worth its cost. Neither is the case.

## 6. Data-access layer

- **Parameterized SQL only.** Every statement is a `static final` constant with `?`
  placeholders; no input is ever concatenated into SQL, so SQL injection is not possible.
- **Safe resources.** Connections, statements and result sets are closed with
  try-with-resources on every path, including failures.
- **Database rules, Java messages.** The DAOs never re-check a rule the database
  enforces. They attempt the change and translate the refusal by its SQLState and
  constraint name into a business exception (`BookingConflictException`,
  `DuplicateEmailException`, `MemberHasHistoryException`), keeping the original error as
  the cause.
- **Audited writes in one transaction.** `AuditedTransaction` names the staff member and
  performs the change in the same transaction, and rolls back on any failure.
- **Configuration from the environment.** Database credentials are never in the code or
  the repository, and the settings object never prints the password.

## 7. Improvement beyond the brief: the monthly member usage report

`member_usage_for_month(month)` shows, for any month, each member's plan, included room
hours, booked hours, unused hours, extra hours and the extra charge owed. Its value to
The Hub:

- **Revenue not collected today.** Plans define a price per extra room hour, but nothing
  calculates it and no invoice has ever included it (F-11). The report gives the exact
  amount, priced from the plan version in force, ready to become an invoice line.
- **Members likely to leave.** Efua pays 2,000 GHS a month and booked nothing in February;
  Bright used 4 of 30 hours. The report lists members by unused hours, so the manager can
  act before they cancel, for example by suggesting a better-fitting plan.
- **Any month, no SQL.** The manager's under-use question becomes one call with a month.

A partial index on active bookings by start time keeps this and the monthly queries fast
as booking history grows, since bookings are never deleted.
