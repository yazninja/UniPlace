# Test strategy

Presented at M1 and kept up to date. The structure is yours; it must at least cover the points below.

## Risks and scope

Owner of this section: `Yaz (yazninja)`. In scope: the Matching &amp; Compliance Engine's six REST operations
(`/health`, `/eligibility`, `/match`, `/rank`, `/schedule/validate`, `/allowance`) called directly over HTTP,
plus the Portal → Engine call path. Out of scope for this owner: Portal source code and UI (white-box and
E2E are covered by the other two modules).

Highest risks: eligibility decisions that wrongly admit or reject a student, match scores that change who
is shortlisted, ranking tie-breaks, interview-slot overlap, and allowance arithmetic. These are all pure
rules with exact boundary values in `engine/openapi.yaml`, so they are cheap to test and expensive to get
wrong. The Engine is a black box (no source), so root causes here are inferred from responses and confirmed
with the white-box teammate where possible.

## Primary modules (three) and why

1. **Engine API — black-box, this owner.** The vendor's Jar has no source; the contract and HTTP responses
   are the only oracle. Test cases: `docs/test-cases.md` (`ENG-05`, `ENG-12`, `ENG-21` so far), automation
   in `portal/src/test/.../EngineApiTest.java`.
2. **Portal business rules — white-box, teammate.** Full source and vendor tests are available.
3. **Portal ↔ Engine integration / E2E — teammate.** Verifies that the Portal sends the right requests and
   handles Engine errors.

The split avoids two people testing the same behaviour twice and lets each module use its natural oracle.

### Module B: Companies, Postings and Applications (owner: Deema Shaath)

- **Scope:** COM-01 to COM-03, POS-01 to POS-07 and APP-01 to APP-08, with the non-functional requirements that
  apply to these screens: SEC-05 and SEC-07 (access control and escaping), USA-01, USA-02, USA-05 and USA-06
  (refusal messages, date format, confirmations, kept input) and PERF-01 for the posting and application lists.
- **Risks that drove it:** wrong eligibility or limit decisions that block a student from an internship or let an
  ineligible one through; one company changing or reading another company's data; recruiter-entered text executed
  in students' browsers; state changes that bypass `ApplicationStateMachine` (APP-06 says *whatever the channel*).
- **Approach:** reverse engineering first. Every `ApplicationService`, `PostingService` and `CompanyService`
  command and every controller handler was read to find where a rule is enforced (or not), then checked against
  the requirement text. Each candidate was confirmed black-box on the running system from a fresh `--reset`
  before it was reported, and automated as a white-box test.
- **Techniques:** boundary value analysis (seats, hours, allowance, dates, letter length, limits, threshold,
  deadline day), equivalence partitioning (GPA against the posting minimum, standing, search filters, company-name
  variants, roles), decision tables (company status × action), state transition testing (APP-06 transitions,
  including direct requests that the screens hide), access-control (IDOR) and injection tests, checklist reviews
  for usability, and a testability review of the requirements.
- **Levels and tools:** service-level integration tests (JUnit 5, Spring Boot test context, H2, Engine mocked with
  Mockito so each Portal rule is isolated), web-level tests (MockMvc through the real Spring Security chain),
  system-level checks on the running Portal (browser, plus a scripted HTTP session for repeatable evidence), and
  JaCoCo for coverage. The Engine is never mocked in system-level checks.
- **Oracle:** the Requirements; where the code and the Requirements disagree, the Requirements win. Tests that
  expose a confirmed defect are tagged `known-defect`, assert the requirement and are kept failing (see
  `tests/README.md`).
- **Test cases:** `docs/test-cases.md`, section 2 (53 cases, every one traced to a requirement ID).

### Module A: Users and Students (owner: Erin Chavez)

- **Scope:** USR-02 to USR-05 and STU-01 to STU-04, with the non-functional requirements that sit on the same
  screens: SEC-01 to SEC-04 and SEC-06 (hashes, CSRF, error pages, secrets in logs, uploads), plus the document
  handling that APP-04 relies on.
