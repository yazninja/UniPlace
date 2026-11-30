# Final report input: Module B (Companies, Postings and Applications)

Author: Deema Shaath. Text for the final report (`docs/final-report.pdf`), organised by the questions of the
Submission Template. Issue numbers refer to GitHub Issues; every defect was reproduced twice from a fresh
`./start.sh --reset`.

## Q1. How we understood Module B

- **Flow.** A recruiter registers a company (PENDING until a coordinator approves it), creates postings as DRAFT
  and publishes them (OPEN). A student searches OPEN postings and applies with a motivation letter. The Portal
  checks the deadline, the letter length, duplicate and active-application limits, then asks the Engine
  (`POST /eligibility`) and stores the match score (`POST /match`). The recruiter then moves the application
  through the states of `ApplicationStateMachine`.
- **Where each rule lives.** Posting fields and dates: `PostingService.apply`. Deadline and visibility:
  `PostingService.acceptsApplications` / `visibleToStudents`. Limits, duplicates, freeze: `ApplicationService`.
  Ownership: `AccessGuard`, called by each controller handler. Engine requests: `EngineRequestMapper`.
- **What reverse engineering showed.** Rules are enforced in more than one place and not always the same way: the
  edit form checks ownership but the save does not; registration checks name uniqueness case-insensitively but
  renaming does not; `withdraw` bypasses the state machine that `transition` uses. These asymmetries became the
  main test targets.

## Q3. Module B test design and execution

- 53 designed test cases (`docs/test-cases.md`, section 2): 42 functional, 11 non-functional; 36 automated
  white-box tests (service and web level), 15 system-level checks, 2 specification reviews. Techniques: BVA, EP,
  decision tables, state transition testing, IDOR and injection tests, checklist reviews.
- Automated tests: `PostingsCompaniesQaTest`, `ApplicationsQaTest`, `ModuleBSecurityQaTest` in `portal/src/test`.
  The default run (`./mvnw test`) passes; the 12 `known-defect` tests fail by design and run with
  `./mvnw test -Dqa.defects -Dmaven.test.failure.ignore=true` (`tests/README.md`).
- Non-functional result: the Module B list pages answer in 4.5 to 14.3 ms at the 95th percentile with the seed
  data (PERF-01 limit: 2 s).

## Q4. Module B defects

| Issue | Title | Category | Severity | Requirement |
| --- | --- | --- | --- | --- |
| {I01} | Company name rendered unescaped on the student postings list (stored XSS) | security | Critical | SEC-07 |
| {I02} | A recruiter can overwrite another company's posting through the save request | security | Critical | POS-05, SEC-05 |
| {I03} | Eligibility check sends the Settings default minimum GPA instead of the posting's | integration | Critical | APP-04, POS-01 |
| {I04} | PROBATION students get the GOOD limit of 5 active applications instead of 2 | functional | Major | APP-02 |
| {I05} | WITHDRAWN applications counted as active | functional | Major | APP-02 |
| {I06} | No re-application after a REJECTED application | state | Major | APP-03 |
| {I07} | An ACCEPTED application can be withdrawn | state | Major | APP-08, APP-06 |
| {I08} | Applications of a SUSPENDED company are not frozen | state | Major | COM-02 |
| {I09} | Applications refused on the deadline day | functional | Major | POS-04 |
| {I10} | Engine reasons not shown when a student is not eligible | ui | Major | APP-04 |
| {I11} | Every refused application shows the same generic message | ui | Minor | USA-01 |
| {I12} | Motivation letter erased after a business-rule refusal | ui | Minor | USA-06 |
| {I13} | Company search not sorted by deadline | functional | Minor | POS-06 |
| {I14} | Rename accepts a duplicate company name differing in case or spaces | functional | Minor | COM-03 |
| {I15} | Specification contradiction: 48-hour vs 72-hour offer response window | requirements | Major | NOT-04, OFF-02 |
| {I16} | Specification ambiguity: "recently passed" has no period | requirements | Minor | POS-07 |
| {I17} | Withdraw and Reject run without confirmation | ui | Minor | USA-05 |
| {I18} | Score equal to the shortlist threshold needs a justification | functional | Minor | APP-07 |
| {I19} | Recruiter applications list shows dates as MM/dd/yyyy | ui | Minor | USA-02 |

