# UniPlace Acceptance Test Strategy

- **Course:** INFS4202 — Software Testing & Quality Assurance (Fall 2026)
- **System Under Test (SUT):** UniPlace Internship & Placement Portal (Spring Boot / H2, port `8080`) + Matching & Compliance Engine (`uniplace-engine.jar`, port `8081`) + AI Assistant
- **Owner:** Ronna (`track-ronna-interviews-offers`) in coordination with Sahar, Ameera, and Farah
- **Last Updated:** 29/11/2026

## 1. System Model Summary

- **UniPlace Portal (`:8080`):** Java 17/21 Spring Boot application with Thymeleaf UI, Spring Data JPA, and H2 database. Handles UI, business rules, authentication/sessions, file uploads, audit logs, and scheduled jobs (`MaintenanceScheduler`).
- **Matching & Compliance Engine (`:8081`):** Stateless REST service (`engine/openapi.yaml`) called by the Portal for eligibility (`POST /eligibility`), skill match (`POST /match`), ranking (`POST /rank`), interview slot validation (`POST /schedule/validate`), and allowance (`POST /allowance`). Settings values travel in requests from the Portal.
- **AI Assistant:** Calls an OpenAI-compatible provider or built-in simulated provider for letter feedback and interview questions.

## 2. Risks and Scope

| ID | Risk Description | Related Reqs | Likelihood | Impact | Score | Test & Verification Response |
| :--- | :--- | :--- | :---: | :---: | :--- | :--- |
| **R-01** | Broken access control / IDOR across roles or endpoints | `USR-05`, `SEC-05` | 3 | 3 | **9** | Role access tests, cross-user IDOR checks, controller guard inspection |
| **R-02** | Portal–Engine integration defects (missing fields, offset-less timestamps as UTC, swallowed errors) | `REL-01`, `INT-05`, `APP-04`, `OFF-05` | 3 | 3 | **9** | Direct API tests (`tests/api`), fault-injection tests, slot & allowance checks |
| **R-03** | Incorrect allowance & penalty math or static/stale settings | `OFF-05`, `OFF-07`, `ADM-01`, `MAINT-02` | 3 | 3 | **9** | EP & BVA on duration, transport supplement, cap, penalty %, and live Settings edits |
| **R-04** | Invalid state transitions, cascading offer/seat bugs, or last-seat race conditions | `APP-06`, `OFF-02..04`, `COM-02` | 3 | 3 | **9** | State-transition checks, expiry/cascade checks, concurrent last-seat tests |
| **R-05** | AI prompt injection, PII leakage, or unvalidated/cached responses | `AI-03..09`, `REL-03` | 2 | 3 | **6** | Repeated evaluation runs, injection tests, cache & timeout checks |
| **R-06** | Unbounded lists, slow queries under load, or missing UI labels/confirmations | `PERF-01..05`, `USA-01..08` | 2 | 2 | **4** | Synthetic 1,000+ record generation (`ADM-05`), latency checks, UI checks |

- **In Scope:** Functional and non-functional requirements in Sections 1–3, with primary test-case design focus on Module C (`INT-01..05`, `OFF-01..07`, `NOT-01..05`, `ADM-01..05`) plus `PERF` and `USA` checks.
- **Out of Scope:** Exhaustive OS/browser matrix combinations (`COMP-01`), live external SMTP delivery beyond non-blocking failure handling (`NOT-05`), and unagreed edits to vendor source code.

## 3. Primary Modules & Rationale

- **Sahar (`track-sahar-arch-ai`):** Architecture, AI Assistant (`AI-01..11`), Reliability/Maintainability (`REL`, `MAINT`), AI usage log, Report Q1 & Use of AI.
- **Ameera (`track-ameera-users-students`):** Module A (`USR-01..05`, `STU-01..04`), Security (`SEC-01..07`), Portal white-box tests (`portal/src/test`), Report Q3/Q4.
- **Farah (`track-farah-postings-apps`):** Module B (`COM-01..03`, `POS-01..07`, `APP-01..10`) & Engine black-box API tests, Report Q5 & Lessons Learned.
- **Ronna (`track-ronna-interviews-offers`):** Module C (`INT-01..05`, `OFF-01..07`, `NOT-01..05`, `ADM-01..05`), `docs/test-strategy.md`, JaCoCo coverage (`MAINT-01`) & `tests/README.md`, 1,000-record load checks (`ADM-05`, `PERF-01`), and Report Q2.

