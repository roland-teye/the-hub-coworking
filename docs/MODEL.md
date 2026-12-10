# The Hub Coworking: Data Model

## 1. Requirements

### 1.1 Stated in the brief

| ID | Requirement |
|---|---|
| R-1 | Show how well each room is used: hours booked as a share of hours available, including rooms nobody booked. |
| R-2 | Show the revenue each member brings (invoiced amounts per member, per month). |
| R-3 | Find members who use fewer hours than their plan includes. |
| R-4 | Reconstruct any booking and any invoice, including the plan the member was on when the invoice was raised. |
| R-5 | Tell which plan a member was on, on any given date. |
| R-6 | Never allow a room or desk to be booked twice for the same hour. The database itself must refuse it. |
| R-7 | When a booking or a price is changed, record who changed it and when. |
| R-8 | Support a virtual-office membership (business address and mail handling, no physical desk) alongside the physical plans without a rebuild. |
| R-9 | Decide where the free-form notes about members and companies should live. |

### 1.2 Implied by the brief

The brief does not name these, but the stated requirements cannot be met without them.

| ID | Implied need | Why it follows |
|---|---|---|
| I-1 | **Membership history**: each member's plans with the dates each one was valid. | R-4 and R-5 ask for the plan "at the time". A `plan` column on the member is overwritten when the plan changes, which is exactly how the business lost its history. |
| I-2 | **Plan price history**: fees and included hours with the dates they were valid. | R-7 asks who changed a price. If a fee is overwritten, any invoice raised under the old fee can no longer be explained (R-4). |
| I-3 | **Invoices keep a snapshot** of the plan and amounts they charged. | An invoice is a financial record. Its amount must not change because a plan or price changes later. |
| I-4 | **Cancelled bookings are kept, not deleted.** | Disputes include "I cancelled that". A deleted booking cannot be reconstructed (R-4). |
| I-5 | **An audit trail** recording who changed what, when, and the old and new values. | Stated for bookings and prices (R-7). Recording *who* requires a staff identity, which the current records do not have. |
| I-6 | **Rooms and desks as records of their own.** | R-1 includes rooms nobody booked. If rooms exist only as text inside bookings, an unbooked room does not exist at all. |
| I-7 | **One record per member, identified independently of their email.** | Members appear with inconsistent details across rows (F-2, F-3), and invoices reference them by email, which can change. |

---

## 2. What the sample data shows

Row numbers refer to `booking_id` in `data/bookings.csv` unless stated otherwise.

| ID | Finding | Evidence | Consequence for the design |
|---|---|---|---|
| F-1 | **Room A is double-booked** on 2025-02-20 at 11:00, by Nii Armah and by Zainab Musah. | bookings 44 and 45 | A database constraint must make this impossible. One of the two bookings cannot be loaded (A-3). |
| F-2 | **One person appears under two identities.** Linda Owusu appears as `linda@owusuco.com` and as `LINDA@owusuco.com`, the second with no company and no notes. | bookings 46 vs 5, 6, 13, 20, 24, 39 | Email must be unique regardless of letter case. Member details must be stored once. |
| F-3 | **Member details are repeated on every booking row** (name, company, email, plan, notes). | all of bookings.csv | An update anomaly: changing one member's notes means changing every one of their rows, and missing one leaves the data contradicting itself. Normalization removes this. |
| F-4 | **The plan column shows only the current plan.** Zainab's February rows say FLEX, but she was on RESIDENT until 2025-02-01. Bright's rows say STUDIO, but he was on RESIDENT until 2025-01-15. | bookings vs `plan_changes.csv` | Plans must be held as dated periods per member (I-1), not as a column on the booking or the member. |
| F-5 | **A member with invoices but no bookings.** `efua@greenghana.org` was invoiced 2,000 GHS for January and for February, but appears in no booking and has no name in any file. | invoices INV-015, INV-016 | Members must exist independently of bookings. She is the clearest case of "barely using what they pay for" (R-3), and the queries must not lose her through an inner join. Her missing details are resolved in A-6. |
| F-6 | **Invoices reference members by email**, and the billing month is the text `2025-01`. | `invoices.csv` | Invoices reference a surrogate member key, not an email. The billing period is stored as a date. |
| F-7 | **Invoices charge the plan held at the end of the month, with no proration.** Bright changed to STUDIO on 2025-01-15 and was billed the full STUDIO fee (2,000) for January. Zainab changed to FLEX on 2025-02-01 and was billed RESIDENT (900) for January and FLEX (300) for February. | INV-009, INV-003, INV-004, `plan_changes.csv` | Shows the billing rule the business actually uses (A-1). It also explains Zainab's dispute (R-4): January was billed under RESIDENT, February under FLEX. |
| F-8 | **Rooms and desks exist only as text** (`Room A`, `Desk 1`), with a separate type column. Every room in the data was booked at least once in February. | bookings.csv | A resource table is needed (I-6). The sample data alone cannot show a room with no bookings (A-5). |
| F-9 | **Notes are not reliable as data.** Tunde's note says he books Room B weekly, but he has one booking in February. | booking 43 | No query or rule should depend on note text. This supports the notes decision in A-13. |
| F-10 | **Changes are attributed to a role, not a person.** `changed_by` is "Manager". | `plan_changes.csv` | The audit trail needs a staff identity (I-5, A-11). |
| F-11 | **No overage was charged.** Plans define a price per extra room hour, but every invoice equals the plan's monthly fee, and no member exceeded their included room hours in February. | `plans.csv`, `invoices.csv` | The overage price must still be stored and versioned with the plan, but the sample invoices contain only the monthly fee. |
| F-12 | **Booking IDs are not in time order.** Rows 43 to 46 were added later with earlier dates. | bookings 43 to 46 | Order and filter by booking time, never by ID. |
| F-13 | **Bookings already follow the stated rules.** Every booking is on a weekday, on the hour, starting between 09:00 and 16:00. | all of bookings.csv | Consistent with whole-hour booking and the 09:00 to 17:00 opening hours stated in the business questions. |

