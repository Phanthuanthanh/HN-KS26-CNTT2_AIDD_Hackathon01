# PawCare Clinic — Project Conventions & AI Guardrails

## 1. Tech Stack & Runtime Boundaries
- **Backend:** Java 17 (`C:\Program Files\Java\jdk-17`), Spring Boot `3.3.5`, Gradle `8.14.6`, port `8080`.
- **Database:** MySQL `8.0`, schema `pawcare_db`, `spring.jpa.hibernate.ddl-auto=update`, `spring.jpa.open-in-view=false`.
- **Frontend:** React `18.3.1`, Vite `5.4.10`, port `5173`, `/api/*` proxied to `http://localhost:8080`.
- **System Date (`TODAY`):** Always read from `${pawcare.today:2026-12-20}` (backed by `PAWCARE_TODAY`). Never call `LocalDate.now()` in business logic.

## 2. Naming & Code Structure
- All new files, classes, methods, variables, endpoints, and MySQL tables/columns must use clear, meaningful **English** identifiers.
- Backend layered structure under `com.pawcare`:
  - `entity/`: JPA entities (`Stay`, `RescheduleLog`, `KennelType`, `StayStatus`).
  - `repository/`: Spring Data JPA repositories (`StayRepository`, `RescheduleLogRepository`).
  - `dto/`: Request and response records/classes using `camelCase` field names matching `frontend/src/App.jsx`.
  - `service/`: Transactional business logic (`StayService`, `ReportService`, `DateParser`).
  - `controller/`: REST controllers (`StayController`, `ReportController`, `HealthController`).
  - `exception/`: `ApiException` and `GlobalExceptionHandler`.
- Keep HTTP methods within `GET, POST, PUT, DELETE, OPTIONS` to stay compatible with `CorsConfig.java`.

## 3. Input Validation & Error Contract (Verifiable)
- **Error JSON format:** Every 4xx error must return `{ "error": "<clear message>" }`.
- **HTTP status mapping:**
  - `400 Bad Request`: missing/blank required fields, invalid enum (`kennelType`, `status`), non-integer or out-of-range `nights` (`1..30`), invalid date format or impossible calendar date (e.g. `2026-02-31`), date `< TODAY`, `newDate == checkInDate`, invalid `loyaltyCode`, or `PAW10` on `nights < 2`.
  - `404 Not Found`: `stayId` does not exist.
  - `409 Conflict`: invalid state transition (cancelling/rescheduling/completing non-`BOOKED` stay), capacity full (`>= 4` `BOOKED` stays of same `kennelType` on target date), reschedule limit reached (`>= 2`), or rescheduling a stay whose `checkInDate < TODAY`.
- **Strict Date Parsing:** Parse dates with `DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)` after trimming whitespace. Never use lenient parsing.
- **Integer Money Rounding:** Percentages (`15%`, `30%`, `10%`) use `Math.round(...)` to integer VND (`int`).

## 4. Database & Seed Integrity
- Keep the 9 sample stays in `database/init.sql` unchanged in `id`, `pet_name`, `owner_name`, `kennel_type`, `check_in_date`, `nights`, `total_price`, and `status`.
- New columns on `stays` (`reschedule_count`, `total_fee`, `discount`, `final_amount`) must default to `0` (`NOT NULL DEFAULT 0` / `NULL` safe) so re-running `database/init.sql` works seamlessly with `ddl-auto=update`.

## 5. Security, Secrets & Git Discipline
- **Never** open, print, log, or commit `pawcare-clinic/.env`.
- **Never** modify `sample-agent.diff`.
- **Never** commit `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, or `frontend/dist/`.
- Every milestone must be committed separately on `main`, and all reported outputs in `submission.md` must come from actual execution against the reset 9-row seed dataset.
