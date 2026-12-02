# Module B test cases: Companies, Postings and Applications

Author: Yazle Sean Ligot (GitHub: `yazninja`). Scope: COM-01 to COM-03, POS-01 to POS-07 and APP-01 to APP-09,
with the non-functional requirements that sit on the same screens (SEC-05, SEC-07, USA-01, USA-05, USA-06,
PERF-01). The complete Module B suite is `docs/test-cases.md`, section 2 (53 cases); this file holds the cases
that exercise the named rules below, one behaviour per case, and does not change any result recorded there.

**Status values:** *Pass*: observed equals expected. *Fail*: observed differs and the defect is in the linked
issue. Every case was confirmed from a fresh `./start.sh --reset` (Windows `.\start.cmd --reset`) for system
level, or on an empty in-memory database for the automated levels.

**Common preconditions.** Automated service and web cases: Spring test context, empty H2 database
(`IntegrationTest`), Engine replaced by a Mockito mock that answers *eligible* with score 70 unless stated.
System cases: fresh `--reset`, seeded accounts (password `Uniplace!2026`), dates relative to the start day.
Engine cases: `java -jar engine/uniplace-engine.jar`, stateless, no data setup.

## 1. Companies: approval, suspension freeze, unique names (COM-01 to COM-03)

| Test case ID | Requirement | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-MB-COM-01 | COM-01 | Service, white-box | EP | Recruiter without a company | Register a company | name, sector, e-mail | Saved as PENDING; not visible to students | As expected | Pass | `PostingsCompaniesQaTest.newCompanyIsPending` | None |
| TC-MB-COM-02 | COM-03 | Service, white-box | EP (name variants) | "QTech Solutions" exists | Register each variant | `qtech solutions`, `  QTECH SOLUTIONS  `, `QTech Solutions` | All refused | As expected | Pass | `PostingsCompaniesQaTest.registrationNameIsUnique` | None |
| TC-MB-COM-03 | COM-03 | Service, white-box | EP (update path) | "QTech Solutions" and "Pearl Logistics" exist | Rename Pearl Logistics | `  QTECH SOLUTIONS ` | Refused | Saved | Fail | `PostingsCompaniesQaTest.renameNameIsUnique` (known-defect) | #26 |
| TC-MB-COM-04 | COM-01 | Service, white-box | DT (status x suspend) | PENDING and APPROVED companies | Suspend each | - | PENDING refused; APPROVED becomes SUSPENDED | As expected | Pass | `PostingsCompaniesQaTest.suspendOnlyApproved` | None |
| TC-MB-COM-05 | COM-02 | Service, white-box | DT (status x action) | SUBMITTED application (score 70) of a SUSPENDED company | Recruiter shortlists it | - | Refused: applications frozen | Shortlisted | Fail | `ApplicationsQaTest.suspendedCompanyFrozen` (known-defect) | #20 |
| TC-MB-COM-06 | COM-02 | System, black-box | DT | Fresh `--reset` | Coordinator suspends Gulf Bank; `recruiter.gulfbank` shortlists Omar's Customer Experience Intern application | - | Refused | "Application shortlisted." | Fail | - | #20 |

## 2. Postings: dates and duration, seat floor, ownership, search (POS-02, POS-05, POS-06)

