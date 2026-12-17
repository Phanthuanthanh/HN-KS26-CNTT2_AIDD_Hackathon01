# PawCare Clinic — Requirements Specification, Edge Cases & Scope

## 1. System Constants & Seed Baseline
- Default system date: `TODAY = 2026-12-20` (`PAWCARE_TODAY`).
- Kennel pricing:
  - `SMALL`: `200,000` VND / night
  - `LARGE`: `250,000` VND / night
- Daily capacity limit: **4 `BOOKED` stays per `checkInDate` per `kennelType`** (`SMALL` and `LARGE` counted independently).
- Seed data (`database/init.sql`, 9 stays):
  - `#1` Milo (`SMALL`, `2026-12-25`, 2 nights, 400,000, `BOOKED`) — 5 days from `TODAY` (0% reschedule fee).
  - `#2` Bong (`SMALL`, `2026-12-22`, 3 nights, 600,000, `BOOKED`) — 2 days from `TODAY` (15% fee), eligible for `PAW10`.
  - `#3` Lucky (`LARGE`, `2026-12-20`, 2 nights, 500,000, `BOOKED`) — 0 days from `TODAY` (30% fee).
  - `#4` Kiki (`SMALL`, `2026-12-28`, 1 night, 200,000, `CANCELLED`) — tests conflict on cancelled stay.
  - `#5` Max (`LARGE`, `2026-12-15`, 2 nights, 500,000, `COMPLETED`) — tests conflict on completed stay & past date.
  - `#6`–`#9` Su, Bi, Na, Xoai (`SMALL`, `2026-12-26`, 1 night, 200,000, `BOOKED`) — 4/4 `SMALL` slots full on `2026-12-26`; `LARGE` still has 4/4 slots free; 1-night stays reject `PAW10`.

---

## 2. Database Schema Design

### Table `stays`
| Column | Type | Constraints / Default | Notes |
|---|---|---|---|
| `id` | `BIGINT` | `AUTO_INCREMENT PRIMARY KEY` | |
| `pet_name` | `VARCHAR(100)` | `NOT NULL` | |
| `owner_name` | `VARCHAR(100)` | `NOT NULL` | |
| `kennel_type` | `VARCHAR(10)` | `NOT NULL` | `SMALL` or `LARGE` |
| `check_in_date` | `DATE` | `NOT NULL` | `YYYY-MM-DD` |
| `nights` | `INT` | `NOT NULL` | `1..30` |
| `total_price` | `INT` | `NOT NULL` | `pricePerNight * nights` |
| `status` | `VARCHAR(20)` | `NOT NULL DEFAULT 'BOOKED'` | `BOOKED`, `CANCELLED`, `COMPLETED` |
| `reschedule_count` | `INT` | `NOT NULL DEFAULT 0` | Max `2` |
| `total_fee` | `INT` | `NOT NULL DEFAULT 0` | Accumulated reschedule fees |
| `discount` | `INT` | `NOT NULL DEFAULT 0` | Set on completion |
| `final_amount` | `INT` | `NOT NULL DEFAULT 0` | `totalPrice + totalFee - discount` |

### Table `reschedule_logs`
| Column | Type | Constraints / Default | Notes |
|---|---|---|---|
| `id` | `BIGINT` | `AUTO_INCREMENT PRIMARY KEY` | |
| `stay_id` | `BIGINT` | `NOT NULL`, FK -> `stays(id)` | |
| `old_date` | `DATE` | `NOT NULL` | Previous `check_in_date` |
| `new_date` | `DATE` | `NOT NULL` | Target `check_in_date` |
| `days_before` | `INT` | `NOT NULL` | `DAYS.between(TODAY, old_date)` |
| `fee` | `INT` | `NOT NULL` | Fee for this reschedule |
| `rescheduled_at` | `DATE` | `NOT NULL` | `TODAY` when performed |

---

## 3. REST API Contract

### Problem 1 — Core Stay Management
1. **`GET /api/stays?petName=&status=`** (`200 OK`)
   - Returns list of stays ordered by `id ASC`.
   - `petName`: optional; trimmed, case-insensitive substring match (`" milo "` matches `"Milo"`).
   - `status`: optional (null or blank means all); must be one of `BOOKED`, `CANCELLED`, `COMPLETED` (trimmed/exact enum check), otherwise `400`.
2. **`POST /api/stays`** (`201 Created`)
   - Body: `{ petName, ownerName, kennelType, checkInDate, nights }`
   - Validations (`400`): `petName`/`ownerName` non-blank; `kennelType` in `{SMALL, LARGE}`; `checkInDate` strict `YYYY-MM-DD` and `>= TODAY`; `nights` integer `1..30`.
   - Capacity (`409`): `count(BOOKED where checkInDate == date && kennelType == type) >= 4`.
   - Sets `totalPrice = pricePerNight * nights`, `status = BOOKED`, defaults `0` for fees/counts.
3. **`POST /api/stays/{id}/cancel`** (`200 OK`)
   - `404` if not found; `409` if `status != BOOKED`.
   - Updates `status = CANCELLED` (row preserved in MySQL) and returns updated stay.