- **Risks that drove it:** someone logging in who should not be able to (lock-out, sessions), one user reading
  another user's record or documents, student data that is wrong when the Portal decides (standing, documents), and
  secrets leaving the system (logs, error pages).
- **Approach:** reverse engineering first. For every rule the code was read for the place where it is enforced,
  then its *sibling* was compared: creating a user versus changing a password, the edit form versus the save request,
  the form that checks the token versus the form that does not, the Log out button versus Spring's own logout.
  Each candidate was then confirmed on the running system from a fresh `--reset` with a scripted HTTP session
  (and a control case that behaves correctly) before it was reported, and automated as a white-box test.
- **Techniques:** boundary value analysis (password length, student number, GPA, credits, five failed logins),
  equivalence partitioning (username letter case, password classes, roles), state transition testing (logged in to
  logged out, unlocked to locked, GPA change to standing, no document to document), access-control (IDOR) testing,
  and configuration and log review.
- **Levels and tools:** service-level tests (JUnit 5, Spring Boot test context, H2), web-level tests (MockMvc
  through the real Spring Security chain, the same style as `SecurityTest`), `OutputCaptureExtension` to read the
  log, and `curl` with a cookie jar for the running system. No new library was added.
- **Oracle:** the Requirements. Tests that expose a confirmed defect are tagged `known-defect`, as in Module B.
- **Test cases:** `docs/test-cases.md`, section 5 (22 cases, every one traced to a requirement ID).

## Test levels, techniques and tools, and why

- **API level (black-box):** `java.net.http.HttpClient` + JUnit 5, calling the real Engine jar. No WireMock:
  mocked responses would only test our own assumptions, not the vendor's service.
- **Techniques:** equivalence partitioning (valid vs invalid payloads), boundary values (GPA/credits limits,
  document sizes, transcript day 180, slot durations, seats 500), decision tables for combined eligibility
  rules, negative tests for the `400` contract, and contract/schema checks against `openapi.yaml`.
- **Non-functional:** the contract says well-formed JSON never yields 500; repeated identical requests
  should give identical results (stateless service).
- **Tools:** `curl.exe` for manual reproduction and issue evidence; JUnit for automation; JaCoCo for Portal
  coverage. Every automated test name carries its case ID so `docs/test-cases.md` traces to code.

## Team organisation and Git workflow

One branch per module (for example `feature/api-tests`), commits named after the case ID (`ENG-05: ...`),
pull requests for review. Defects are filed the day they are found with `.github/ISSUE_TEMPLATE/defect.md`,
assigned to the member who discovered them, and linked to the test case. The AI usage log records prompts,
kept output and rejected output.

## Changes along the way (date, what changed, why)

- **2026-11-28:** Added `EngineApiTest` with three black-box cases, Javadoc explaining why each case exists,
  and a health guard that skips the class when the Engine is not running. Added the run commands to
  `tests/README.md` and the cases/traceability to `docs/test-cases.md`.
- **2026-11-28:** Local JDK 26 could not run the inherited JaCoCo 0.8.12 / Mockito 5.11.0 / Byte Buddy
  1.14.19 (unsupported class file major version 70; inline mocks failed on `SettingsService`). Updated only
  those three version properties in `portal/pom.xml` to 0.8.16 / 5.25.0 / 1.18.17 so the local JDK 26 can
  run the same commands; `mvnw test-compile` succeeded. **JDK 17 stays the recommended environment** and is
  what CI uses. Nothing in the recommended setup changed: `java.version` is still 17, Spring Boot is still
  3.3.5, and no application code was edited. Changing the framework would change the system under test and
  invalidate reproduction on a fresh `--reset` start.
- **2026-11-28:** Corrected ENG-05's expected score from 18 to 35: two required skills match (`java` after
  trimming/case-folding, plus `SQL`), so 70 × 2/4 = 35 with no nice-to-have term. The Engine's observed 48
  remains a candidate defect.