Module B totals: 19 defects; Critical 3, Major 8, Minor 8. By category: security 2, integration 1, functional 6,
state 3, ui 5, requirements 2. Critical defects: {I01}, {I02}, {I03}.

## Q5. Root causes and recommendations (Module B)

**1. Rules enforced in one entry point but not in its sibling.** {I02} (ownership checked on the edit form, not on
save), {I14} (uniqueness checked on create, not on rename), {I07} (`transition` uses the state machine, `withdraw`
sets the state directly), {I12} and {I11} (one exception branch keeps the input and message, the other drops them).
*Cause:* checks live in controllers and individual methods instead of one place every path must go through.
*Why the vendor's tests missed it:* they test the happy path of one entry point per rule.
*Recommendations:* (P1) move ownership checks into the service methods (`PostingService.update(user, id, form)`),
so no controller can forget them ({I02}); (P1) route every state change through `transition`/`move`, including
`withdraw` ({I07}); (P2) one `validate` path for create and update, using `nameTaken(name, excludeId)` ({I14});
(P2) one refusal handler that always keeps the form input and the service's message ({I11}, {I12}).

**2. Wrong comparisons and boundaries in business rules.** {I04} (enum compared with a `String`, always false),
{I09} (`isBefore` instead of "not after" on an inclusive deadline), {I18} (`<=` instead of `<`), {I05} (active
states written as an exclusion list that forgot WITHDRAWN), {I13} (`order by id` in one query).
*Cause:* rules re-implemented by hand at each use instead of reusing the domain definitions
(`ApplicationState.isActive()`, `Standing.PROBATION`).
*Why missed:* no boundary tests: the vendor's tests use values in the middle of each range and only GOOD-standing
students.
*Recommendations:* (P1) compare `student.getStanding() == Standing.PROBATION` ({I04}) and count with
`ApplicationState.ACTIVE` ({I05}); (P1) `!today.isAfter(deadline)` ({I09}); (P2) `score < threshold` ({I18});
(P3) `order by p.deadline` in `findVisibleForCompany` ({I13}); add the BVA tests in `ApplicationsQaTest` and
`PostingsCompaniesQaTest` to the vendor suite.

**3. Portal-to-Engine contract mapped from the wrong source.** {I03} (Settings default GPA sent instead of the
posting's), {I10} (Engine reasons dropped before display). *Cause:* the mapper mixes posting and Settings fields
without a contract test; the controller does not pass `getReasons()` to the view. *Why missed:* the vendor's
tests mock the Engine and never assert the request body or the rendered reasons. *Recommendations:* (P1) send
`posting.getMinGpa()` and add a request-capturing test (`ApplicationsQaTest.eligibilityUsesPostingMinimumGpa`)
({I03}); (P2) add `reasons` to the flash attributes ({I10}).

**4. Output escaping disabled in one template.** {I01}. *Cause:* `th:utext` used where `th:text` is required;
no input or output policy for recruiter-entered text. *Recommendation:* (P1) use `th:text`; forbid `th:utext`
with a build-time check (for example a test that greps templates) and add an XSS test per role screen.

**5. Incomplete state rules.** {I08} (freeze checks PENDING only), {I06} (re-application blocked after REJECTED),
{I17} (confirmation missing on two irreversible actions). *Cause:* the requirement's state lists were translated
partially. *Recommendations:* (P2) refuse every status other than APPROVED in `assertNotFrozen` ({I08}); check
only active states for duplicates ({I06}); (P2) add `data-confirm` to the withdraw and reject forms ({I17}).

**6. Specification defects.** {I15}, {I16}. *Recommendation:* the coordinator fixes the response window to the
Settings value in NOT-04 and gives POS-07 a measurable period.