---

## 3. Ambiguity log


### A-1. Which plan does an invoice charge when a member changes plan mid-month?

- **Options:** (a) prorate by days on each plan; (b) the plan held at the start of the
  month; (c) the plan held when the invoice is raised, at the end of the month.
- **Decision:** (c). Each invoice stores the plan and the amounts it charged as a snapshot.
- **Why:** It is the only rule that matches the business's own invoices (F-7). Storing
  the snapshot means a later plan or price change cannot alter an invoice already raised.

### A-2. Do "included room hours" include desk hours?

- **Options:** (a) room hours only; (b) room and desk hours together.
- **Decision:** (a). Only bookings of resources of type ROOM count against a plan's
  included hours.
- **Why:** The plan defines `included_room_hours` and charges overage per *room* hour.
  Desk use is the base of the membership, not a metered extra.

### A-3. What happens to the existing double-booking when the data is loaded?

- **Options:** (a) load neither booking; (b) keep the booking recorded first and reject
  the other; (c) move one booking to another room.
- **Decision:** (b). Booking 44 (Nii Armah) is kept because it has the lower booking ID,
  so it was recorded first. Booking 45 (Zainab Musah) is not loaded; the seed script
  includes it as an insert that is expected to fail, showing the constraint at work.
- **Why:** Moving a booking (c) would invent a fact the business never recorded, and
  dropping both (a) loses a booking that was valid. Keeping the first recorded booking
  follows first come, first served.

### A-4. Can a booking be cancelled, and what happens to it?

- **Options:** (a) delete the booking; (b) keep it with a status of CANCELLED.
- **Decision:** (b). A cancelled booking no longer holds the hour but stays in the
  database.
- **Why:** Reconstructing a disputed booking (R-4) includes bookings that were cancelled.
  As a consequence, the no-double-booking rule applies only to bookings that are not
  cancelled, so a cancelled hour can be booked again.

### A-5. How can "rooms nobody booked" be shown when every room was booked?

- **Options:** (a) rely on the sample data only; (b) add a room with no bookings as
  test data.
- **Decision:** (b). The resource table is the source of truth for which rooms exist.
  The seed data adds a room, *Room C*, marked as test data, with no bookings.
- **Why:** Requirement R-1 explicitly includes unbooked rooms. Without such a room, a
  query using an inner join would return the same result as a correct one, and the
  difference could not be shown. The extra room is labelled so it is not mistaken for
  business data.

### A-6. Who is the member with invoices but no other details?

- **Options:** (a) leave her invoices out; (b) load her as a member with the details
  that can be derived and mark the rest as unknown.
- **Decision:** (b). She is loaded as a member with the email `efua@greenghana.org`,
  the first name Efua taken from the email, and no company. Her plan is inferred as
  STUDIO from the 2,000 GHS invoice amount, valid from 2025-01-01.
- **Why:** Leaving her out would understate revenue (R-2) and hide the member who most
  clearly pays for what she does not use (R-3). The inference is recorded here so it can
  be corrected.