| Test case ID | Requirement | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-MB-POS-01 | POS-02 | Service, white-box | BVA (deadline) | APPROVED company and its recruiter | Create with the deadline today, then yesterday | today, today - 1 | Today saved; yesterday refused | As expected | Pass | `PostingsCompaniesQaTest.deadlineTodayOrLater` | None |
| TC-MB-POS-02 | POS-02 | Service, white-box | BVA (start vs deadline) | As TC-MB-POS-01 | Create with start equal to the deadline, then the next day | start = deadline, deadline + 1 | Equal refused; next day saved | As expected | Pass | `PostingsCompaniesQaTest.startAfterDeadline` | None |
| TC-MB-POS-03 | POS-02 | Service, white-box | BVA (minimum duration) | As TC-MB-POS-01 | Create with duration just under and exactly 4 weeks | end = start + 27 days, + 28 days | 27 days refused; 28 days saved | As expected | Pass | `PostingsCompaniesQaTest.minimumDuration` | None |
| TC-MB-POS-04 | POS-02 | Service, white-box | BVA (maximum duration) | As TC-MB-POS-01 | Create at exactly 6 months and 6 months + 1 day | end = start + 6 months (+ 0 / + 1 day) | 6 months saved; + 1 day refused | As expected | Pass | `PostingsCompaniesQaTest.maximumDuration` | None |
| TC-MB-POS-05 | POS-01, POS-05 | Service, white-box | BVA (seat floor) | DRAFT posting with 1 seat, owned by the recruiter | Reduce the seats to 0, then to 1 | seats = 0, 1 | 0 refused (floor is 1 seat); 1 saved | As expected | Pass | `PostingsCompaniesQaTest.seatsBoundaries` (`PostingService.apply` is the same validator on create and update) | None |
| TC-MB-POS-06 | POS-05, USR-05 | Web (MockMvc), white-box | Access-control (IDOR) | QTech posting; Lusail recruiter logged in | `GET /recruiter/postings/{qtech}/edit` | - | 403 access denied | As expected | Pass | `ModuleBSecurityQaTest.otherCompanyEditFormDenied` | None |
| TC-MB-POS-07 | POS-05, SEC-05 | Web (MockMvc), white-box | Access-control (IDOR) | As TC-MB-POS-06 | `POST /recruiter/postings/{qtech}` with a valid form and CSRF token | title `CHANGED BY LUSAIL` | Refused; title unchanged | Title changed | Fail | `ModuleBSecurityQaTest.otherCompanyUpdateDenied` (known-defect) | #14 |
| TC-MB-POS-08 | POS-06 | Service, white-box | EP (filter classes) | Two OPEN postings of one company, deadlines in 14 days and tomorrow | Search with the company filter only | companyId = QTech | Tomorrow's posting first | Creation (id) order: 14-day posting first | Fail | `PostingsCompaniesQaTest.companySearchSortedByDeadline` (known-defect) | #25 |
| TC-MB-POS-09 | POS-06 | Service, white-box | EP (skill and allowance filters) | Postings requiring Java (3,500 QAR) and Python (2,000 QAR) | Search by skill with mixed case and spaces; then by minimum allowance | skill `  jAvA `; min allowance 3,000 | Only the Java posting in both searches | As expected | Pass | `PostingsCompaniesQaTest.searchBySkillAndAllowance` | None |
| TC-MB-POS-10 | POS-07, COM-02 | Service, white-box | EP (visibility) | CLOSED posting 3 days past its deadline; OPEN posting of a SUSPENDED company | Ask whether each is visible to students | - | Closed posting visible; suspended company's posting hidden | As expected | Pass | `PostingsCompaniesQaTest.visibilityToStudents` | None |

## 3. Applications: letter bounds, active limits, idempotency, transitions, shortlist, ranking (APP-01 to APP-09)

