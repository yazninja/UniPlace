# Automated tests

Every command below runs from a fresh clone. Use a JDK 17 (Java 21 also works); on Windows replace `./mvnw` with
`.\mvnw.cmd` and `./start.sh` with `.\start.cmd`. Every test names, in its display name or Javadoc, the designed
test case it implements (`docs/test-cases.md`) and the requirement ID it checks.

## Suites at a glance

| Suite | Level | Technique | Location | Command |
| --- | --- | --- | --- | --- |
| Vendor tests + QA regression tests | Unit and service integration (white-box) | Branch and statement checks, BVA, EP, decision tables, state transitions | `portal/src/test` | `cd portal && ./mvnw test` |
| QA known-defect tests | Service and web layer (white-box) | Requirement-based oracles that fail on confirmed defects | `portal/src/test`, tag `known-defect` | `cd portal && ./mvnw test -Dqa.defects -Dmaven.test.failure.ignore=true` |
| Module A tests (Users and Students) | Service and web layer (white-box) | BVA, EP, state transitions, access-control (IDOR), configuration and log review | `portal/src/test/java/com/halcyon/uniplace/service/ModuleAQaTest.java`, `.../web/ModuleAWebQaTest.java` | `cd portal && ./mvnw test -Dtest='ModuleA*'` (passing cases) and `./mvnw test -Dqa.defects -Dtest='ModuleA*' -Dmaven.test.failure.ignore=true` (known defects) |
| Engine API tests | API (black-box) against the real Engine | EP, BVA, decision tables, negative tests against `engine/openapi.yaml` | `portal/src/test/java/com/halcyon/uniplace/engine/EngineApiTest.java`, `EngineContractQaTest.java` | Start the Engine (below), then `cd portal && ./mvnw test -Dtest='Engine*Test'` |
| Engine performance | Non-functional (PERF-02) | Latency percentiles over 20 requests | `tests/api/engine_perf.py` | Start the Engine, then `python3 tests/api/engine_perf.py` |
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

Module A known-defect tests (`ModuleAQaTest` and `ModuleAWebQaTest`, 11 tests, no Engine needed):

