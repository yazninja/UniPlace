# Automated tests

Every command below runs from a fresh clone. Use a JDK 17 (Java 21 also works); on Windows replace `./mvnw` with
`.\mvnw.cmd` and `./start.sh` with `.\start.cmd`. Every test names, in its display name or Javadoc, the designed
test case it implements (`docs/test-cases.md`) and the requirement ID it checks.


## Suites at a glance

| Suite | Level | Technique | Location | Command |
| --- | --- | --- | --- | --- |
| Vendor tests + QA regression tests | Unit and service integration (white-box) | Branch and statement checks, BVA, EP, decision tables, state transitions | `portal/src/test` | `cd portal && ./mvnw test` |
| QA known-defect tests | Service and web layer (white-box) | Requirement-based oracles that fail on confirmed defects | `portal/src/test`, tag `known-defect` | `cd portal && ./mvnw test -Dqa.defects -Dmaven.test.failure.ignore=true` |
| Engine API tests | API (black-box) against the real Engine | EP, BVA, negative tests against `engine/openapi.yaml` | `portal/src/test/java/com/halcyon/uniplace/engine/EngineApiTest.java` | Start the Engine (below), then `cd portal && ./mvnw test -Dtest=EngineApiTest` |
| AI Assistant evaluation | AI / integration | Repeated runs against properties that must always hold | `tests/ai-eval/` | See `tests/ai-eval/README.md` |

## 1. Portal tests (default run, also run by CI)

```bash
cd portal
./mvnw test
```

- Runs the vendor's suite and the QA regression tests (`PostingsCompaniesQaTest`, `ApplicationsQaTest`,
  `ModuleBSecurityQaTest`, and the others listed in `docs/test-cases.md`). All of them are expected to pass.
- The Engine API tests skip themselves (JUnit assumption) when the Engine is not running, so this command needs
  nothing but a JDK.
- Reports: JUnit XML in `portal/target/surefire-reports/`, coverage in `portal/target/site/jacoco/index.html`.
- The GitHub Actions workflow **Tests** (`.github/workflows/tests.yml`) runs the same command on every push and
  pull request and uploads both reports as the `portal-reports` artifact.

## 2. Known-defect tests (expected to fail)

Tests tagged `@Tag("known-defect")` assert what the Requirements say and fail on the vendor's current code; each
one demonstrates a defect reported in GitHub Issues. `portal/pom.xml` excludes this tag from the default run so
that CI stays green while the defects are open. To run only these tests:

```bash
cd portal
./mvnw test -Dqa.defects -Dmaven.test.failure.ignore=true
```

Every test in this run should fail. A test that starts passing means the vendor fixed the defect: remove its tag
and close the linked issue. The flag `-Dmaven.test.failure.ignore=true` keeps Maven going so that the JaCoCo report
is still written.

| Test | Requirement | Defect |
| --- | --- | --- |
| `PostingsCompaniesQaTest.deadlineDayIsInclusive` (TC-POS-010) | POS-04 | Applications refused on the deadline day |
| `PostingsCompaniesQaTest.companySearchSortedByDeadline` (TC-POS-011) | POS-06 | Company search not sorted by deadline |
| `PostingsCompaniesQaTest.renameNameIsUnique` (TC-COM-003) | COM-03 | Duplicate name accepted on rename |
| `ApplicationsQaTest.probationLimit` (TC-APP-005) | APP-02 | PROBATION limit never applied |
| `ApplicationsQaTest.withdrawnNotCounted` (TC-APP-006) | APP-02 | WITHDRAWN counted as active |
| `ApplicationsQaTest.reapplyAfterRejected` (TC-APP-009) | APP-03 | No re-application after REJECTED |
| `ApplicationsQaTest.eligibilityUsesPostingMinimumGpa` (TC-APP-010) | APP-04, POS-01 | Settings default GPA sent to the Engine |
| `ApplicationsQaTest.shortlistAtThreshold` (TC-APP-013) | APP-07 | Score equal to the threshold needs a justification |
| `ApplicationsQaTest.acceptedCannotBeWithdrawn` (TC-APP-014) | APP-08, APP-06 | ACCEPTED application can be withdrawn |
| `ApplicationsQaTest.suspendedCompanyFrozen` (TC-COM-005) | COM-02 | Suspended company's applications not frozen |
| `ModuleBSecurityQaTest.otherCompanyUpdateDenied` (TC-SEC-B02) | POS-05, SEC-05 | Another company's posting can be overwritten |
| `ModuleBSecurityQaTest.companyNameEscapedOnPostingList` (TC-SEC-B03) | SEC-07 | Stored XSS through the company name |

The issue numbers for each row are in the **Issue** column of `docs/test-cases.md`.

## 3. Engine API tests (black-box)

```bash
java -jar engine/uniplace-engine.jar          # terminal 1, from the repository root (or ./start.sh)
curl http://127.0.0.1:8081/api/v1/health      # expect {"status":"UP","version":"1.0.0"}
cd portal && ./mvnw test -Dtest=EngineApiTest # terminal 2
```

The tests call the real Engine over HTTP; nothing is mocked. ENG-05 and ENG-12 fail on the vendor's Engine by
design (see `docs/test-cases.md`).

## 4. Reproducing defects on the running system

Every defect report in GitHub Issues starts from a fresh start of the system:

```bash
./start.sh --reset     # stop the Portal first; reloads the demonstration data
```

then follows the numbered steps in the issue. Dates in the issues are relative to the day of the start.

## Results (last full run)

| Date | Command | Tests | Passed | Failed | Notes |
| --- | --- | --- | --- | --- | --- |
| 01/12/2026 | `./mvnw test` (Engine running) | 189 | 187 | 2 | Vendor suite (147) + QA tests; the 2 failures are ENG-05 and ENG-12 in `EngineApiTest` (Engine defects). With the Engine stopped, the 3 Engine tests are skipped |
| 01/12/2026 | `./mvnw test -Dqa.defects -Dmaven.test.failure.ignore=true` | 12 | 0 | 12 | All known-defect tests fail as designed |
