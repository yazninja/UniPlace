# Test design

Designed test cases for the three primary modules and the other areas we tested. Every case traces to a
requirement ID from *Project-Requirements* (or to the Engine contract `engine/openapi.yaml`), names the technique
that derived it, and links its automated test and the issue it found. The commands that run the automated tests
are in `tests/README.md`.

| Section | Module | Requirements | Owner |
| --- | --- | --- | --- |
| [1](#1-engine-api-black-box) | Engine API (black-box) | Engine contract, STU-04, APP-04, REL-02 | Yazle Sean Ligot |
| [2](#2-module-b-companies-postings-and-applications) | Module B: Companies, Postings and Applications | COM, POS, APP, with SEC-05, SEC-07, USA-01, USA-05, USA-06, PERF-01 | Deema Shaath |
| 3 | Module C: Interviews, Offers, Notifications and Administration | INT, OFF, NOT, ADM, with PERF and USA | Ronna Anjela R. Canaria (`docs/ron-test-cases-module-c.md`) |

**Status values:** *Pass*: the observed result equals the expected result. *Fail*: it does not, and the
defect is reported in the linked issue. *Blocked*: the case could not run.

**Known-defect tests** assert the requirement and therefore fail on the vendor's code; they are tagged
`known-defect` and run with `./mvnw test -Dqa.defects` (see `tests/README.md`).

## 1. Engine API (black-box)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| ENG-05 | Engine contract `POST /match`; APP-04 (match score stored with the application) | Engine API | API, black-box | Equivalence partitioning + contract check | Engine running on `127.0.0.1:8081`; stateless, no data setup | `POST /api/v1/match` with the JSON at right; inspect `score` and `matchedRequired` | `{"studentSkills":[" Java ","SQL"],"requiredSkills":["java","SQL","Docker","Git"]}`; no `niceToHaveSkills` | 200; `score` = 35 (70 × 2/4); `matchedRequired` contains both `java` and `SQL` (2 entries) | `score` = 48; `matchedRequired` = `["SQL"]` (1 entry) | Fail | `EngineApiTest.eng05MatchNormalisesSkillsWithoutNiceToHaves` | TBD |
| ENG-12 | STU-04 (transcript valid for 180 days, issue date is day 1); Engine contract `POST /eligibility` | Engine API | API, black-box | Boundary value analysis | Engine running; `asOf` passed explicitly, so repeatable after `--reset` | `POST /api/v1/eligibility` twice, changing only the transcript `issueDate` | `asOf=2026-11-28`; `issueDate=2026-06-02` (day 180), then `2026-06-01` (day 181); valid CV and transcript PDFs | First response `eligible=true`; second `eligible=false` | First response `eligible=false`, reason: `Transcript issued on 2026-06-02 is not valid on 2026-11-28`; second `false` | Fail | `EngineApiTest.eng12TranscriptValidityBoundary` | TBD |
| ENG-21 | REL-02 (invalid input answered with 400 and the field name, never 500) | Engine API | API, black-box | Invalid-input (negative) test | Engine running; stateless | `POST /api/v1/match` with an empty required-skill list; check status and error body | `{"studentSkills":["Java"],"requiredSkills":[]}` | 400 with `error="validation"`, a non-blank `field`, and a `message`; never 500 | 400 with `error="validation"` and a non-blank `field` | Pass | `EngineApiTest.eng21EmptyRequiredSkillsReturnsValidationError` | None |

Both failing cases were reproduced directly against the Engine with `curl.exe`. The assertions encode the
contract and are not weakened to make them pass.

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
| TC-POS-010 | POS-04 | Postings | Service, white-box | BVA | OPEN posting whose deadline is today | Ask whether it accepts applications today and tomorrow | today, today + 1 | Today: yes (until 23:59); tomorrow: no | Today: no | Fail | `PostingsCompaniesQaTest.deadlineDayIsInclusive` (known-defect) | {I09} |
| TC-POS-011 | POS-04, APP-01 | Postings | System, black-box | BVA | Fresh `--reset`; logged in as `student.amal` | Open **QA Automation Intern** (deadline today) | — | Application form shown | "This posting is not accepting applications." | Fail | — | {I09} |
| TC-POS-012 | POS-06 | Postings | Service, white-box | EP (search filter classes) | Two OPEN postings of one company, deadlines in 14 days and tomorrow | Search with only the company filter | companyId = QTech | Tomorrow's posting first | Creation (id) order: 14-day posting first | Fail | `PostingsCompaniesQaTest.companySearchSortedByDeadline` (known-defect) | {I13} |
| TC-POS-013 | POS-06 | Postings | Service, white-box | EP | Postings requiring Java (3,500 QAR) and Python (2,000 QAR) | Search by skill with mixed case and spaces; then by minimum allowance | skill `"  jAvA "`; min allowance 3000 | Only the Java posting in both searches | As expected | Pass | `PostingsCompaniesQaTest.searchBySkillAndAllowance` | None |
| TC-POS-014 | POS-07, COM-02 | Postings | Service, white-box | EP | CLOSED posting 3 days past its deadline; OPEN posting of a SUSPENDED company | Ask whether each is visible to students | — | Closed posting visible; suspended company's posting hidden | As expected | Pass | `PostingsCompaniesQaTest.visibilityToStudents` | None |
| TC-POS-015 | POS-07 | Postings | Requirements review | Testability review | — | Derive a boundary value for "recently passed" | — | A measurable period | No period defined (vendor chose 7 days) | Fail | — | {I16} |
| TC-POS-016 | PERF-01 | Postings | System, non-functional | Response-time measurement | Fresh `--reset`, seed data only | Request each list 40 times and take the 95th percentile | `/postings`, `/postings?skill=sql`, `/recruiter/postings`, `/applications` (student and recruiter), `/coordinator/applications` | p95 ≤ 2 s | p95 between 4.5 and 14.3 ms (01/12/2026) | Pass (seed data only; the +1,000-application load is in Module C, TC-ADM-004) | — | None |

### 2.2 Companies (COM)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-COM-001 | COM-01 | Companies | Service, white-box | EP | Recruiter without a company | Register a company | name, sector, e-mail | Company saved as PENDING | As expected | Pass | `PostingsCompaniesQaTest.newCompanyIsPending` | None |
| TC-COM-002 | COM-03 | Companies | Service, white-box | EP (name variants) | Company "QTech Solutions" exists | Register a company with each variant | `qtech solutions`, `  QTECH SOLUTIONS  `, `QTech Solutions` | All refused | As expected | Pass | `PostingsCompaniesQaTest.registrationNameIsUnique` | None |
| TC-COM-003 | COM-03 | Companies | Service, white-box | EP (name variants, update path) | Companies "QTech Solutions" and "Pearl Logistics" | Rename Pearl Logistics | `  QTECH SOLUTIONS ` | Refused | Saved | Fail | `PostingsCompaniesQaTest.renameNameIsUnique` (known-defect) | {I14} |
| TC-COM-004 | COM-01 | Companies | Service, white-box | DT (status × suspend) | PENDING and APPROVED companies | Suspend each | — | PENDING refused; APPROVED → SUSPENDED | As expected | Pass | `PostingsCompaniesQaTest.suspendOnlyApproved` | None |
| TC-COM-005 | COM-02 | Companies | Service, white-box | DT (status × application action) | SUBMITTED application (score 70) of a SUSPENDED company | Recruiter shortlists it | — | Refused: applications frozen | Shortlisted | Fail | `ApplicationsQaTest.suspendedCompanyFrozen` (known-defect) | {I08} |
| TC-COM-006 | COM-02 | Companies | System, black-box | DT | Fresh `--reset` | Coordinator suspends Gulf Bank; `recruiter.gulfbank` shortlists Omar's Customer Experience Intern application | — | Refused | "Application shortlisted." | Fail | — | {I08} |
| TC-COM-007 | SEC-07, COM-01 | Companies | System, black-box | Injection (stored XSS) | Fresh `--reset` | `recruiter.qtech` saves a company name containing `<img src=x onerror=alert(document.domain)>`; `student.amal` opens **Postings** | HTML/JavaScript payload | Name shown as text; no script runs | Script runs on the postings list | Fail | — | {I01} |
| TC-COM-008 | COM-03 | Companies | System, black-box | EP | Fresh `--reset` | `recruiter.pearl` renames the company to `  GULF BANK ` | — | Refused | Saved; two "Gulf Bank" companies listed | Fail | — | {I14} |

### 2.3 Applications (APP)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-APP-001 | APP-01 | Applications | Service, white-box | BVA | Eligible student; OPEN posting | Submit letters just outside the range | 99 and 2,001 characters | Both refused | As expected | Pass | `ApplicationsQaTest.letterOutsideRange` | None |
| TC-APP-002 | APP-01 | Applications | Service, white-box | BVA | As TC-APP-001 | Submit letters on the boundaries | 100 and 2,000 characters | Both SUBMITTED | As expected | Pass | `ApplicationsQaTest.letterOnBoundaries` | None |
| TC-APP-003 | APP-01, POS-03 | Applications | Service, white-box | EP (posting status) | DRAFT posting | Submit an application | valid letter | Refused | As expected | Pass | `ApplicationsQaTest.draftPostingRefused` | None |
| TC-APP-004 | APP-02 | Applications | Service, white-box | BVA (limit 5) | GOOD-standing student (GPA 3.20) | Submit to 6 different postings | — | 5 accepted; the 6th refused | As expected | Pass | `ApplicationsQaTest.goodStandingLimit` | None |
| TC-APP-005 | APP-02 | Applications | Service, white-box | EP (standing) + BVA (limit 2) | PROBATION student (GPA 1.85) | Submit to 3 different postings | — | 2 accepted; the 3rd refused | All 3 accepted | Fail | `ApplicationsQaTest.probationLimit` (known-defect) | {I04} |
| TC-APP-006 | APP-02 | Applications | System, black-box | EP (standing) | Fresh `--reset`; coordinator sets Default minimum GPA 1.50 | `student.omar` (Probation, 1 active) applies to 3 postings | Supply Chain, Field Operations, Health Informatics | 1 accepted, then refused at 2 active | All accepted: 4 active | Fail | — | {I04} |
| TC-APP-007 | APP-02 | Applications | Service, white-box | EP (states counted as active) | Student with 1 WITHDRAWN application | Count active applications | — | 0 | 1 | Fail | `ApplicationsQaTest.withdrawnNotCounted` (known-defect) | {I05} |
| TC-APP-008 | APP-02 | Applications | System, black-box | BVA (limit 5) | Fresh `--reset`; `student.amal` has 3 active + 1 WITHDRAWN | Apply to Customer Experience Intern, then Supply Chain Intern | — | Both accepted (4th and 5th active) | Second refused at 4 active | Fail | — | {I05} |
| TC-APP-009 | APP-03 | Applications | Service, white-box | ST (active → new) | SUBMITTED application | Submit again to the same posting | — | Refused | As expected | Pass | `ApplicationsQaTest.duplicateActiveRefused` | None |
| TC-APP-010 | APP-03 | Applications | Service, white-box | ST (WITHDRAWN → new SUBMITTED) | Application withdrawn by the student | Submit again to the same OPEN posting | — | New SUBMITTED application | As expected | Pass | `ApplicationsQaTest.reapplyAfterWithdrawn` | None |
| TC-APP-011 | APP-03 | Applications | Service, white-box | ST (REJECTED → new SUBMITTED) | Application rejected by the recruiter | Submit again to the same OPEN posting | — | New SUBMITTED application | Refused: "You already have an active application" | Fail | `ApplicationsQaTest.reapplyAfterRejected` (known-defect) | {I06} |
| TC-APP-012 | APP-04, POS-01 | Applications | Integration, white-box | EP (GPA vs posting minimum) | Student GPA 1.85; posting minimum GPA 1.50 | Submit; capture the request sent to the Engine | — | `minGpa` = 1.50 (the posting's) | `minGpa` = 2.00 (Settings default) | Fail | `ApplicationsQaTest.eligibilityUsesPostingMinimumGpa` (known-defect) | {I03} |
| TC-APP-013 | APP-04, POS-01 | Applications | System, black-box | EP | Fresh `--reset` | `student.omar` (GPA 1.85) applies to Supply Chain Intern (minimum 1.50); coordinator lowers only the Settings default to 1.50; Omar retries | — | First attempt accepted | Refused, then accepted after the Settings change | Fail | — | {I03} |
| TC-APP-014 | APP-04 | Applications | Service, white-box | Negative test | Engine mock answers *not eligible* with 2 reasons | Submit | — | Refused, no application saved, both reasons kept | As expected | Pass | `ApplicationsQaTest.ineligibleRefusedWithReasons` | None |
| TC-APP-015 | APP-04, USA-01 | Applications | System, black-box | Negative test | Fresh `--reset` | `student.omar` (GPA 1.85) applies to Backend Developer Intern | — | Each Engine reason listed | Only "You are not eligible for this posting" | Fail | — | {I10} |
| TC-APP-016 | APP-07 | Applications | Service, white-box | BVA (threshold − 1) | SUBMITTED application, score 59 (threshold 60) | Shortlist without, then with, a justification | justification `" "`, then text | Refused, then SHORTLISTED | As expected | Pass | `ApplicationsQaTest.shortlistBelowThresholdNeedsJustification` | None |
| TC-APP-017 | APP-07 | Applications | Service, white-box | BVA (threshold) | SUBMITTED application, score 60 (threshold 60) | Shortlist without a justification | — | SHORTLISTED | Refused: "The match score 60 is below the shortlist threshold 60" | Fail | `ApplicationsQaTest.shortlistAtThreshold` (known-defect) | {I18} |
| TC-APP-018 | APP-08, APP-06 | Applications | Service, white-box | ST (ACCEPTED → WITHDRAWN) | ACCEPTED application | Student withdraws it | — | Refused; stays ACCEPTED | WITHDRAWN | Fail | `ApplicationsQaTest.acceptedCannotBeWithdrawn` (known-defect) | {I07} |
| TC-APP-019 | APP-08, APP-06 | Applications | System, black-box | ST, direct request | Fresh `--reset` | `student.amal` accepts the Software Support Intern offer in one tab and presses Withdraw in a second, older tab | — | Refused | WITHDRAWN; seat stays taken | Fail | — | {I07} |
| TC-APP-020 | USR-05 | Applications | Service, white-box | Access-control test | SUBMITTED application of QTech | Gulf Bank's recruiter shortlists it | — | Forbidden | As expected | Pass | `ApplicationsQaTest.otherRecruiterForbidden` | None |
| TC-APP-021 | USA-01 | Applications | System, black-box | Negative test (error guessing) | Fresh `--reset` | Trigger a limit refusal (TC-APP-008) and a re-application refusal (TC-APP-011 steps) | — | The rule and the values are named | Generic "Unable to submit your application…" | Fail | — | {I11} |
| TC-APP-022 | USA-06 | Applications | System, black-box | Negative test | Fresh `--reset` | Trigger a business-rule refusal with a typed letter | letter of 152 characters | The letter is kept on the form | Letter box empty | Fail | — | {I12} |
| TC-APP-023 | USA-05 | Applications | System, black-box | Checklist review | Fresh `--reset` | Press **Withdraw application** (student) and **Reject** (recruiter) once | — | A confirmation dialog first | Action runs immediately | Fail | — | {I17} |
| TC-APP-024 | USA-02 | Applications | System, black-box | Checklist review, EP on role | Fresh `--reset` | Compare the **Submitted** column of the applications list as student, recruiter and coordinator | — | dd/MM/yyyy HH:mm for every role | Recruiter sees MM/dd/yyyy HH:mm | Fail | — | {I19} |

### 2.4 Security of postings (web layer)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-SEC-B01 | POS-05, USR-05 | Postings | Web (MockMvc), white-box | Access-control (IDOR) test | QTech posting; Lusail recruiter logged in | `GET /recruiter/postings/{qtech}/edit` | — | 403 access denied | As expected | Pass | `ModuleBSecurityQaTest.otherCompanyEditFormDenied` | None |
| TC-SEC-B02 | POS-05, SEC-05 | Postings | Web (MockMvc), white-box | Access-control (IDOR) test | As TC-SEC-B01 | `POST /recruiter/postings/{qtech}` with a valid form and CSRF token | title `CHANGED BY LUSAIL` | Refused; title unchanged | Title changed | Fail | `ModuleBSecurityQaTest.otherCompanyUpdateDenied` (known-defect) | {I02} |
| TC-SEC-B03 | SEC-07 | Postings | Web (MockMvc), white-box | Injection (stored XSS) | Company name contains `<img src=x onerror=alert(1)>` | Student requests `/postings` | — | Markup escaped | Raw tag in the HTML | Fail | `ModuleBSecurityQaTest.companyNameEscapedOnPostingList` (known-defect) | {I01} |
| TC-SEC-B04 | POS-05, SEC-05 | Postings | System, black-box | Access-control (IDOR) test | Fresh `--reset` | `recruiter.lusail` submits its own edit form with the action changed to QTech's posting 1 | — | Access denied | QTech's posting overwritten | Fail | — | {I02} |

### 2.5 Specification review (Module B and related)

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-SPEC-B01 | NOT-04, OFF-02, ADM-01 | Specification | Requirements review | Consistency check | — | Compare every response-window length in the Requirements | — | One definition | 48 hours (NOT-04) vs 72 hours from Settings (OFF-02) | Fail | — | {I15} |

### 2.6 Module B traceability

| Requirement | Test cases | Issues |
| --- | --- | --- |
| COM-01 | TC-COM-001, TC-COM-004, TC-COM-007 | {I01} |
| COM-02 | TC-POS-009, TC-POS-014, TC-COM-005, TC-COM-006 | {I08} |
| COM-03 | TC-COM-002, TC-COM-003, TC-COM-008 | {I14} |
| POS-01 | TC-POS-001 to TC-POS-004, TC-APP-012, TC-APP-013 | {I03} |
| POS-02 | TC-POS-005 to TC-POS-008 | None |
| POS-03 | TC-POS-009, TC-APP-003 | None |
| POS-04 | TC-POS-010, TC-POS-011 | {I09} |
| POS-05 | TC-SEC-B01, TC-SEC-B02, TC-SEC-B04 | {I02} |
| POS-06 | TC-POS-012, TC-POS-013 | {I13} |
| POS-07 | TC-POS-014, TC-POS-015 | {I16} |
| APP-01 | TC-APP-001 to TC-APP-003, TC-POS-011 | {I09} |
| APP-02 | TC-APP-004 to TC-APP-008 | {I04}, {I05} |
| APP-03 | TC-APP-009 to TC-APP-011 | {I06} |
| APP-04 | TC-APP-012 to TC-APP-015 | {I03}, {I10} |
| APP-06 | TC-APP-018, TC-APP-019 | {I07} |
| APP-07 | TC-APP-016, TC-APP-017 | {I18} |
| APP-08 | TC-APP-018, TC-APP-019 | {I07} |
| USR-05, SEC-05 | TC-APP-020, TC-SEC-B01, TC-SEC-B02, TC-SEC-B04 | {I02} |
| SEC-07 | TC-COM-007, TC-SEC-B03 | {I01} |
| USA-01 | TC-APP-015, TC-APP-021 | {I10}, {I11} |
| USA-02 | TC-APP-024 | {I19} |
| USA-05 | TC-APP-023 | {I17} |
| USA-06 | TC-APP-022 | {I12} |
| PERF-01 | TC-POS-016 | None |
| NOT-04, OFF-02 | TC-SPEC-B01 | {I15} |

Not tested in Module B: APP-05 (double submission: needs a concurrency harness), APP-09 (Engine ranking, covered
by the Engine API tests) and APP-10 (pagination: partly covered by Module C's PERF-05 checks).