| Test | Requirement | Defect |
| --- | --- | --- |
| `ModuleAQaTest.changedPasswordNeedsADigit` (TC-USR-002) | USR-02 | Password change accepts a password without a digit (#58) |
| `ModuleAWebQaTest.failedLoginsWithAnotherLetterCaseStillLock` (TC-USR-003) | USR-03 | Failed logins typed in another letter case are not counted (#57) |
| `ModuleAWebQaTest.logoutEndsTheSession` (TC-USR-005) | USR-04 | Log out does not end the server session (#56) |
| `ModuleAWebQaTest.studentCannotViewAnotherStudentsApplication` (TC-USR-006) | USR-05 | Any student can open any application (#62) |
| `ModuleAWebQaTest.otherCompanysRecruiterCannotViewTheApplication` (TC-USR-007) | USR-05 | Any recruiter can open any application (#62) |
| `ModuleAWebQaTest.recruiterCannotDownloadAnUnrelatedStudentsDocument` (TC-USR-008) | USR-05 | Any recruiter can download any student's document (#61) |
| `ModuleAQaTest.standingIsRecomputedWhenTheGpaChanges` (TC-STU-004) | STU-03 | Standing not recomputed when the GPA is updated (#59) |
| `ModuleAQaTest.uploadedDocumentReachesTheEligibilityCheck` (TC-STU-006) | STU-04, APP-04 | Eligibility check keeps using the old document list (#60) |
| `ModuleAWebQaTest.settingsFormNeedsACsrfToken` (TC-SEC-A01) | SEC-02 | Settings form accepted without a CSRF token (#63) |
| `ModuleAQaTest.errorPagesHideInternalDetails` (TC-SEC-A02) | SEC-03 | Error pages print the stack trace (#64) |
| `ModuleAWebQaTest.apiKeyIsNotWrittenToTheLog` (TC-SEC-A03) | SEC-04 | API key written to the log in clear (#65) |

Engine known-defect tests (`EngineContractQaTest`, need the Engine running; skipped otherwise):

| Test | Requirement | Defect |
| --- | --- | --- |
| `gpaEqualToMinimumIsEligible` (TC-ENG-101) | APP-04 | GPA equal to the minimum refused (#42) |
| `outOfDomainValuesAreRejected` (TC-ENG-102) | REL-02 | GPA 4.01, −0.01 and unknown standing evaluated (#43) |
| `wrongTypeIsA400Not500` (TC-ENG-103) | REL-02 | HTTP 500 for a text GPA (#44) |
| `emptyNiceToHaveListAddsNothing` (TC-ENG-104) | APP-04 | +30 points without nice-to-have skills (#45) |
| `gpaBreaksScoreTiesDescending` (TC-ENG-105) | APP-09 | Lower GPA ranked first (#46) |
| `aboveCutHoldsExactlySeatsIds` (TC-ENG-106) | APP-09 | aboveCut holds seats + 1 ids (#52) |
| `rank200WithinPerformanceBudget` (TC-ENG-107) | PERF-02 | Ranking 200 candidates ≈ 0.94 s (#47) |
| `interviewMustEndByEighteen` (TC-ENG-108) | INT-02 | 18:01 end accepted (#48) |
| `caseAndSpacesIgnored` (TC-ENG-109) | APP-04 | Case and spaces not ignored (#50) |
| `twoHourInterviewIsValid` (TC-ENG-118) | INT-01 | 120 minutes refused (#2) |
| `backToBackIsNotAnOverlap` (TC-ENG-119) | INT-03 | Back-to-back refused (#4) |
| `transportAndCap` (TC-ENG-122) | OFF-05 | Transport at 30 h and cap missing (#9) |

The issue numbers for each row are in the **Issue** column of `docs/test-cases.md`.

## 3. Engine API tests (black-box)

```bash
java -jar engine/uniplace-engine.jar          # terminal 1, from the repository root (or ./start.sh)
curl http://127.0.0.1:8081/api/v1/health      # expect {"status":"UP","version":"1.0.0"}
cd portal && ./mvnw test -Dtest='Engine*Test' # terminal 2: passing contract tests + Yazle's ENG cases
cd portal && ./mvnw test -Dqa.defects -Dtest=EngineContractQaTest -Dmaven.test.failure.ignore=true  # known defects
python3 tests/api/engine_perf.py              # PERF-02 latency; writes tests/api/results/perf-<time>.md
```

The tests call the real Engine over HTTP; nothing is mocked. ENG-05 and ENG-12 (`EngineApiTest`) fail on the
vendor's Engine by design (#50, #51). `EngineContractQaTest` holds the Engine contract cases (TC-ENG-101 to
TC-ENG-124) plus TC-MB-OFF-01, TC-MB-OFF-02 and TC-MB-REL-01 (#66–#68); with the Engine running, its default
run passes 40 test invocations and its known-defect run runs 23, failing 22 as designed
(`rank200WithinPerformanceBudget`, #47, now passes).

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
| 01/12/2026 | `./mvnw test -Dqa.defects -Dmaven.test.failure.ignore=true` | 12 | 0 | 12 | All Portal known-defect tests fail as designed (run before the Engine contract tests were added) |
| 01/12/2026 | `./mvnw test -Dtest=EngineContractQaTest` (Engine running) | 40 | 40 | 0 | Passing contract cases |
| 01/12/2026 | `./mvnw test -Dqa.defects -Dtest=EngineContractQaTest -Dmaven.test.failure.ignore=true` | 14 | 0 | 14 | Engine known-defect tests fail as designed |
| 01/12/2026 | `python3 tests/api/engine_perf.py` | 3 cases | 2 | 1 | Rank 200: p95 1,091 ms (limit 500); rank 500: 22.1 s |
| 02/12/2026 | `./mvnw test -Dtest='ModuleA*'` | 9 | 9 | 0 | Module A passing cases (6 service, 3 web) |
| 02/12/2026 | `./mvnw test -Dqa.defects -Dtest='ModuleA*' -Dmaven.test.failure.ignore=true` | 11 | 0 | 11 | Module A known-defect tests fail as designed (4 service, 7 web) |
| 02/12/2026 | `./mvnw test` (Engine running) | 238 | 236 | 2 | Whole suite including Module A; the 2 failures are still ENG-05 and ENG-12 in `EngineApiTest` (Engine defects #50 and #51) |
| 02/12/2026 | `./mvnw test -Dtest=EngineContractQaTest` (Engine running) | 40 | 40 | 0 | Passing contract cases |
| 02/12/2026 | `./mvnw test -Dqa.defects -Dtest=EngineContractQaTest -Dmaven.test.failure.ignore=true` | 23 | 1 | 22 | 22 known-defect cases fail as designed; `rank200WithinPerformanceBudget` (#47) now passes |

# UniPlace Test Suites

- **Owner:** Ronna (`track-ronna-interviews-offers`)
- **Requirements:** JDK 17 or 21 (`JAVA_HOME` set), Python 3 (`pytest`, `requests`), optional `k6`

## Start System (Reset Data)

```powershell
.\start.cmd --reset