### A-7. Are `linda@owusuco.com` and `LINDA@owusuco.com` the same member?

- **Options:** (a) two members; (b) one member.
- **Decision:** (b). Email addresses are compared without regard to letter case, and
  booking 46 belongs to Linda Owusu.
- **Why:** Email addresses are case-insensitive in practice, and the name matches. Treating
  them as two members would split Linda's usage and revenue. The schema enforces
  case-insensitive uniqueness so this cannot recur.

### A-8. When did each membership start?

- **Options:** (a) leave start dates unknown; (b) assume each member held their
  earliest known plan from the first invoiced month.
- **Decision:** (b). Every member's earliest known plan starts on 2025-01-01. For Zainab
  this is RESIDENT and for Bright it is RESIDENT, the old plans in `plan_changes.csv`.
- **Why:** The membership history needs a start date for each period, and January 2025
  is the earliest month for which there is evidence (the invoices).

### A-9. Is "Freelance" a company?

- **Options:** (a) treat it as a company; (b) treat the member as having no company.
- **Decision:** (b). Company is optional for a member. Companies are stored as records of
  their own.
- **Why:** "Freelance" describes a way of working, not an organisation. Companies are
  modelled separately because notes show the business invoices some companies directly
  ("invoice to the company, attention accounts").

### A-10. What counts as "available hours" when measuring room use?

- **Options:** (a) every hour of the month; (b) weekday opening hours.
- **Decision:** (b). Weekdays from 09:00 to 17:00, as stated in the business questions.
  February 2025 has 20 weekdays, so each room has 160 available hours. Public holidays
  are not excluded.
- **Why:** It is the definition the business gave. Holidays are left out because the
  brief gives no holiday calendar.

### A-11. Who is "the Manager" in the audit trail?

- **Options:** (a) store the role as text; (b) record changes against a staff member.
- **Decision:** (b). A staff entity is introduced, and every audited change records the
  staff member who made it.
- **Why:** The manager asked to know *who* changed something. A role name cannot tell two
  people apart, and free text can be misspelled.

### A-12. How does the virtual-office plan fit alongside physical plans?

- **Options:** (a) a separate table for virtual memberships; (b) a plan is a row with a
  category (PHYSICAL or VIRTUAL) and the services it includes.
- **Decision:** (b). Plans are rows, so a new plan is new data, not a new table. A
  virtual plan has a category of VIRTUAL, no desk access and no included room hours,
  and it includes a business address and mail handling.
- **Why:** Members, memberships, invoices and audit work the same way for every plan.
  Splitting them by plan type would duplicate that structure and make every revenue
  query combine two tables.

### A-13. Where do the free-form notes go?

- **Options:** (a) columns on the member; (b) a notes table in the relational database;
  (c) a document store.
- **Decision:** Notes are not stored as columns on the member. The choice between (b)
  and (c) is argued in the design rationale.
- **Why:** The notes vary in shape and no business question depends on them (F-9).

### A-14. Can a booking cover more than one hour?

- **Options:** (a) one row per booked hour, as in the export; (b) a booking with a start
  and an end time in whole hours.
- **Decision:** (b). A booking has a start and an end, both on the hour, and the end is
  after the start. The sample bookings are each one hour long.
- **Why:** A member booking a room from 09:00 to 12:00 thinks of it as one booking, and
  cancels or disputes it as one. With (a), cancelling it means changing three rows that
  could disagree. The no-double-booking rule then becomes "no two active bookings for the
  same resource overlap in time"

  ### A-15. Should the database refuse bookings outside opening hours?

- **Options:** (a) a CHECK constraint allowing only weekdays from 09:00 to 17:00;
  (b) enforce only whole hours within one day, and leave opening hours to the
  booking screen.
- **Decision:** (b).
- **Why:** Whole hours and no double-booking are rules the business stated as absolute.
  Opening hours are a policy that changes (late openings, events, holidays), and a
  CHECK constraint would need a schema change each time. Utilization (R-1) still
  measures against weekday 09:00 to 17:00 hours as defined in A-10. If opening hours
  must be enforced later, they belong in a table of their own that the booking trigger
  reads.

  ### A-16. Can a virtual-office member book meeting rooms?

- **What the brief says:** the plan includes a business address and mail handling
  "but no physical desk". It says nothing about meeting rooms.
- **Options:** (a) virtual-office members may book meeting rooms; (b) they may book
  nothing.