| Test case ID | Requirement | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-MB-APP-01 | APP-01 | Service, white-box | BVA (letter bounds) | Eligible student; OPEN posting | Submit letters just outside, then on, the bounds | 99, 2,001, 100, 2,000 characters | 99 and 2,001 refused; 100 and 2,000 SUBMITTED | As expected | Pass | `ApplicationsQaTest.letterOutsideRange`, `letterOnBoundaries` | None |
| TC-MB-APP-02 | APP-02 | Service, white-box | BVA (limit 5) | GOOD-standing student (GPA 3.20) | Submit to 6 different postings | - | 5 accepted; the 6th refused | As expected | Pass | `ApplicationsQaTest.goodStandingLimit` | None |
| TC-MB-APP-03 | APP-02 | Service, white-box | EP (standing) + BVA (limit 2) | PROBATION student (GPA 1.85) | Submit to 3 different postings | - | 2 accepted; the 3rd refused | All 3 accepted | Fail | `ApplicationsQaTest.probationLimit` (known-defect) | #16 |
| TC-MB-APP-04 | APP-02 | Service, white-box | EP (states counted as active) | Student with 1 WITHDRAWN application | Count active applications | - | 0 | 1 | Fail | `ApplicationsQaTest.withdrawnNotCounted` (known-defect) | #17 |
| TC-MB-APP-05 | APP-02 | System, black-box | BVA (limit 5) | Fresh `--reset`; `student.amal` has 3 active + 1 WITHDRAWN | Apply to Customer Experience Intern, then Supply Chain Intern | - | Both accepted (4th and 5th active) | Second refused at 4 active | Fail | - | #17 |
| TC-MB-APP-06 | APP-03, APP-05 | Service, white-box | ST (double submit) | SUBMITTED application | Submit again to the same posting | identical request twice | Refused; exactly one active application | As expected | Pass | `ApplicationsQaTest.duplicateActiveRefused` | None |
| TC-MB-APP-07 | APP-03 | Service, white-box | ST (REJECTED to new SUBMITTED) | Application rejected by the recruiter | Submit again to the same OPEN posting | - | New SUBMITTED application | Refused: "You already have an active application" | Fail | `ApplicationsQaTest.reapplyAfterRejected` (known-defect) | #18 |
| TC-MB-APP-08 | APP-08, APP-06 | Service, white-box | ST (ACCEPTED to WITHDRAWN) | ACCEPTED application | Student withdraws it | - | Refused; stays ACCEPTED | WITHDRAWN | Fail | `ApplicationsQaTest.acceptedCannotBeWithdrawn` (known-defect) | #19 |
| TC-MB-APP-09 | APP-08, APP-06 | System, black-box | ST, direct request | Fresh `--reset` | `student.amal` accepts the Software Support Intern offer in one tab and presses Withdraw in a second, older tab | - | Refused | WITHDRAWN; seat stays taken | Fail | - | #19 |
| TC-MB-APP-10 | APP-07 | Service, white-box | BVA (threshold - 1) | SUBMITTED application, score 59 (threshold 60) | Shortlist without, then with, a justification | justification `" "`, then text | Refused, then SHORTLISTED | As expected | Pass | `ApplicationsQaTest.shortlistBelowThresholdNeedsJustification` | None |
| TC-MB-APP-11 | APP-07 | Service, white-box | BVA (threshold) | SUBMITTED application, score 60 (threshold 60) | Shortlist without a justification | - | SHORTLISTED | Refused: "The match score 60 is below the shortlist threshold 60" | Fail | `ApplicationsQaTest.shortlistAtThreshold` (known-defect) | #30 |
| TC-MB-APP-12 | APP-09 | Engine API, black-box | DT (one ranking key varied) | Engine running; stateless | `POST /rank` with equal scores, GPAs 3.0 and 3.5 | 2 candidates | GPA 3.5 first | GPA 3.0 first | Fail | `EngineContractQaTest.gpaBreaksScoreTiesDescending` (known-defect) | #46 |
| TC-MB-APP-13 | APP-09 | Engine API, black-box | BVA (seats vs candidates) | Engine running; stateless | `POST /rank` with 3 candidates and seats 1, 2 | - | `aboveCut` [1]; [1,2] | [1,2]; [1,2,3] | Fail | `EngineContractQaTest.aboveCutHoldsExactlySeatsIds` (known-defect) | #52 |
| TC-MB-APP-14 | APP-09 | Service, white-box | EP (seats still free) | Posting with 3 seats, 2 already taken | Rank the candidates; capture the request sent to the Engine | - | `seats` = 1 (still free) | `seats` = 3 (total) | Fail | - (system check on `/recruiter/postings/4/candidates`) | #53 |

## 4. Non-functional cases on the same screens