### Problem 2 — Reschedule & History
4. **`POST /api/stays/{id}/reschedule`** (`200 OK`)
   - Body: `{ newDate }`
   - Order of checks:
     1. Stay exists -> else `404`.
     2. `status == BOOKED` -> else `409`.
     3. `daysBefore = DAYS.between(TODAY, stay.checkInDate) >= 0` -> if `< 0`, `409` (past check-in date).
     4. `rescheduleCount < 2` -> else `409` (max 2 reschedules).
     5. `newDate` strict `YYYY-MM-DD`, `newDate >= TODAY`, `newDate != stay.checkInDate` -> else `400`.
     6. Capacity on `newDate` for `stay.kennelType` (`BOOKED`) `< 4` -> else `409`.
   - Fee calculation (based on `daysBefore = DAYS.between(TODAY, oldDate)`):
     - `daysBefore >= 3`: `0`
     - `daysBefore == 1 || daysBefore == 2`: `Math.round(totalPrice * 0.15)`
     - `daysBefore == 0`: `Math.round(totalPrice * 0.30)`
   - Updates `checkInDate = newDate`, `rescheduleCount += 1`, `totalFee += fee`; inserts row into `reschedule_logs`.
   - Response (`200`): `{ stay, fee, history }` where `history` is all `RescheduleLog` items for `stay.id` ordered by `id ASC`.
5. **`GET /api/stays/{id}/reschedule-history`** (`200 OK`)
   - `404` if stay not found; otherwise returns `{ stayId, rescheduleCount, totalFee, history }`.

### Problem 3 — Completion (`PAW10`) & Daily Report
6. **`POST /api/stays/{id}/complete`** (`200 OK`)
   - Body: `{ loyaltyCode }` (optional).
   - `404` if not found; `409` if `status != BOOKED`.
   - `loyaltyCode` handling:
     - Null or blank -> `discount = 0`.
     - Trimmed value equals `"PAW10"`: if `nights < 2` -> `400`; else `discount = (int) Math.min(100_000L, Math.round(totalPrice * 0.10))`.
     - Any other non-blank code -> `400`.
   - Sets `discount`, `finalAmount = totalPrice + totalFee - discount`, `status = COMPLETED`, persists to MySQL, returns updated stay.
7. **`GET /api/reports/daily?date=YYYY-MM-DD`** (`200 OK`)
   - `date` missing/blank/invalid calendar date -> `400`.
   - Returns:
     - `date`
     - `capacity`: `{ small: { used, available, max: 4 }, large: { used, available, max: 4 } }` (counting `BOOKED` stays with `checkInDate == date`).
     - `revenue`: `{ completedCount, grossRevenue, totalRescheduleFee, totalDiscount, netRevenue }` (aggregating `COMPLETED` stays with `checkInDate == date`).

---

## 4. Edge Cases Checklist
- Filter `petName=" milo "` -> matches `"Milo"`; `status="INVALID"` -> `400`.
- Create with `"2026-02-31"` or `"2026-12-19"` (`< TODAY`) or `nights=0` or `nights=31` -> `400`.
- Create `SMALL` on `2026-12-26` -> `409` (4/4 full); create `LARGE` on `2026-12-26` -> `201` (0/4 -> 1/4).
- Cancel `#4` (`CANCELLED`) or `#5` (`COMPLETED`) -> `409`; cancel non-existent `#999` -> `404`.
- Reschedule `#1` (`2026-12-25`, 5 days) -> `fee = 0`; `#2` (`2026-12-22`, 2 days) -> `fee = 90000`; `#3` (`2026-12-20`, 0 days) -> `fee = 150000`.
- Reschedule 3rd time on same stay -> `409`.
- Reschedule `SMALL` to `2026-12-26` -> `409`; reschedule `LARGE` (`#3`) to `2026-12-26` -> `200` (separate capacity).
- Reschedule to `2026-12-19` (`< TODAY`), `"2026-02-30"`, or same `checkInDate` -> `400`.
- Complete `#2` (3 nights, 600,000) with `"PAW10"` -> `discount = 60000`, `finalAmount = 600000 + totalFee - 60000`.
- Complete a stay with `totalPrice = 1,500,000` (e.g. 6 nights LARGE) + `"PAW10"` -> `discount` capped at `100,000`.
- Complete a 1-night stay with `"PAW10"` -> `400`; complete with `"PAW20"` -> `400`.
- Reschedule or cancel after `COMPLETED` -> `409`.
- Daily report without `date` or with `date=2026-02-31` -> `400`.

---

## 5. Out of Scope (Explicitly Excluded)
- Authentication, user accounts, or role-based access control.
- Multi-night occupancy overlap across subsequent dates (`checkInDate + 1 .. checkInDate + nights - 1`); capacity is strictly per `checkInDate` and `kennelType` as specified in the exam.
- Changing the default `PAWCARE_TODAY` (`2026-12-20`).
- Deleting cancelled stays from MySQL.
- Editing `sample-agent.diff` or reading/committing `.env`.
