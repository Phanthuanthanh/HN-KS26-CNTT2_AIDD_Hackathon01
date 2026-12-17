# PawCare Clinic — Implementation Plan

## Phase 0: Environment & Git Baseline (Done)
- Verified Java 17 (`17.0.12`), Gradle `8.14.6`, Node `v22.19.0`, `npm.cmd` `10.9.3`, MySQL `8.0.45` (port `3306` reachable).
- Initialized Git on `main` in `starter-kit/`, confirmed `pawcare-clinic/.env` is ignored by `.gitignore`, created baseline commit `e01c31e`.

## Phase 1: AI-Driven Guardrails & Specification
- Create `docs/conventions.md`, `docs/specification.md`, and `docs/plan.md`.
- **Verification:** Confirm all 4 problem specs, edge cases, error codes, and out-of-scope rules are documented before writing application code. Commit docs.

## Phase 2: Database Schema & Problem 1 (Core Stay Management)
- Extend `database/init.sql` (`stays` columns + `reschedule_logs` table) while preserving the exact 9 seed stays.
- Implement `KennelType`, `StayStatus`, `Stay`, `RescheduleLog`, `StayRepository`, `RescheduleLogRepository`, `ApiException`, `GlobalExceptionHandler`, `DateParser`, and `StayService`/`StayController` for list/filter, create, and cancel.
- **Verification:** Load `database/init.sql` into MySQL, start Spring Boot with `PAWCARE_TODAY=2026-12-20`, test `/api/health`, list/filter (`" milo "`, invalid status `400`), create (valid `201`, invalid date/nights `400`, full capacity `409`), and cancel (valid `200`, `CANCELLED`/`COMPLETED` `409`, missing `404`). Commit Phase 2.

## Phase 3: Problem 2 (Reschedule + History) & Problem 3 (Completion + Daily Report)
- Implement `rescheduleStay` and `getRescheduleHistory` in `StayService` and `StayController`.
- Implement `completeStay` (`PAW10`, `finalAmount`) and `ReportService`/`ReportController` (`GET /api/reports/daily`).
- **Verification:** Reset DB via `database/init.sql`, run real HTTP tests covering 0%/15%/30% fees, 3rd reschedule `409`, separate `SMALL`/`LARGE` capacity, `PAW10` cap & rejection on `< 2` nights, post-`COMPLETED` lock `409`, and daily report `2026-12-26` & `2026-12-29` + invalid date `400`. Commit Phase 3.

## Phase 4: React Frontend Integration & Build Verification
- Connect `frontend/src/App.jsx` and `frontend/src/styles.css` to all Backend APIs:
  - Create stay form + error/success banners.
  - Stay list with live filter (`petName`, `status`).
  - Row actions: Cancel, Reschedule (date input + submit), View Reschedule History (modal/panel), Complete (optional `loyaltyCode` input + submit).
  - Daily Report card showing `SMALL`/`LARGE` capacity (`used` / `available` / `4`) and the 5 `COMPLETED` revenue metrics.
- **Verification:** Install packages if needed, run `npm.cmd run build` cleanly with 0 errors, test end-to-end UI flows against running Backend + MySQL, verify persistence across page reload and zero console errors. Commit Phase 4.

## Phase 5: Problem 4 Critique, Real Evidence & Final Git Audit
- Analyze the 3 critical bugs in `sample-agent.diff` without modifying the file.
- Reset MySQL with `database/init.sql`, capture fresh real inputs & outputs for Problems 1–3, and complete `submission.md` (Sections 1–6).
- **Verification:** Run `git log --oneline`, `git diff --stat` (confirming `sample-agent.diff` untouched and no out-of-scope edits), and `git status` (clean working tree, `.env` and build artifacts excluded). Commit final `submission.md`.