| Test case ID | Requirement | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TC-MB-NF-01 | SEC-07 | Web (MockMvc), white-box | Injection (stored XSS) | Company name contains `<img src=x onerror=alert(1)>` | Student requests `/postings` | - | Markup escaped | Raw tag in the HTML | Fail | `ModuleBSecurityQaTest.companyNameEscapedOnPostingList` (known-defect) | #13 |
| TC-MB-NF-02 | POS-05, SEC-05 | System, black-box | Access-control (IDOR) | Fresh `--reset` | `recruiter.lusail` submits its own edit form with the action changed to QTech's posting 1 | - | Access denied | QTech's posting overwritten | Fail | - | #14 |
| TC-MB-NF-03 | PERF-01 | System, non-functional | Response-time measurement | Fresh `--reset`, seed data only | Request each list 40 times; take the 95th percentile | `/postings`, `/postings?skill=sql`, `/recruiter/postings`, applications lists | p95 <= 2 s | p95 4.5 to 14.3 ms (01/12/2026) | Pass | manual run, recorded in `docs/test-cases.md` TC-POS-016 | None |
| TC-MB-NF-04 | USA-01 | System, black-box | Negative test (error guessing) | Fresh `--reset` | Trigger a limit refusal and a re-application refusal | - | The rule and the values are named | Generic "Unable to submit your application..." | Fail | - | #23 |
| TC-MB-NF-05 | USA-05 | System, black-box | Checklist review | Fresh `--reset` | Press Withdraw (student) and Reject (recruiter) once | - | A confirmation dialog first | Action runs immediately | Fail | - | #29 |
| TC-MB-NF-06 | USA-06 | System, black-box | Negative test | Fresh `--reset` | Trigger a business-rule refusal after typing a letter | letter of 152 characters | The letter is kept on the form | Letter box empty | Fail | - | #24 |

## Traceability

| Requirement | Test cases |
| --- | --- |
| COM-01 | TC-MB-COM-01, TC-MB-COM-04 |
| COM-02 | TC-MB-COM-05, TC-MB-COM-06, TC-MB-POS-10 |
| COM-03 | TC-MB-COM-02, TC-MB-COM-03 |
| POS-01 | TC-MB-POS-05 |
| POS-02 | TC-MB-POS-01, TC-MB-POS-02, TC-MB-POS-03, TC-MB-POS-04 |
| POS-05 | TC-MB-POS-05, TC-MB-POS-06, TC-MB-POS-07, TC-MB-NF-02 |
| POS-06 | TC-MB-POS-08, TC-MB-POS-09 |
| POS-07 | TC-MB-POS-10 |
| APP-01 | TC-MB-APP-01 |
| APP-02 | TC-MB-APP-02, TC-MB-APP-03, TC-MB-APP-04, TC-MB-APP-05 |
| APP-03 | TC-MB-APP-06, TC-MB-APP-07 |
| APP-05 | TC-MB-APP-06 |
| APP-06 | TC-MB-APP-08, TC-MB-APP-09 |
| APP-07 | TC-MB-APP-10, TC-MB-APP-11 |
| APP-08 | TC-MB-APP-08, TC-MB-APP-09 |
| APP-09 | TC-MB-APP-12, TC-MB-APP-13, TC-MB-APP-14 |
| SEC-05 | TC-MB-POS-07, TC-MB-NF-02 |
| SEC-07 | TC-MB-NF-01 |
| PERF-01 | TC-MB-NF-03 |
| USA-01 | TC-MB-NF-04 |
| USA-05 | TC-MB-NF-05 |
| USA-06 | TC-MB-NF-06 |

## Result

36 cases: 30 functional, 6 non-functional. 16 pass, 20 fail, 0 blocked. The 20 failures cover 16 defects
(#13, #14, #16, #17, #18, #19, #20, #23, #24, #25, #26, #29, #30, #46, #52, #53); four defects have two
cases each (#14, #17, #19, #20) because the service or Engine case and the system-level case both fail.
Four of the defects (#13, #14, #20, #26) also have a system-level twin in `docs/test-cases.md` section 2; the
twins agree with the results above.

Open defects found in this pass that are not Module B and therefore live in their own issues: #66 and #67
(allowance arithmetic, OFF-05) and #68 (contract limits, REL-02). They are covered by the existing Java
black-box suite, tagged `known-defect`: `EngineContractQaTest.monthEndIsExactlyOneMonth` (TC-MB-OFF-01),
`statementLabelMultipliesToAmount` (TC-MB-OFF-02) and `contractPermittedValuesAreAccepted` (TC-MB-REL-01).
