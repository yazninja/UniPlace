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