- **Decision:** (a). Desks are refused by the booking trigger because the plan has no
  desk access. Rooms are allowed, and with no included room hours every room hour is
  charged at the plan's extra-hour rate. *To confirm.*
- **Why:** The brief only rules out the desk. Virtual-office members commonly need a room
  to meet clients at the address they use, and charging per hour fits the existing
  overage price. If the manager chooses (b), it is a new `includes_room_access` flag on
  the plan and one extra check in the trigger, not a change to any table's structure.

## 4. Conceptual ERD
 
The conceptual model shows the things the business cares about and how they relate,
without attributes or database details.
 
```mermaid
erDiagram
    COMPANY        |o--o{ MEMBER          : "employs"
    MEMBER         ||--o{ MEMBERSHIP      : "holds over time"
    PLAN           ||--o{ MEMBERSHIP      : "is held in"
    PLAN           ||--|{ PLAN_VERSION    : "is priced by"
    MEMBER         ||--o{ BOOKING         : "makes"
    RESOURCE       ||--o{ BOOKING         : "is reserved by"
    MEMBER         ||--o{ INVOICE         : "is billed by"
    PLAN_VERSION   ||--o{ INVOICE         : "is charged on"
    INVOICE        ||--|{ INVOICE_LINE    : "itemises"
    STAFF          ||--o{ AUDIT_ENTRY     : "makes change"
    MEMBER         |o--o{ NOTE            : "is described by"
    COMPANY        |o--o{ NOTE            : "is described by"
```
 
### Entities in business terms
 
| Entity | What it is | Requirement it serves |
|---|---|---|
| Company | An organisation some members belong to, which may be invoiced. | A-9 |
| Member | A person who holds a membership and books space. | R-2, R-3, I-7 |
| Plan | A kind of membership (FLEX, RESIDENT, STUDIO, and later VIRTUAL OFFICE). | R-8, A-12 |
| Plan version | The price and included hours of a plan for a period of time. A price change creates a new version; old versions are never changed. | I-2, R-7 |
| Membership | A period during which a member held a plan. A plan change ends one period and starts the next. | R-4, R-5, I-1 |
| Resource | A bookable room or desk. | R-1, I-6 |
| Booking | A member's reservation of one resource for a period of whole hours. Cancelled bookings are kept. | R-1, R-3, R-6, I-4 |
| Invoice | A monthly bill to a member, fixed to the plan version it charged. | R-2, R-4, I-3 |
| Invoice line | One charged item on an invoice: the monthly fee, or extra room hours. | R-4, F-11 |
| Staff | A person who works at The Hub and makes changes in the system. | R-7, A-11 |
| Audit entry | A record of one change: what changed, the old and new values, who and when. | R-7, I-5 |
| Note | A free-form note about a member or a company. Its final home is decided in the design rationale (A-13). | R-9 |
 
### Reading the cardinalities
 
- A member may belong to **no company or one** (`|o`), and a company may have many members.
- A member has **many memberships over time** but, at any one date, at most one. That
  "one at a time" rule cannot be drawn in an ERD; it is enforced in the schema.
- A plan has **at least one** version (`|{`): a plan without a price cannot be sold.
- An invoice has **at least one** line (the monthly fee).
- A booking belongs to exactly one member and one resource.
 
## 5. Logical ERD
 
The logical model adds attributes, keys and the rules each table must enforce. Names
are in `snake_case` as they will appear in PostgreSQL.
 
