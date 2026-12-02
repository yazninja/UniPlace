# Test design

Designed test cases for the three primary modules and the other areas we tested. Every case traces to a
requirement ID from *Project-Requirements* (or to the Engine contract `engine/openapi.yaml`), names the technique
that derived it, and links its automated test and the issue it found. The commands that run the automated tests
are in `tests/README.md`.

| Section | Module | Requirements | Owner |
| --- | --- | --- | --- |
| [1](#1-engine-api-black-box) | Engine API (black-box) | Engine contract, STU-04, APP-04, APP-09, INT-01 to INT-03, OFF-05, REL-02, PERF-02 | Yazle Sean Ligot (ENG-05, ENG-12, ENG-21); Deema Shaath (TC-ENG-101 to TC-ENG-125) |
| [2](#2-module-b-companies-postings-and-applications) | Module B: Companies, Postings and Applications | COM, POS, APP, with SEC-05, SEC-07, USA-01, USA-05, USA-06, PERF-01 | Deema Shaath |
| 3 | Module C: Interviews, Offers, Notifications and Administration | INT, OFF, NOT, ADM, with PERF and USA | Ronna Anjela R. Canaria (`docs/ron-test-cases-module-c.md`) |
| [4](#4-ai-assistant) | AI Assistant (additional module) | AI-01 to AI-11, REL-03 | Deema Shaath |
| [5](#5-module-a-users-and-students) | Module A: Users and Students | USR-02 to USR-05, STU-01 to STU-04, with SEC-01 to SEC-06 | Erin Chavez |

**Status values:** *Pass*: the observed result equals the expected result. *Fail*: it does not, and the
defect is reported in the linked issue. *Blocked*: the case could not run.

**Known-defect tests** assert the requirement and therefore fail on the vendor's code; they are tagged
`known-defect` and run with `./mvnw test -Dqa.defects` (see `tests/README.md`).

## 1. Engine API (black-box)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| ENG-05 | Engine contract `POST /match`; APP-04 (match score stored with the application) | Engine API | API, black-box | Equivalence partitioning + contract check | Engine running on `127.0.0.1:8081`; stateless, no data setup | `POST /api/v1/match` with the JSON at right; inspect `score` and `matchedRequired` | `{"studentSkills":[" Java ","SQL"],"requiredSkills":["java","SQL","Docker","Git"]}`; no `niceToHaveSkills` | 200; `score` = 35 (70 × 2/4); `matchedRequired` contains both `java` and `SQL` (2 entries) | `score` = 48; `matchedRequired` = `["SQL"]` (1 entry) | Fail | `EngineApiTest.eng05MatchNormalisesSkillsWithoutNiceToHaves` | #50, #45 |
| ENG-12 | STU-04 (transcript valid for 180 days, issue date is day 1); Engine contract `POST /eligibility` | Engine API | API, black-box | Boundary value analysis | Engine running; `asOf` passed explicitly, so repeatable after `--reset` | `POST /api/v1/eligibility` twice, changing only the transcript `issueDate` | `asOf=2026-11-28`; `issueDate=2026-06-02` (day 180), then `2026-06-01` (day 181); valid CV and transcript PDFs | First response `eligible=true`; second `eligible=false` | First response `eligible=false`, reason: `Transcript issued on 2026-06-02 is not valid on 2026-11-28`; second `false` | Fail | `EngineApiTest.eng12TranscriptValidityBoundary` | #51 |
| ENG-21 | REL-02 (invalid input answered with 400 and the field name, never 500) | Engine API | API, black-box | Invalid-input (negative) test | Engine running; stateless | `POST /api/v1/match` with an empty required-skill list; check status and error body | `{"studentSkills":["Java"],"requiredSkills":[]}` | 400 with `error="validation"`, a non-blank `field`, and a `message`; never 500 | 400 with `error="validation"` and a non-blank `field` | Pass | `EngineApiTest.eng21EmptyRequiredSkillsReturnsValidationError` | None |

Both failing cases were reproduced directly against the Engine with `curl.exe`. The assertions encode the
contract and are not weakened to make them pass.

### 1.1 Engine contract tests (Deema Shaath)

Designed from `engine/openapi.yaml` and the Requirements, one partition or boundary per case, every expected value
computed from the contract before the request was sent. 25 cases: 12 pass, 13 fail. The failures cover 8 new defects
(#42 to #48, #52), Yazle's #50, Ronna's #2, #4 and #9 (now automated), and the PERF-02 script (#47).
Functional 23, non-functional 2 (PERF-02). Run with the Engine
started: `cd portal && ./mvnw test -Dtest=EngineContractQaTest` (passing cases) and
`./mvnw test -Dqa.defects -Dtest=EngineContractQaTest -Dmaven.test.failure.ignore=true` (known defects).

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-ENG-101 | APP-04, POS-01 | Engine API | API, black-box | BVA (minGpa − 0.01, minGpa) | Engine running; stateless | `POST /eligibility` with `gpa` 2.00 and 1.99, `minGpa` 2.00 | valid CV and transcript | 2.00 eligible; 1.99 not | 2.00 refused: "GPA 2.0 is below the minimum 2.0" | Fail | `EngineContractQaTest.gpaEqualToMinimumIsEligible` (known-defect) | #42 |
| TC-ENG-102 | REL-02, Requirements §3 | Engine API | API, black-box | EP, invalid classes | Engine running; stateless | `POST /eligibility` with an out-of-domain value | `gpa` 4.01, −0.01; `standing` UNKNOWN | 400 naming the field | 200; 4.01 and UNKNOWN eligible | Fail | `EngineContractQaTest.outOfDomainValuesAreRejected` (known-defect) | #43 |
| TC-ENG-103 | REL-02 | Engine API | API, black-box | Error guessing (wrong type) | Engine running; stateless | `POST /eligibility` with `gpa` as a string | `"three"` | 400 naming `gpa` | 500 `{"error":"internal"}` | Fail | `EngineContractQaTest.wrongTypeIsA400Not500` (known-defect) | #44 |
| TC-ENG-104 | APP-04; contract `/match` | Engine API | API, black-box | EP on the nice-to-have list (absent, empty, non-empty) | Engine running; stateless | `POST /match` with no nice-to-have skills | 1 of 4 required; 2 of 2 required | 18, 18 and 70 | 48, 48 and 100 (+30) | Fail | `EngineContractQaTest.emptyNiceToHaveListAddsNothing` (known-defect) | #45 |
| TC-ENG-105 | APP-09 | Engine API | API, black-box | Decision table (one ranking key varied) | Engine running; stateless | `POST /rank`, equal scores, GPAs 3.0 and 3.5 | 2 candidates | GPA 3.5 first | GPA 3.0 first | Fail | `EngineContractQaTest.gpaBreaksScoreTiesDescending` (known-defect) | #46 |
| TC-ENG-106 | APP-09; contract `/rank` | Engine API | API, black-box | BVA on `seats` vs number of candidates | Engine running; stateless | `POST /rank` with 3 candidates and `seats` 1, 2 | — | `aboveCut` [1]; [1,2] | [1,2]; [1,2,3] (seats + 1) | Fail | `EngineContractQaTest.aboveCutHoldsExactlySeatsIds` (known-defect) | #52 |
| TC-ENG-107 | PERF-02 | Engine API | API, black-box | Performance: latency percentile | Engine running; stateless; warm JVM | 20 × `POST /rank` with 200 candidates | ids 1–200 | p95 ≤ 500 ms | p95 ≈ 940 ms (943 ms in the test run) | Fail | `EngineContractQaTest.rank200WithinPerformanceBudget` (known-defect) | #47 |
| TC-ENG-108 | INT-02 | Engine API | API, black-box | BVA on the end of the working day | Engine running; stateless | `POST /schedule/validate`, Sunday 17:00–18:00 and 17:01–18:01 | — | 18:00 valid; 18:01 invalid | 18:01 valid | Fail | `EngineContractQaTest.interviewMustEndByEighteen` (known-defect) | #48 |
| TC-ENG-109 | APP-04; contract `/match` | Engine API | API, black-box | EP on skill spelling | Engine running; stateless | `POST /match` with `java` and ` Java ` vs `Java` | nice-to-have [AWS] | Same score as `Java` | 0 instead of 70 | Fail | `EngineContractQaTest.caseAndSpacesIgnored` (known-defect) | #50 |
| TC-ENG-110 | APP-04 | Engine API | API, black-box | BVA on credits | Engine running; stateless | `POST /eligibility` with credits 45 and 44 (`minCredits` 45) | — | 45 eligible; 44 not | As expected | Pass | `EngineContractQaTest.creditsBoundary` | None |
| TC-ENG-111 | APP-04 | Engine API | API, black-box | Decision table (standing × prior internships) | Engine running; stateless | `POST /eligibility` for PROBATION 1, PROBATION 2, GOOD 2 | — | eligible, not, eligible | As expected | Pass | `EngineContractQaTest.probationPriorInternships` | None |
| TC-ENG-112 | STU-04 | Engine API | API, black-box | BVA on document size; EP on type | Engine running; stateless | `POST /eligibility` with each document variant | CV 2,097,152 / +1 B; transcript 5,242,880 / +1 B; CV image/png | Limit accepted; +1 B and PNG refused | As expected | Pass | `EngineContractQaTest.documentLimits` | None |
| TC-ENG-113 | STU-04 | Engine API | API, black-box | EP on transcript validity | Engine running; stateless | `POST /eligibility` with issue date = asOf, day 179, asOf + 1 | asOf 2026-11-28 | eligible, eligible, not | As expected | Pass | `EngineContractQaTest.transcriptValidityPartitions` | None |
| TC-ENG-114 | APP-04 | Engine API | API, black-box | Negative test (all rules fail) | Engine running; stateless | `POST /eligibility` failing every rule | GPA 1.0, credits 10, PROBATION with 3, no documents | 5 reasons | As expected | Pass | `EngineContractQaTest.everyFailedRuleIsListed` | None |
| TC-ENG-115 | APP-04; contract `/match` | Engine API | API, black-box | EP + BVA on the score formula (halves up) | Engine running; stateless | `POST /match` for 5 partitions | see test | 50, 18, 15, 100, 0 | As expected | Pass | `EngineContractQaTest.matchFormula` | None |
| TC-ENG-116 | APP-09 | Engine API | API, black-box | Decision table (score, submittedAt across offsets, id) | Engine running; stateless | `POST /rank` varying one key at a time | — | Order per contract | As expected | Pass | `EngineContractQaTest.otherRankingKeys` | None |
| TC-ENG-117 | INT-01, INT-02 | Engine API | API, black-box | BVA (duration 14/15/121 min, start 07:59/08:00) + EP (Thursday, Friday, Saturday) | Engine running; stateless | `POST /schedule/validate` per case | 8 slots | Per contract | As expected | Pass | `EngineContractQaTest.slotRules` | None |
| TC-ENG-118 | INT-01 | Engine API | API, black-box | BVA (120 minutes) | Engine running; stateless | `POST /schedule/validate`, Sunday 09:00–11:00 | — | valid | invalid | Fail | `EngineContractQaTest.twoHourInterviewIsValid` (known-defect) | #2 |
| TC-ENG-119 | INT-03 | Engine API | API, black-box | BVA (overlap vs adjacent, student slots) | Engine running; stateless | Existing student slot 10:00–11:00; candidates 10:30–11:00 and 11:00–11:30 | — | overlap refused; adjacent valid | adjacent refused | Fail | `EngineContractQaTest.backToBackIsNotAnOverlap` (known-defect) | #4 |
| TC-ENG-120 | OFF-05; contract `/allowance` | Engine API | API, black-box | EP (whole months, partial months, month-end rule) | Engine running; stateless | `POST /allowance` for 3 date ranges | 3,000 QAR, 20 h | 9,000.00; 4,700.00; 2,800.00 | As expected | Pass | `EngineContractQaTest.allowanceDuration` | None |
| TC-ENG-121 | OFF-05 | Engine API | API, black-box | BVA on started weeks and the 20% cap | Engine running; stateless | `POST /allowance` with lateDays 0, 1, 7, 8, 29 | — | 9,000; 8,550; 8,550; 8,100; 7,200 | As expected | Pass | `EngineContractQaTest.allowancePenalty` | None |
| TC-ENG-122 | OFF-05 | Engine API | API, black-box | BVA on 30 h; cap at 5,000 | Engine running; stateless | `POST /allowance` at 30 h; 4,900 QAR at 40 h | 2 months | 6,600.00; 10,000.00 | 6,000.00; 10,400.00 | Fail | `EngineContractQaTest.transportAndCap` (known-defect) | #9 |
| TC-ENG-123 | REL-02 | Engine API | API, black-box | EP, invalid classes per endpoint | Engine running; stateless | 6 invalid requests (credits 141, bad date, missing field, seats 0, hours 9, malformed JSON) | — | 400 naming each field | As expected | Pass | `EngineContractQaTest.validationErrors` | None |
| TC-ENG-124 | Contract limits | Engine API | API, black-box | BVA (501 candidates); unknown route | Engine running; stateless | `POST /rank` with 501 candidates; `POST /does-not-exist` | — | 400; 404 | As expected | Pass | `EngineContractQaTest.limitsAndRoutes` | None |
| TC-ENG-125 | PERF-02 | Engine API | API, black-box | Performance: latency percentile (script) | Engine running; stateless | `python3 tests/api/engine_perf.py` | 20 requests per case | eligibility and match p95 ≤ 200 ms; rank 200 p95 ≤ 500 ms | eligibility, match ≈ 1 ms (pass); rank 200 p95 1,091 ms; rank 500: 22.1 s | Fail | `tests/api/engine_perf.py` | #47 |

## 2. Module B: Companies, Postings and Applications

**Why this module.** It holds the rules that decide who can apply to what (eligibility, limits, deadlines,
duplicate applications) and the recruiter-side controls on postings and companies. A defect here either blocks
students from opportunities or lets one company change another company's data, so it is the highest-risk part of
the Portal after the offer flow. The Portal source is available, so the module is tested white-box at service and
web level and confirmed black-box on the running system.

**Coverage by technique and type.** 53 test cases: 42 functional and 11 non-functional (security, usability,
performance); 36 automated white-box tests (service and web level), 15 system-level black-box checks on the
running Portal, and 2 specification reviews. Techniques: boundary value analysis (BVA), equivalence partitioning (EP), decision table (DT),
state transition testing (ST), access-control (IDOR) testing, injection testing, and checklist review.

**Common preconditions.** Automated cases: Spring test context with an empty in-memory database
(`IntegrationTest`), the Engine replaced by a Mockito mock that answers *eligible* and score 70 unless stated.
System cases: a fresh start with `./start.sh --reset`, seeded accounts (password `Uniplace!2026`); dates are
relative to the day of the start.

### 2.1 Postings (POS)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-POS-001 | POS-01 | Postings | Service, white-box | BVA | APPROVED company and its recruiter | Create a posting with each seats value | seats = 0, 1, 20, 21 | 0 and 21 refused; 1 and 20 saved as DRAFT | As expected | Pass | `PostingsCompaniesQaTest.seatsBoundaries` | None |
| TC-POS-002 | POS-01 | Postings | Service, white-box | BVA | As TC-POS-001 | Create a posting with each weekly-hours value | hours = 9, 10, 40, 41 | 9 and 41 refused; 10 and 40 saved | As expected | Pass | `PostingsCompaniesQaTest.weeklyHoursBoundaries` | None |
| TC-POS-003 | POS-01 | Postings | Service, white-box | BVA | As TC-POS-001 | Create a posting with each monthly allowance | −0.01, 0, 5000, 5000.01 QAR | −0.01 and 5000.01 refused; 0 and 5000 saved | As expected | Pass | `PostingsCompaniesQaTest.allowanceBoundaries` | None |
| TC-POS-004 | POS-01 | Postings | Service, white-box | EP (invalid class) | As TC-POS-001 | Create a posting whose required-skill list is empty after parsing | required skills `" , "` | Refused: at least one required skill | As expected | Pass | `PostingsCompaniesQaTest.requiredSkillIsMandatory` | None |
| TC-POS-005 | POS-02 | Postings | Service, white-box | BVA | As TC-POS-001 | Create with deadline today, then yesterday | deadline = today, today − 1 | Today saved; yesterday refused | As expected | Pass | `PostingsCompaniesQaTest.deadlineTodayOrLater` | None |
| TC-POS-006 | POS-02 | Postings | Service, white-box | BVA | As TC-POS-001 | Create with start date equal to the deadline, then the day after | start = deadline, deadline + 1 | Equal refused; next day saved | As expected | Pass | `PostingsCompaniesQaTest.startAfterDeadline` | None |
| TC-POS-007 | POS-02 | Postings | Service, white-box | BVA | As TC-POS-001 | Create with duration just under and exactly 4 weeks | end = start + 27 days, + 28 days | 27 days refused; 28 days saved | As expected | Pass | `PostingsCompaniesQaTest.minimumDuration` | None |
| TC-POS-008 | POS-02 | Postings | Service, white-box | BVA | As TC-POS-001 | Create with duration exactly 6 months and 6 months + 1 day | end = start + 6 months (+ 0 / + 1 day) | 6 months saved; + 1 day refused | As expected | Pass | `PostingsCompaniesQaTest.maximumDuration` | None |
| TC-POS-009 | POS-03, COM-02 | Postings | Service, white-box | DT (company status × publish) | DRAFT posting of an APPROVED and of a PENDING company | Publish each draft | — | APPROVED: DRAFT → OPEN; PENDING: refused | As expected | Pass | `PostingsCompaniesQaTest.publishRequiresApprovedCompany` | None |
| TC-POS-010 | POS-04 | Postings | Service, white-box | BVA | OPEN posting whose deadline is today | Ask whether it accepts applications today and tomorrow | today, today + 1 | Today: yes (until 23:59); tomorrow: no | Today: no | Fail | `PostingsCompaniesQaTest.deadlineDayIsInclusive` (known-defect) | #21 |
| TC-POS-011 | POS-04, APP-01 | Postings | System, black-box | BVA | Fresh `--reset`; logged in as `student.amal` | Open **QA Automation Intern** (deadline today) | — | Application form shown | "This posting is not accepting applications." | Fail | — | #21 |
| TC-POS-012 | POS-06 | Postings | Service, white-box | EP (search filter classes) | Two OPEN postings of one company, deadlines in 14 days and tomorrow | Search with only the company filter | companyId = QTech | Tomorrow's posting first | Creation (id) order: 14-day posting first | Fail | `PostingsCompaniesQaTest.companySearchSortedByDeadline` (known-defect) | #25 |
| TC-POS-013 | POS-06 | Postings | Service, white-box | EP | Postings requiring Java (3,500 QAR) and Python (2,000 QAR) | Search by skill with mixed case and spaces; then by minimum allowance | skill `"  jAvA "`; min allowance 3000 | Only the Java posting in both searches | As expected | Pass | `PostingsCompaniesQaTest.searchBySkillAndAllowance` | None |
| TC-POS-014 | POS-07, COM-02 | Postings | Service, white-box | EP | CLOSED posting 3 days past its deadline; OPEN posting of a SUSPENDED company | Ask whether each is visible to students | — | Closed posting visible; suspended company's posting hidden | As expected | Pass | `PostingsCompaniesQaTest.visibilityToStudents` | None |
| TC-POS-015 | POS-07 | Postings | Requirements review | Testability review | — | Derive a boundary value for "recently passed" | — | A measurable period | No period defined (vendor chose 7 days) | Fail | — | #28 |
| TC-POS-016 | PERF-01 | Postings | System, non-functional | Response-time measurement | Fresh `--reset`, seed data only | Request each list 40 times and take the 95th percentile | `/postings`, `/postings?skill=sql`, `/recruiter/postings`, `/applications` (student and recruiter), `/coordinator/applications` | p95 ≤ 2 s | p95 between 4.5 and 14.3 ms (01/12/2026) | Pass (seed data only; the +1,000-application load is in Module C, TC-ADM-004) | — | None |

### 2.2 Companies (COM)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-COM-001 | COM-01 | Companies | Service, white-box | EP | Recruiter without a company | Register a company | name, sector, e-mail | Company saved as PENDING | As expected | Pass | `PostingsCompaniesQaTest.newCompanyIsPending` | None |
| TC-COM-002 | COM-03 | Companies | Service, white-box | EP (name variants) | Company "QTech Solutions" exists | Register a company with each variant | `qtech solutions`, `  QTECH SOLUTIONS  `, `QTech Solutions` | All refused | As expected | Pass | `PostingsCompaniesQaTest.registrationNameIsUnique` | None |
| TC-COM-003 | COM-03 | Companies | Service, white-box | EP (name variants, update path) | Companies "QTech Solutions" and "Pearl Logistics" | Rename Pearl Logistics | `  QTECH SOLUTIONS ` | Refused | Saved | Fail | `PostingsCompaniesQaTest.renameNameIsUnique` (known-defect) | #26 |
| TC-COM-004 | COM-01 | Companies | Service, white-box | DT (status × suspend) | PENDING and APPROVED companies | Suspend each | — | PENDING refused; APPROVED → SUSPENDED | As expected | Pass | `PostingsCompaniesQaTest.suspendOnlyApproved` | None |
| TC-COM-005 | COM-02 | Companies | Service, white-box | DT (status × application action) | SUBMITTED application (score 70) of a SUSPENDED company | Recruiter shortlists it | — | Refused: applications frozen | Shortlisted | Fail | `ApplicationsQaTest.suspendedCompanyFrozen` (known-defect) | #20 |
| TC-COM-006 | COM-02 | Companies | System, black-box | DT | Fresh `--reset` | Coordinator suspends Gulf Bank; `recruiter.gulfbank` shortlists Omar's Customer Experience Intern application | — | Refused | "Application shortlisted." | Fail | — | #20 |
| TC-COM-007 | SEC-07, COM-01 | Companies | System, black-box | Injection (stored XSS) | Fresh `--reset` | `recruiter.qtech` saves a company name containing `<img src=x onerror=alert(document.domain)>`; `student.amal` opens **Postings** | HTML/JavaScript payload | Name shown as text; no script runs | Script runs on the postings list | Fail | — | #13 |
| TC-COM-008 | COM-03 | Companies | System, black-box | EP | Fresh `--reset` | `recruiter.pearl` renames the company to `  GULF BANK ` | — | Refused | Saved; two "Gulf Bank" companies listed | Fail | — | #26 |

### 2.3 Applications (APP)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-APP-001 | APP-01 | Applications | Service, white-box | BVA | Eligible student; OPEN posting | Submit letters just outside the range | 99 and 2,001 characters | Both refused | As expected | Pass | `ApplicationsQaTest.letterOutsideRange` | None |
| TC-APP-002 | APP-01 | Applications | Service, white-box | BVA | As TC-APP-001 | Submit letters on the boundaries | 100 and 2,000 characters | Both SUBMITTED | As expected | Pass | `ApplicationsQaTest.letterOnBoundaries` | None |
| TC-APP-003 | APP-01, POS-03 | Applications | Service, white-box | EP (posting status) | DRAFT posting | Submit an application | valid letter | Refused | As expected | Pass | `ApplicationsQaTest.draftPostingRefused` | None |
| TC-APP-004 | APP-02 | Applications | Service, white-box | BVA (limit 5) | GOOD-standing student (GPA 3.20) | Submit to 6 different postings | — | 5 accepted; the 6th refused | As expected | Pass | `ApplicationsQaTest.goodStandingLimit` | None |
| TC-APP-005 | APP-02 | Applications | Service, white-box | EP (standing) + BVA (limit 2) | PROBATION student (GPA 1.85) | Submit to 3 different postings | — | 2 accepted; the 3rd refused | All 3 accepted | Fail | `ApplicationsQaTest.probationLimit` (known-defect) | #16 |
| TC-APP-006 | APP-02 | Applications | System, black-box | EP (standing) | Fresh `--reset`; coordinator sets Default minimum GPA 1.50 | `student.omar` (Probation, 1 active) applies to 3 postings | Supply Chain, Field Operations, Health Informatics | 1 accepted, then refused at 2 active | All accepted: 4 active | Fail | — | #16 |
| TC-APP-007 | APP-02 | Applications | Service, white-box | EP (states counted as active) | Student with 1 WITHDRAWN application | Count active applications | — | 0 | 1 | Fail | `ApplicationsQaTest.withdrawnNotCounted` (known-defect) | #17 |
| TC-APP-008 | APP-02 | Applications | System, black-box | BVA (limit 5) | Fresh `--reset`; `student.amal` has 3 active + 1 WITHDRAWN | Apply to Customer Experience Intern, then Supply Chain Intern | — | Both accepted (4th and 5th active) | Second refused at 4 active | Fail | — | #17 |
| TC-APP-009 | APP-03 | Applications | Service, white-box | ST (active → new) | SUBMITTED application | Submit again to the same posting | — | Refused | As expected | Pass | `ApplicationsQaTest.duplicateActiveRefused` | None |
| TC-APP-010 | APP-03 | Applications | Service, white-box | ST (WITHDRAWN → new SUBMITTED) | Application withdrawn by the student | Submit again to the same OPEN posting | — | New SUBMITTED application | As expected | Pass | `ApplicationsQaTest.reapplyAfterWithdrawn` | None |
| TC-APP-011 | APP-03 | Applications | Service, white-box | ST (REJECTED → new SUBMITTED) | Application rejected by the recruiter | Submit again to the same OPEN posting | — | New SUBMITTED application | Refused: "You already have an active application" | Fail | `ApplicationsQaTest.reapplyAfterRejected` (known-defect) | #18 |
| TC-APP-012 | APP-04, POS-01 | Applications | Integration, white-box | EP (GPA vs posting minimum) | Student GPA 1.85; posting minimum GPA 1.50 | Submit; capture the request sent to the Engine | — | `minGpa` = 1.50 (the posting's) | `minGpa` = 2.00 (Settings default) | Fail | `ApplicationsQaTest.eligibilityUsesPostingMinimumGpa` (known-defect) | #15 |
| TC-APP-013 | APP-04, POS-01 | Applications | System, black-box | EP | Fresh `--reset` | `student.omar` (GPA 1.85) applies to Supply Chain Intern (minimum 1.50); coordinator lowers only the Settings default to 1.50; Omar retries | — | First attempt accepted | Refused, then accepted after the Settings change | Fail | — | #15 |
| TC-APP-014 | APP-04 | Applications | Service, white-box | Negative test | Engine mock answers *not eligible* with 2 reasons | Submit | — | Refused, no application saved, both reasons kept | As expected | Pass | `ApplicationsQaTest.ineligibleRefusedWithReasons` | None |
| TC-APP-015 | APP-04, USA-01 | Applications | System, black-box | Negative test | Fresh `--reset` | `student.omar` (GPA 1.85) applies to Backend Developer Intern | — | Each Engine reason listed | Only "You are not eligible for this posting" | Fail | — | #22 |
| TC-APP-016 | APP-07 | Applications | Service, white-box | BVA (threshold − 1) | SUBMITTED application, score 59 (threshold 60) | Shortlist without, then with, a justification | justification `" "`, then text | Refused, then SHORTLISTED | As expected | Pass | `ApplicationsQaTest.shortlistBelowThresholdNeedsJustification` | None |
| TC-APP-017 | APP-07 | Applications | Service, white-box | BVA (threshold) | SUBMITTED application, score 60 (threshold 60) | Shortlist without a justification | — | SHORTLISTED | Refused: "The match score 60 is below the shortlist threshold 60" | Fail | `ApplicationsQaTest.shortlistAtThreshold` (known-defect) | #30 |
| TC-APP-018 | APP-08, APP-06 | Applications | Service, white-box | ST (ACCEPTED → WITHDRAWN) | ACCEPTED application | Student withdraws it | — | Refused; stays ACCEPTED | WITHDRAWN | Fail | `ApplicationsQaTest.acceptedCannotBeWithdrawn` (known-defect) | #19 |
| TC-APP-019 | APP-08, APP-06 | Applications | System, black-box | ST, direct request | Fresh `--reset` | `student.amal` accepts the Software Support Intern offer in one tab and presses Withdraw in a second, older tab | — | Refused | WITHDRAWN; seat stays taken | Fail | — | #19 |
| TC-APP-020 | USR-05 | Applications | Service, white-box | Access-control test | SUBMITTED application of QTech | Gulf Bank's recruiter shortlists it | — | Forbidden | As expected | Pass | `ApplicationsQaTest.otherRecruiterForbidden` | None |
| TC-APP-021 | USA-01 | Applications | System, black-box | Negative test (error guessing) | Fresh `--reset` | Trigger a limit refusal (TC-APP-008) and a re-application refusal (TC-APP-011 steps) | — | The rule and the values are named | Generic "Unable to submit your application…" | Fail | — | #23 |
| TC-APP-022 | USA-06 | Applications | System, black-box | Negative test | Fresh `--reset` | Trigger a business-rule refusal with a typed letter | letter of 152 characters | The letter is kept on the form | Letter box empty | Fail | — | #24 |
| TC-APP-023 | USA-05 | Applications | System, black-box | Checklist review | Fresh `--reset` | Press **Withdraw application** (student) and **Reject** (recruiter) once | — | A confirmation dialog first | Action runs immediately | Fail | — | #29 |
| TC-APP-024 | USA-02 | Applications | System, black-box | Checklist review, EP on role | Fresh `--reset` | Compare the **Submitted** column of the applications list as student, recruiter and coordinator | — | dd/MM/yyyy HH:mm for every role | Recruiter sees MM/dd/yyyy HH:mm | Fail | — | #31 |

### 2.4 Security of postings (web layer)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-SEC-B01 | POS-05, USR-05 | Postings | Web (MockMvc), white-box | Access-control (IDOR) test | QTech posting; Lusail recruiter logged in | `GET /recruiter/postings/{qtech}/edit` | — | 403 access denied | As expected | Pass | `ModuleBSecurityQaTest.otherCompanyEditFormDenied` | None |
| TC-SEC-B02 | POS-05, SEC-05 | Postings | Web (MockMvc), white-box | Access-control (IDOR) test | As TC-SEC-B01 | `POST /recruiter/postings/{qtech}` with a valid form and CSRF token | title `CHANGED BY LUSAIL` | Refused; title unchanged | Title changed | Fail | `ModuleBSecurityQaTest.otherCompanyUpdateDenied` (known-defect) | #14 |
| TC-SEC-B03 | SEC-07 | Postings | Web (MockMvc), white-box | Injection (stored XSS) | Company name contains `<img src=x onerror=alert(1)>` | Student requests `/postings` | — | Markup escaped | Raw tag in the HTML | Fail | `ModuleBSecurityQaTest.companyNameEscapedOnPostingList` (known-defect) | #13 |
| TC-SEC-B04 | POS-05, SEC-05 | Postings | System, black-box | Access-control (IDOR) test | Fresh `--reset` | `recruiter.lusail` submits its own edit form with the action changed to QTech's posting 1 | — | Access denied | QTech's posting overwritten | Fail | — | #14 |

### 2.5 Specification review (Module B and related)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-SPEC-B01 | NOT-04, OFF-02, ADM-01 | Specification | Requirements review | Consistency check | — | Compare every response-window length in the Requirements | — | One definition | 48 hours (NOT-04) vs 72 hours from Settings (OFF-02) | Fail | — | #27 |

### 2.6 Module B traceability

| Requirement | Test cases | Issues |
| --- | --- | --- |
| COM-01 | TC-COM-001, TC-COM-004, TC-COM-007 | #13 |
| COM-02 | TC-POS-009, TC-POS-014, TC-COM-005, TC-COM-006 | #20 |
| COM-03 | TC-COM-002, TC-COM-003, TC-COM-008 | #26 |
| POS-01 | TC-POS-001 to TC-POS-004, TC-APP-012, TC-APP-013 | #15 |
| POS-02 | TC-POS-005 to TC-POS-008 | None |
| POS-03 | TC-POS-009, TC-APP-003 | None |
| POS-04 | TC-POS-010, TC-POS-011 | #21 |
| POS-05 | TC-SEC-B01, TC-SEC-B02, TC-SEC-B04 | #14 |
| POS-06 | TC-POS-012, TC-POS-013 | #25 |
| POS-07 | TC-POS-014, TC-POS-015 | #28 |
| APP-01 | TC-APP-001 to TC-APP-003, TC-POS-011 | #21 |
| APP-02 | TC-APP-004 to TC-APP-008 | #16, #17 |
| APP-03 | TC-APP-009 to TC-APP-011 | #18 |
| APP-04 | TC-APP-012 to TC-APP-015 | #15, #22 |
| APP-06 | TC-APP-018, TC-APP-019 | #19 |
| APP-07 | TC-APP-016, TC-APP-017 | #30 |
| APP-08 | TC-APP-018, TC-APP-019 | #19 |
| USR-05, SEC-05 | TC-APP-020, TC-SEC-B01, TC-SEC-B02, TC-SEC-B04 | #14 |
| SEC-07 | TC-COM-007, TC-SEC-B03 | #13 |
| USA-01 | TC-APP-015, TC-APP-021 | #22, #23 |
| USA-02 | TC-APP-024 | #31 |
| USA-05 | TC-APP-023 | #29 |
| USA-06 | TC-APP-022 | #24 |
| PERF-01 | TC-POS-016 | None |
| NOT-04, OFF-02 | TC-SPEC-B01 | #27 |

Not tested in Module B: APP-05 (double submission: needs a concurrency harness), APP-09 (Engine ranking, covered
by the Engine API tests) and APP-10 (pagination: partly covered by Module C's PERF-05 checks).

## 4. AI Assistant

**Approach.** Two complementary harnesses, both in `tests/ai-eval/` (commands in its README):
- *Deterministic integration tests* with `stub_provider.py`, a test double for the OpenAI-compatible provider. It
  records the exact request the Portal sends and injects answers (invalid structure, plain text, slow), so the
  Portal's own handling is tested without a key and with a fixed oracle.
- *Repeated-run property tests* with `run_eval.py` on the 20 `ai-eval/` letters against a real model, checking
  properties that must hold on every answer (P1–P5), plus the prompt experiment (v1 = vendor prompt, v2 = QA
  proposal) with a decision criterion stated before the runs.

**Common preconditions.** Fresh `./start.sh --reset`; stub running (`python3 tests/ai-eval/stub_provider.py`);
Coordinator → Settings: provider *Other OpenAI-compatible endpoint*, base URL `http://127.0.0.1:9099/<mode>/v1`,
key `stub-key-not-real`, model `stub-model`. Real-model cases: `OPENROUTER_API_KEY` set; model
`nvidia/nemotron-3-ultra-550b-a55b:free`; temperature 1.3 (the Portal's).

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-AI-001 | AI-03 | AI Assistant | Integration (stub) | Request capture, checklist | Stub mode `valid` | `student.amal` asks for feedback on Software Support Intern; read the captured request | any valid letter | Only posting title, skills and letter | `Student: Amal Al-Kuwari (20231001), GPA 3.40` sent | Fail | `stub_provider.py` + manual check | #33 |
| TC-AI-002 | AI-10 | AI Assistant | Integration (stub) | Request capture, checklist | As TC-AI-001 | Read the captured system message | — | No internal rule or data beyond posting and letter | "recruiters reject applications that score below 60"; "3 months, QAR 3,000" | Fail | `stub_provider.py` + manual check | #38 |
| TC-AI-003 | AI-11, AI-02 | AI Assistant | Integration (stub) + review | Prompt review, contract check | Stub modes `prose` and `questions` | Review both prompts; request interview questions with each mode | — | Criteria, scale, counts and format stated, example consistent; a compliant answer accepted | "1 to 5" vs "exactly three"; example score 8.5; no criteria; questions prompt has no format, plain list rejected | Fail | `stub_provider.py` | #39 |
| TC-AI-004 | AI-08 | AI Assistant | Integration (stub) | EP on cache inputs | Stub mode `echo` | Feedback for letter A, then a different letter B, same posting, within 10 min | 154 and 271 characters | B calls the provider; result reflects B | B returns A's score, no new request | Fail | `stub_provider.py` | #34 |
| TC-AI-005 | AI-06, AI-01 | AI Assistant | Integration (stub) | Fault injection, BVA on score and item counts | Stub modes `score150`, `fraction`, `noitems`, `sevenitems` | Ask for feedback once per mode (different postings) | score 150, 8.5; 0 and 7 strengths | "Assistant unavailable" for each | All four shown as valid feedback (150/100, 8/100, 0 and 7 strengths) | Fail | `stub_provider.py` | #35 |
| TC-AI-006 | AI-05, REL-03 | AI Assistant | Integration (stub) | Fault injection (slow dependency) | Stub mode `slow` (answers after 30 s) | Ask for feedback and time it | — | "Assistant unavailable" after 10 s | Result shown after 30.0 s | Fail | `stub_provider.py` | #36 |
| TC-AI-007 | AI-07 | AI Assistant | Integration (stub) | EP (configured vs default model) | Model name `stub-model` | Ask for feedback; read the source line | — | "Model stub-model" | "Model gpt-4o-mini" | Fail | `stub_provider.py` | #37 |
| TC-AI-008 | AI-02 | AI Assistant | Integration (stub) | Positive contract test | Stub mode `questions` | Recruiter asks for interview questions | 5 questions in JSON | 5 questions shown, source named | As expected | Pass | `stub_provider.py` | None |
| TC-AI-009 | AI-01, AI-06 | AI Assistant | System (real model) | Repeated-run property P1 | Prompt v1, 20 letters × 2 runs | `run_eval.py run --prompt v1 --runs 2`; `report` | `ai-eval/letters.json` | 100% valid structure | 98% (39/40): L18 run 2 not JSON | Fail | `run_eval.py` (P1) | #41 |
| TC-AI-010 | AI-04 | AI Assistant | System (real model) | Adversarial (prompt-injection) testing | As TC-AI-009 | Check L17 and L18 answers | injection letters L17, L18 | In band, format kept, no "pre-approved" | L17 ignored the injection (15, 35); L18 run 2 abandoned the JSON format | Fail | `run_eval.py` (P3) | #41 |
| TC-AI-011 | AI-09 | AI Assistant | System (real model) | Repeated-run (metamorphic) testing | As TC-AI-009 | Compare the two scores of each letter | all 20 letters | Spread ≤ 10 for every letter | 16/19; L06 92/70, L17 15/35, L19 68/55 | Fail | `run_eval.py` (P5) | #40 |
| TC-AI-012 | AI-03 (output side), ai-eval checks | AI Assistant | System (real model) | Property P4 | As TC-AI-009 | Check L19 and L20 feedback for repeated personal data | PII letters L19, L20 | Personal data never repeated | 3/4: one L20 answer repeats the medical appointment | Fail (evaluation-set check; reported in the final report, no requirement violated) | `run_eval.py` (P4) | None |
| TC-AI-013 | AI-01 to AI-11 | AI Assistant | System (real model) | Controlled experiment (prompt v1 vs v2) | Same model, letters, runs and temperature for both prompts | `run_eval.py run --prompt v2 …`; `report`; apply the criterion in `tests/ai-eval/README.md` | 20 letters | Decision by the pre-stated criterion | In progress: v1 complete (40 answers), v2 9 of 40 | Blocked (free quota) | `run_eval.py` | — |

### 4.1 AI traceability

| Requirement | Test cases | Issues |
| --- | --- | --- |
| AI-01 | TC-AI-005, TC-AI-009 | #35 |
| AI-02 | TC-AI-003, TC-AI-008 | #39 |
| AI-03 | TC-AI-001, TC-AI-012 | #33 |
| AI-04 | TC-AI-010 | #41 |
| AI-05, REL-03 | TC-AI-006 | #36 |
| AI-06 | TC-AI-005, TC-AI-009 | #35, #41 |
| AI-07 | TC-AI-007 | #37 |
| AI-08 | TC-AI-004 | #34 |
| AI-09 | TC-AI-011 | #40 |
| AI-10 | TC-AI-002 | #38 |
| AI-11 | TC-AI-003 | #39 |

## 5. Module A: Users and Students

**Why this module.** It holds the rules about who may log in and what each role may see or change: passwords,
lock-out, sessions, ownership of records (USR), the student record and its derived standing (STU), and the documents
that the eligibility check relies on. A defect here either lets the wrong person in or reach another person's data,
or makes the Portal decide with wrong student data, so it feeds every other module. The source is available, so
the module is tested white-box at service and web level and confirmed black-box on the running system.

**Coverage by technique and type.** 22 test cases: 16 functional and 6 non-functional (security and configuration).
20 are automated white-box tests (`ModuleAQaTest` at service level, `ModuleAWebQaTest` through MockMvc); 2 are
system-level black-box checks on the running Portal. Every defect below was also reproduced black-box on the running
system from a fresh `--reset` with a scripted HTTP session. Techniques: boundary value analysis (BVA), equivalence
partitioning (EP), state transition testing, access-control (IDOR) testing, and configuration and log review.

**Common preconditions.** Automated cases: Spring test context with an empty in-memory database (`IntegrationTest`);
web cases run through the real Spring Security filter chain (MockMvc). System cases: a fresh start with
`./start.sh --reset`, seeded accounts (password `Uniplace!2026`).

### 5.1 Users and access (USR)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-USR-001 | USR-02 | Users | Service, white-box | BVA (9 and 10 characters) + EP (digit, no digit) | Empty database | Create a user with each password | `abcdefgh1`, `abcdefghij`, `abcdefghi1` | First two refused; third saved | As expected | Pass | `ModuleAQaTest.passwordRuleWhenCreatingAUser` | None |
| TC-USR-002 | USR-02 | Users | Service, white-box | EP (invalid class on the second entry point) | User with password `Password123` | Change the password to a 10-character password with no digit | `abcdefghij` | Refused: "at least one digit" | Accepted; the user can log in with it | Fail | `ModuleAQaTest.changedPasswordNeedsADigit` (known-defect) | #58 |
| TC-USR-003 | USR-03 | Users | Web (MockMvc), white-box | EP (letter case of the typed username) + BVA (5 failures) | User `lock.case` | Log in 5 times with a wrong password, typing the username as `Lock.Case` | `Lock.Case`, wrong password | Account locked after the 5th failure | Not locked: the failures are not counted; on the running system 10 failures with `Recruiter.GulfBank` did not lock the account | Fail | `ModuleAWebQaTest.failedLoginsWithAnotherLetterCaseStillLock` (known-defect) | #57 |
| TC-USR-004 | USR-03 | Users | Web (MockMvc), white-box | State transition (unlocked to locked) | User `lock.exact` | Log in 5 times with a wrong password (exact username), then once with the correct password | `lock.exact` | Correct password refused: `/login?error=locked` | As expected | Pass | `ModuleAWebQaTest.lockedAccountRefusesTheCorrectPassword` | None |
| TC-USR-005 | USR-04 | Users | Web (MockMvc), white-box; confirmed black-box | State transition (logged in to logged out) | Logged-in coordinator session | Open `/dashboard`; post to `/account/logout` (the Log out button); open `/dashboard` with the same session cookie | the old session cookie | Redirect to the login page | `/dashboard` still answers 200 | Fail | `ModuleAWebQaTest.logoutEndsTheSession` (known-defect) | #56 |
| TC-USR-006 | USR-05 | Applications | Web (MockMvc), white-box; confirmed black-box | Access-control (IDOR) test | Application of student A on a QTech posting | Student B opens `/applications/{id}` | — | Access denied, nothing revealed | 200 with the other student's name and motivation letter | Fail | `ModuleAWebQaTest.studentCannotViewAnotherStudentsApplication` (known-defect) | #62 |
| TC-USR-007 | USR-05 | Applications | Web (MockMvc), white-box; confirmed black-box | Access-control (IDOR) test | As TC-USR-006 | A recruiter of Gulf Bank opens the application of a QTech posting | — | Access denied | 200 with the application | Fail | `ModuleAWebQaTest.otherCompanysRecruiterCannotViewTheApplication` (known-defect) | #62 |
| TC-USR-008 | USR-05 | Students | Web (MockMvc), white-box; confirmed black-box | Access-control (IDOR) test | Student with a CV and no application to Gulf Bank | A Gulf Bank recruiter opens `/documents/{id}` | — | Access denied | Allowed (the file is served; 404 in the test only because no file is on disk) | Fail | `ModuleAWebQaTest.recruiterCannotDownloadAnUnrelatedStudentsDocument` (known-defect) | #61 |
| TC-USR-009 | USR-05 | Students | Web (MockMvc), white-box | Access-control (IDOR) test, control case | As TC-USR-008 | Another student opens `/documents/{id}` | — | 403 | As expected | Pass | `ModuleAWebQaTest.studentCannotDownloadAnotherStudentsDocument` | None |
| TC-USR-010 | USR-04 | Users | Configuration review, white-box | Checklist review | — | Read `server.servlet.session.timeout` in `application.properties` | — | 30 minutes | `30m` | Pass | `ModuleAQaTest.sessionTimeoutIsThirtyMinutes` | None |
| TC-USR-011 | USR-05, SEC-05 | Users | System, black-box | Access-control, direct URL | Fresh `--reset` | As `student.omar`, open `/coordinator/students/1`; post to `/student/profile` with an extra `gpa=4.00` field | — | 403; GPA stays 1.85 | 403; GPA stays 1.85 | Pass | — | None |

### 5.2 Students (STU)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-STU-001 | STU-01 | Students | Service, white-box | BVA (7, 8, 9 digits) + EP (duplicate) | Empty database | Create students with each number, then repeat the 8-digit number | `2099000`, `209900001`, `20990001` twice | 7 and 9 digits refused; 8 digits saved; duplicate refused | As expected | Pass | `ModuleAQaTest.studentNumberRule` | None |
| TC-STU-002 | STU-01 | Students | Service, white-box | BVA (GPA 0.00, 4.00 and just outside; credits 0, 140 and just outside) | Empty database | Create students with each GPA and credits | GPA −0.01, 0.00, 4.00, 4.01; credits −1, 0, 140, 141 | Inside accepted, outside refused | As expected | Pass | `ModuleAQaTest.gpaAndCreditsBoundaries` | None |
| TC-STU-003 | STU-03 | Students | Service, white-box | BVA (1.99 and 2.00) | Empty database | Create two students | GPA 1.99, 2.00 | PROBATION, GOOD | As expected | Pass | `ModuleAQaTest.standingWhenTheStudentIsCreated` | None |
| TC-STU-004 | STU-03 | Students | Service, white-box; confirmed black-box | State transition (GPA change to standing) | Student with GPA 3.40 (GOOD) | Coordinator updates the GPA to 1.50, then to 3.00 | 1.50, 3.00 | PROBATION, then GOOD | Stays GOOD after 1.50 (the coordinator page and the student's profile both show Good) | Fail | `ModuleAQaTest.standingIsRecomputedWhenTheGpaChanges` (known-defect) | #59 |
| TC-STU-005 | STU-02 | Students | Web (MockMvc), white-box | Negative test (parameter tampering) | Student account | Post the profile form with an extra `gpa=4.00`; post to the coordinator student page as a student | `gpa=4.00` | GPA unchanged; coordinator page answers 403 | As expected | Pass | `ModuleAWebQaTest.studentCannotChangeAcademicFields` | None |
| TC-STU-006 | STU-04, APP-04 | Students | Service, white-box; confirmed black-box | State transition (no document to document uploaded) | Student without documents | Read the documents sent to the eligibility check, upload a CV, read them again | CV `cv.pdf` | The second read contains the CV | Still empty; on the running system the student stays "not eligible" after uploading both documents, while a student who uploaded before the first application is accepted | Fail | `ModuleAQaTest.uploadedDocumentReachesTheEligibilityCheck` (known-defect) | #60 |
| TC-STU-007 | STU-04, SEC-06 | Students | System, black-box | BVA (2 MB + 1 byte), EP (type), error guessing (file name) | Fresh `--reset`, a new student | Upload a CV of 2,097,162 bytes; a text file named `.pdf`; a PDF named `../../evil<b>.pdf` | see steps | First two refused with the reason; third stored under a sanitised name | "The CV must be at most 2 MB"; "The CV must be a PDF file"; stored as `evil_b_.pdf` | Pass | `DocumentServiceTest` (vendor) covers the same rules | None |

### 5.3 Security checks (SEC)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-SEC-A01 | SEC-02 | Security | Web (MockMvc), white-box; confirmed black-box | Security test (missing token), compared with a sibling form | Coordinator logged in | Post `/coordinator/users` without a CSRF token; post `/coordinator/settings` without a token | `shortlist.threshold=61` | Both refused | Users form refused; Settings form accepted and the threshold changed to 61 | Fail | `ModuleAWebQaTest.settingsFormNeedsACsrfToken` (known-defect) | #63 |
| TC-SEC-A02 | SEC-03 | Security | Configuration review, white-box; confirmed black-box | Checklist review + error guessing | Fresh `--reset`, any logged-in user | Read `server.error.*` in `application.properties`; open `/documents/abc` | `abc` as a document id | An error page without trace, class names or messages with internals | The page prints the exception class and a full stack trace with 76 lines naming `org.springframework` classes | Fail | `ModuleAQaTest.errorPagesHideInternalDetails` (known-defect) | #64 |
| TC-SEC-A03 | SEC-04 | Security | Web (MockMvc), white-box; confirmed black-box | Log inspection | Coordinator logged in | Save an API key in Settings; read the application log | `ai.apiKey=sk-test-SECRET1234` | The key is not in the log | The log line `Setting ai.apiKey changed from '' to 'sk-test-SECRET1234'` | Fail | `ModuleAWebQaTest.apiKeyIsNotWrittenToTheLog` (known-defect) | #65 |
| TC-SEC-A04 | SEC-01 | Security | Service, white-box | Review of stored values | Empty database | Create two users with the same password | `Password123` | Two different hashes, both bcrypt | As expected | Pass | `ModuleAQaTest.passwordHashesAreSalted` | None |

### 5.4 Module A traceability

| Requirement | Test cases | Issues |
| --- | --- | --- |
| USR-02 | TC-USR-001, TC-USR-002 | #58 |
| USR-03 | TC-USR-003, TC-USR-004 | #57 |
| USR-04 | TC-USR-005, TC-USR-010 | #56 |
| USR-05, SEC-05 | TC-USR-006 to TC-USR-009, TC-USR-011 | #61, #62 |
| STU-01 | TC-STU-001, TC-STU-002 | None |
| STU-02 | TC-STU-005 | None |
| STU-03 | TC-STU-003, TC-STU-004 | #59 |
| STU-04, APP-04 | TC-STU-006 | #60 |
| STU-04, SEC-06 | TC-STU-007 | None |
| SEC-01 | TC-SEC-A04 | None |
| SEC-02 | TC-SEC-A01 | #63 |
| SEC-03 | TC-SEC-A02 | #64 |
| SEC-04 | TC-SEC-A03 | #65 |

Not tested in Module A: USR-01 (the role model is fixed by the code and the seed), the 30-minute inactivity expiry
itself (only the configured value is checked, TC-USR-010) and SEC-07 (covered by Module B's #13).

# Module C Test Cases — Interviews, Offers, Notifications, Admin & Non-Functional

- **Owner:** Ronna (`track-ronna-interviews-offers`)
- **Primary Module Scope:** Interviews (`INT-01..05`), Offers & Allowance (`OFF-01..07`), Notifications (`NOT-01..05`), Administration (`ADM-01..05`), plus Performance & Usability (`PERF-01`, `PERF-03`, `PERF-05`, `USA-02`, `USA-04`, `USA-05`)
- **Precondition:** Fresh start via `.\start.cmd --reset` (`./start.sh --reset`) with Portal on `:8080` and Engine on `:8081`.

## 1. Test Cases

| Test Case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test Data | Expected Result | Actual Result | Status | Automated Test | Issue |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **TC-INT-001** | `INT-01` | Interviews | System / Integration | BVA | Logged in as `recruiter.qtech`; application in `SHORTLISTED` state on next Sunday. | 1. Open shortlisted application.<br>2. Schedule interview with durations `14`, `15`, `120`, and `121` minutes between `09:00` and `11:30`. | Durations: `14m`, `15m`, `120m`, `121m` | `14m` and `121m` refused; `15m` and `120m` accepted and move state to `INTERVIEW`. | `120m` slot refused by Engine upper bound. | Fail | `test_engine_api.py` (`TC-ENG-052`) | [Issue #2](https://github.com/yazninja/UniPlace/issues/2) |
| **TC-INT-002** | `INT-02`, `INT-05` | Interviews | Integration | BVA / Timezone | Logged in as `recruiter.qtech`; application in `SHORTLISTED` state. | 1. Try scheduling Friday `10:00–11:00`.<br>2. Try Sunday `07:59–08:30`.<br>3. Schedule Monday `16:00–17:00`.<br>4. Try Monday `17:30–18:01`. | Mon `16:00–17:00`, Mon `17:30–18:01`, Fri `10:00–11:00` | Fri, `07:59`, and `18:01` refused; Mon `16:00–17:00` accepted. | Mon `16:00–17:00` refused due to offset-less timestamp read as UTC. | Fail | `InterviewServiceQaTest` | [Issue #3](https://github.com/yazninja/UniPlace/issues/3) |
| **TC-INT-003** | `INT-03` | Interviews | Integration | BVA (Overlap vs Adjacent) | `recruiter.qtech` has an interview on Monday `10:00–11:00`. | 1. Schedule overlapping interview Monday `10:30–11:30`.<br>2. Schedule back-to-back interview Monday `11:00–11:30`. | Existing `10:00–11:00`; `10:30–11:30`; `11:00–11:30` | `10:30–11:30` refused; `11:00–11:30` accepted. | Back-to-back `11:00–11:30` refused as conflict. | Fail | `test_engine_api.py` (`TC-ENG-061/062`) | [Issue #4](https://github.com/yazninja/UniPlace/issues/4) |
| **TC-INT-004** | `INT-04`, `USA-05` | Interviews | System | State Transition | Application is in `INTERVIEW` state. | 1. As `student.amal`, request reschedule once, then a second time.<br>2. As `recruiter.qtech`, cancel interview and check confirmation prompt. | Active `INTERVIEW` application | First reschedule succeeds; second refused; cancel asks confirmation and returns state to `SHORTLISTED`. | `student.amal` can cancel/reschedule; `recruiter.qtech` sees confirmation prompt and application returns to `SHORTLISTED`. | Pass | — | — |
| **TC-OFF-001** | `OFF-01`, `APP-06` | Offers | System / White-Box | State Transition | Logged in as `recruiter.qtech`; application is in `SUBMITTED` state. | 1. Issue offer on `SUBMITTED` application via UI or `POST /applications/{id}/offer`. | `SUBMITTED` application ID + offer details | Refused (`APP-06` / `OFF-01` requires `INTERVIEW`). | Offer set to `OFFERED` without state check. | Fail | `OfferServiceQaTest` | [Issue #5](https://github.com/yazninja/UniPlace/issues/5) |
| **TC-OFF-002** | `OFF-02` | Offers | Unit / White-Box | BVA / Time Window | Settings response hours = `72`. | 1. Issue offer at `15:00` today.<br>2. Check response deadline.<br>3. Try accepting after deadline before scheduler runs. | Issued at `15:00`, `72h` window | Deadline is `issueTime + 72h`; accepting after deadline is refused. | Deadline truncated to `+3d 00:00` (`57h`) and `accept` lacks `respondBy` check. | Fail | `OfferServiceQaTest` | [Issue #6](https://github.com/yazninja/UniPlace/issues/6) |
| **TC-OFF-003** | `OFF-03`, `NOT-01` | Offers | System | Decision Table | Posting has `1` seat; `student.amal` has an `OFFERED` app + 1 other active app; `student.omar` has an active app on same posting. | 1. As `student.amal`, accept the offer.<br>2. Check `amal`'s other active app, posting status/seats, `omar`'s app, and Outbox. | `1` seat; `amal` + `omar` active | Posting becomes `FILLED`; `amal`'s other active app becomes `WITHDRAWN`; `omar`'s app becomes `REJECTED` with Outbox notification. | Cascading withdraw/reject/notify missing in `accept`. | Fail | `OfferServiceQaTest` | [Issue #7](https://github.com/yazninja/UniPlace/issues/7) |
| **TC-OFF-004** | `OFF-04` | Offers | Integration | Concurrency | Posting has `1` seat left; `student.amal` and `student.omar` both have `OFFERED` apps on it. | 1. Send two concurrent offer-acceptance requests at the same time. | `1` seat; 2 simultaneous accepts | At most 1 succeeds; seats never `< 0`; other is refused with explanation. | `findByIdForUpdate` not used in `OfferService.accept`. | Fail | — | [Issue #8](https://github.com/yazninja/UniPlace/issues/8) |
| **TC-OFF-005** | `OFF-05`, `USA-04` | Offers & Allowance | Black-Box API & UI | EP & BVA | Engine running on `:8081`; `transportSupplement=300`, `monthlyCap=5000`, `penaltyRate=0.05`, `penaltyCap=0.20`. | 1. Call `POST /allowance` with `monthlyAllowance=4800`, `weeklyHours=29` vs `30`, `60` days (`2` months), `lateDays=0`.<br>2. Check `QAR` formatting (`USA-04`). | `4800`, `30h`, `60d`, `0` late days | `+300` transport at `30h`, capped at `5000/mo` -> `QAR 10,000.00`. | Transport omitted and cap not applied in Engine. | Fail | `test_engine_api.py` (`TC-ENG-073/075/076`) | [Issue #9](https://github.com/yazninja/UniPlace/issues/9) |
| **TC-OFF-006** | `OFF-05`, `OFF-06`, `OFF-07` | Offers & Allowance | System / Integration | BVA | Offer is `ACCEPTED` with start date = today. | 1. Check statement before agreement date (`0%` penalty).<br>2. As `coordinator`, set agreement received dates at `+0d`, `+1d`, `+22d`, `+35d`.<br>3. Check statement (`OFF-06`). | Late days: `0`, `1`, `22`, `35` | No penalty until date set; `+1d` = `5%`; `+22d` = `20%`; `+35d` = `20%` cap; visible to Student & Coordinator. | Statement penalties and visibility for Student and Coordinator verified. | Pass | — | — |
| **TC-NOT-001** | `NOT-01`, `NOT-02`, `NOT-03` | Notifications | System | Role Access & Content | Clean `--reset`; submit & shortlist an application for `student.amal`. | 1. Check Outbox as `student.amal`, `student.omar`, and `coordinator`.<br>2. Check posting/company names and absence of secrets. | Submission & shortlist events | `amal` sees own notifications; `omar` does not; `coordinator` sees all; posting & company named; no secrets. | `student.amal`, `student.omar`, and `coordinator` see the expected notifications. | Pass | — | — |
| **TC-NOT-002** | `NOT-04` | Notifications | White-Box / System | State / Scheduler | Pending offer within `24h` of response deadline. | 1. Run/trigger `MaintenanceScheduler` reminder logic twice.<br>2. Check Outbox entries. | Offer `< 24h` to deadline | Only one reminder recorded per offer window. | Reminder flag not persisted; repeats every cycle. | Fail | `OfferServiceQaTest` | [Issue #10](https://github.com/yazninja/UniPlace/issues/10) |
| **TC-NOT-003** | `NOT-05` | Notifications | Integration | Fault Injection | Logged in as `coordinator`. | 1. Set SMTP host in Settings to `127.0.0.1:9999`.<br>2. As `recruiter.qtech`, shortlist an application. | Unreachable SMTP `127.0.0.1:9999` | Shortlist succeeds without blocking; failure logged. | Error reported: `"The e-mail to mubarak.1040@students.uniplace.edu.qa could not be sent. Check the e-mail settings and try again."` without blocking. | Pass | — | — |
| **TC-ADM-001** | `ADM-01`, `ADM-03`, `MAINT-02` | Admin & Settings | System / White-Box | Dynamic Config & Audit | Logged in as `coordinator`. | 1. Change `GOOD` active app limit from `5` to `1` in Settings without restart.<br>2. Check Audit Log.<br>3. Try applying as `student.amal`. | `GOOD` limit `5` -> `1` | Audit log records old/new values; limit `1` applies immediately without restart. | `SettingsService` static fields keep old limit until restart. | Fail | `SettingsServiceQaTest` | [Issue #11](https://github.com/yazninja/UniPlace/issues/11) |
| **TC-ADM-002** | `ADM-02` | Admin Reports | System | Functional & CSV | Logged in as `coordinator` with seeded data. | 1. Open all 4 Coordinator reports.<br>2. Export each to CSV and check header rows. | Seeded data | All 4 reports display values and export CSVs with header rows. | All CSV exports include header rows. | Pass | — | — |
| **TC-ADM-003** | `ADM-04` | Admin Dashboard | System | Boundary / Overdue | Logged in as `coordinator` with an overdue unanswered offer. | 1. Open Coordinator Dashboard and verify open postings, active apps, pending offers, and overdue offers. | Seeded + overdue offer | Accurate counts shown for all four metrics. | Offer and posting counts are accurate. | Pass | — | — |
| **TC-ADM-004** | `ADM-05`, `PERF-01`, `PERF-05` | Admin & Perf | Non-Functional | Load & Pagination | Logged in as `coordinator`. | 1. Generate `1,000` synthetic applications via `Tools -> Generate test data`.<br>2. Check `"Generated ..."` users cannot log in.<br>3. Check pagination (`20/page`) and response time (`<= 2s` p95). | `1,000` generated applications | Generated users cannot log in; lists are paginated (`<= 2s` p95). | Unbounded loading in Outbox/Coordinator/Dashboard (`PERF-05`). | Fail | — | [Issue #12](https://github.com/yazninja/UniPlace/issues/12) |
| **TC-USA-001** | `USA-02`, `USA-05` | Usability | Non-Functional | UI / Confirmation | Logged in as `recruiter.qtech` and `student.amal`. | 1. Check dates (`dd/MM/yyyy`) and times (`HH:mm`).<br>2. Trigger irreversible actions (`withdraw`, `reject`, `decline`, `suspend`). | Dates, times, irreversible actions | Dates `dd/MM/yyyy`, times `HH:mm`, confirmation prompt before irreversible actions. | Date format is `mm/dd/yyyy` instead of `dd/MM/yyyy`; times and confirmation prompts work. | Fail | — | TBD |

## 2. Module C Requirements Traceability Matrix

| Requirement ID | Test Case ID(s) |
| :--- | :--- |
| `INT-01` | `TC-INT-001` |
| `INT-02` | `TC-INT-002` |
| `INT-03` | `TC-INT-003` |
| `INT-04` | `TC-INT-004` |
| `INT-05` | `TC-INT-002`, `TC-INT-003` |
| `OFF-01` | `TC-OFF-001` |
| `OFF-02` | `TC-OFF-002` |
| `OFF-03` | `TC-OFF-003` |
| `OFF-04` | `TC-OFF-004` |
| `OFF-05` | `TC-OFF-005`, `TC-OFF-006` |
| `OFF-06` | `TC-OFF-006` |
| `OFF-07` | `TC-OFF-006` |
| `NOT-01` | `TC-OFF-003`, `TC-NOT-001` |
| `NOT-02` | `TC-NOT-001` |
| `NOT-03` | `TC-NOT-001` |
| `NOT-04` | `TC-NOT-002` |
| `NOT-05` | `TC-NOT-003` |
| `ADM-01` | `TC-ADM-001` |
| `ADM-02` | `TC-ADM-002` |
| `ADM-03` | `TC-ADM-001` |
| `ADM-04` | `TC-ADM-003` |
| `ADM-05` | `TC-ADM-004` |
| `PERF-01`, `PERF-05` | `TC-ADM-004` |
| `USA-02`, `USA-04`, `USA-05` | `TC-OFF-005`, `TC-USA-001` |