- **2026-12-01 (Deema):** Added a white-box *access-control sweep* to Module B: every controller handler was
  compared with its siblings for a missing `AccessGuard` call. Why: the edit form of a posting was protected but
  its save request was not, which a screen-only test cannot see (critical defect, POS-05).
- **2026-12-01 (Deema):** Added *direct-request* state-transition tests (a second browser tab, or a request the
  page no longer offers). Why: APP-06 applies "whatever the channel", and the withdraw button is hidden for an
  ACCEPTED application while the server still accepts the request (APP-08).
- **2026-12-01 (Deema):** Every defect report is now re-run on a *second* fresh `--reset` before it is filed,
  with only the steps in the report. Why: one draft (APP-02, withdrawn applications counted) only reproduced after
  an earlier step from another scenario; the second run caught it and the steps were rewritten.
- **2026-12-01 (Deema):** Introduced the `known-defect` JUnit tag and the `qa-defects` Maven profile. Why: tests
  that assert the requirement fail until the vendor fixes the code; excluding them from the default run keeps
  the vendor suite and CI meaningful (green means no regression), while `-Dqa.defects` still runs them as
  executable evidence for the issues.
- **2026-12-01 (Deema):** Added a requirements testability review to the Module B process (POS-07 "recently",
  NOT-04 vs OFF-02). Why: the Rubric counts specification defects, and an ambiguous requirement cannot give a test
  oracle.
- **2026-12-01 (Deema):** Took over the AI Assistant (AI-01 to AI-11), which had no owner in the team. Added a
  *stub provider* (test double) as a new tool, alongside the real-model runs. Why: what the Portal sends to the
  provider, and what it does with invalid or slow answers, cannot be observed or controlled with a real model;
  the stub makes those checks deterministic, free and reproducible by a grader without a key. Real-model runs
  were limited to the properties only a model shows (AI-04, AI-09), with the experiment's decision criterion
  committed before the first run (`tests/ai-eval/README.md`).
- **2026-12-01 (Deema; Yazle remains the module owner):** Extended the Engine API module from 3 to 28 designed
  cases (`EngineContractQaTest`, TC-ENG-101 to TC-ENG-125) to meet the minimum of 10 per primary module and to cover
  all five endpoints. Changes in approach: (1) one partition or boundary per case, so a failing case isolates one
  rule (this split Yazle's ENG-05 result into two separate defects, #45 and #50); (2) added a performance check
  (PERF-02, `tests/api/engine_perf.py`), because latency is only visible at the API level; (3) cross-checked the
  Engine contract against the Requirements, which exposed a specification gap (public holidays, #49).
- **2026-12-02 (Erin):** Took over Module A (Users and Students, with SEC-01 to SEC-06), which no one on the team had
  covered: the module list in `docs/ron-test-strategy.md` names people who are not in this repository, so it was
  not used as a source for roles. Added a *sibling comparison* to the reverse engineering step (compare the create path
  with the change path, the form with the save, the form with the token and the form without). Why: the Module B
  review showed that defects sit where two entry points to one rule are written separately, and Module A has many of
  them (password create and change, the two logout routes, the settings form). Every candidate was confirmed on
  the running system with a control case that behaves correctly, to separate a real defect from a wrong request.
  Two checks were added that the other modules did not need: reading the application log with
  `OutputCaptureExtension` (SEC-04) and a configuration review of `application.properties` (SEC-03, USR-04).


# UniPlace Acceptance Test Strategy

- **Course:** INFS4202 — Software Testing & Quality Assurance (Fall 2026)
- **System Under Test (SUT):** UniPlace Internship & Placement Portal (Spring Boot / H2, port `8080`) + Matching & Compliance Engine (`uniplace-engine.jar`, port `8081`) + AI Assistant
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

Module C is prioritized because offers combine deadlines, seat limits, cascading state changes, and allowance math; interviews depend on time windows, overlaps, and timezones; and admin/notifications control runtime settings, reporting, synthetic load data, and outbox delivery.

## 3. Test Levels, Techniques, and Tools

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