Module C is prioritized because offers combine deadlines, seat limits, cascading state changes, and allowance math; interviews depend on time windows, overlaps, and timezones; and admin/notifications control runtime settings, reporting, synthetic load data, and outbox delivery.

## 4. Test Levels, Techniques, and Tools

| Test Level | Techniques Applied | Tools Chosen | Rationale & Rejected Alternatives |
| :--- | :--- | :--- | :--- |
| **Unit / White-Box (Portal)** | EP, BVA, state transition, branch/line checks | JUnit 5, Mockito, JaCoCo | Checks Portal logic and `MAINT-01` (>= 70% service line coverage). Rejected PIT mutation testing due to time limits. |
| **Integration (Portal ↔ Engine)** | Contract/field checks, fault injection (Engine stopped) | Spring Boot test / HTTP checks against `uniplace-engine.jar` | Catches mapper/contract mismatches (`REL-01`, `INT-05`, `OFF-05`). |
| **Black-Box API (Engine)** | EP, BVA, decision tables, negative/invalid inputs | `pytest` + `requests` (`tests/api`) | Engine source is closed; `pytest` fits CLI/CI and parameterized cases. Rejected Postman-only runs for weaker automation. |
| **System / E2E (UI)** | Scenario flows, role/boundary checks, UI checks | Browser + Playwright / HTTP checks | Verifies end-to-end behavior on the running system. Rejected Selenium due to heavier setup. |
| **Non-Functional (Perf & Sec)** | Load/latency checks with +1,000 records, security/UI checks | `k6` / timing checks, browser DevTools, `curl` | Checks `PERF-01..05`, `SEC-01..07`, and `USA-01..08`. |
| **AI Evaluation** | Repeated property runs, injection/privacy/cache checks | Python eval script + `ai-eval/` | Checks multi-run consistency (`AI-09`) and caching (`AI-08`). |

## 5. Entry and Exit Criteria

- **Entry Criteria:** Clean start via `start.cmd --reset` (`start.sh --reset`), Portal (`:8080`) and Engine (`:8081`) up, seeded accounts available, and test cases ready.
- **Exit Criteria:** Every requirement in Module C has at least one executed test case, reproducible defects are filed in GitHub Issues with labels and `--reset` steps, JaCoCo coverage and `tests/README.md` are completed, and AI usage log entries and report sections are ready for PR/merge.

## 6. Team Organization & Git Workflow

- Work on dedicated track branches (`track-ronna-interviews-offers`, etc.) and merge to `main` via Pull Request after review.
- Keep module test cases (`docs/test-cases-module-c.md`) and report drafts (`docs/report-ronna.md`) in separate files until final merge.
- Include requirement IDs and issue numbers in commits/PRs (e.g., `Refs #12`). Never commit secrets, API keys, or `portal/data/`.

## 7. Defect Triage & Reporting Process

1. Reproduce from a clean `--reset` using relative dates and seeded accounts.
2. Check existing GitHub Issues first; close duplicates with a comment and `duplicate` label.
3. Fill `.github/ISSUE_TEMPLATE/defect.md` with `[REQ-ID]` in the title, numbered steps, expected/actual results, evidence, suspected cause, technique, and assignee set to the discoverer.
4. Apply one category label, one `severity:*` label, and one `priority:*` label.
5. Have a teammate re-verify reproduction when possible.

## 8. Changes Along the Way

| Date | Change Made | Rationale |
| :--- | :--- | :--- |
| **29/11/2026** | Set up risk-based test strategy for Module C (`INT`, `OFF`, `NOT`, `ADM`) on branch `track-ronna-interviews-offers`. | Prevents file conflicts across the 4-member team while focusing on high-risk workflows. |
| **29/11/2026** | Added explicit Portal–Engine timezone/contract checks, static-cache reload checks, last-seat concurrency checks, and 1,000-record pagination checks. | High-risk integration, caching, concurrency, and unbounded-list behaviors require targeted verification beyond basic UI flows. |