```mermaid
erDiagram
    COMPANY {
        bigint company_id PK
        text   name UK
    }
    MEMBER {
        bigint member_id PK
        bigint company_id FK "nullable"
        text   full_name
        citext email UK "case-insensitive"
        date   joined_on
    }
    PLAN {
        bigint  plan_id PK
        text    code UK "FLEX, RESIDENT, STUDIO, VIRTUAL"
        text    name
        text    category "PHYSICAL or VIRTUAL"
        boolean includes_desk_access
        boolean includes_business_address
        boolean includes_mail_handling
    }
    PLAN_VERSION {
        bigint  plan_version_id PK
        bigint  plan_id FK
        numeric monthly_fee_ghs
        int     included_room_hours
        numeric extra_room_hour_ghs
        date    valid_from
        date    valid_to "nullable = current"
    }
    MEMBERSHIP {
        bigint membership_id PK
        bigint member_id FK
        bigint plan_id FK
        date   valid_from
        date   valid_to "nullable = current"
    }
    RESOURCE {
        bigint  resource_id PK
        text    name UK
        text    resource_type "ROOM or DESK"
        boolean is_active
    }
    BOOKING {
        bigint    booking_id PK
        bigint    member_id FK
        bigint    resource_id FK
        timestamp starts_at "on the hour"
        timestamp ends_at "on the hour, after starts_at"
        text      status "ACTIVE or CANCELLED"
        timestamp created_at
    }
    INVOICE {
        bigint    invoice_id PK
        text      invoice_no UK
        bigint    member_id FK
        bigint    plan_version_id FK "plan charged"
        date      billing_month "first day of month"
        timestamp raised_at
        text      status "ISSUED or PAID"
    }
    INVOICE_LINE {
        bigint  invoice_id PK, FK
        int     line_no PK
        text    line_type "MONTHLY_FEE or EXTRA_ROOM_HOURS"
        numeric quantity
        numeric unit_price_ghs
    }
    STAFF {
        bigint staff_id PK
        text   full_name
        citext email UK
        text   role
        boolean is_active
    }
    AUDIT_ENTRY {
        bigint    audit_id PK
        text      table_name
        text      row_key
        text      action "INSERT, UPDATE or DELETE"
        jsonb     old_values
        jsonb     new_values
        bigint    changed_by FK "staff_id"
        timestamp changed_at
    }
    NOTE {
        bigint    note_id PK
        bigint    member_id FK "nullable"
        bigint    company_id FK "nullable"
        text      body
        bigint    written_by FK "staff_id"
        timestamp written_at
    }
 
    COMPANY      |o--o{ MEMBER       : "employs"
    MEMBER       ||--o{ MEMBERSHIP   : "holds"
    PLAN         ||--o{ MEMBERSHIP   : "held in"
    PLAN         ||--|{ PLAN_VERSION : "priced by"
    MEMBER       ||--o{ BOOKING      : "makes"
    RESOURCE     ||--o{ BOOKING      : "reserved by"
    MEMBER       ||--o{ INVOICE      : "billed by"
    PLAN_VERSION ||--o{ INVOICE      : "charged on"
    INVOICE      ||--|{ INVOICE_LINE : "itemises"
    STAFF        ||--o{ AUDIT_ENTRY  : "makes"
    STAFF        ||--o{ NOTE         : "writes"
    MEMBER       |o--o{ NOTE         : "about"
    COMPANY      |o--o{ NOTE         : "about"
```
 
### Rules the schema must enforce
 
These come from the requirements and the ambiguity log. Each one is enforced by the
database, not left to the application.
 
| Rule | Source | How (planned) |
|---|---|---|
| No two active bookings for the same resource overlap in time. | R-6, A-4, A-14 | Exclusion constraint on resource and time range, for active bookings only. |
| Bookings start and end on the hour, and end after they start. | F-13, A-14 | Check constraints. |
| A member holds at most one plan at any date. | R-5, I-1 | Exclusion constraint on member and date range. |
| A plan has at most one price version at any date. | I-2 | Exclusion constraint on plan and date range. |
| Email is unique regardless of letter case. | F-2, A-7 | `citext` with a unique constraint. |
| One invoice per member per billing month. | F-6 | Unique constraint on member and month. |
| A booking needs a plan held on the booking date, an active resource, and desk access to book a desk. | R-8, A-12 | Trigger on `booking` (the rule spans several tables, so a CHECK cannot express it). |
| A note is about exactly one member or one company. | A-13 | Check constraint. |
| Amounts, hours and quantities are not negative. | — | Check constraints. |
| An invoice charges the monthly fee once. | I-3 | Partial unique index on `invoice_line`. |
| A paid invoice is never deleted. | I-3 | Trigger on `invoice`. |
| Every change to bookings, prices, memberships and invoices names the staff member who made it. | R-7, A-11 | Audit trigger; a change without a staff member is refused. |
| The audit trail cannot be changed or deleted. | R-7 | Trigger on `audit_entry`. |
 
### How the history and audit needs are met
 
| Question the business asks | Where the answer lives |
|---|---|
| Which plan was a member on, on a date? | The `membership` row whose date range contains that date. |
| What did that plan cost then? | The `plan_version` row valid on that date. |
| Why does January's invoice differ from February's? | Each invoice points to the `plan_version` it charged, and its lines show the amounts. |
| What happened to a disputed booking? | The booking is never deleted; its status shows a cancellation, and the audit entries show every change. |
| Who changed a booking or a price, and when? | `audit_entry`, written by database triggers. The application names the staff member for each transaction, and a change that names no one is refused. |
 