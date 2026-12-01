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
| #13 | Company name rendered unescaped on the student postings list (stored XSS) | security | Critical | SEC-07 |
| #14 | A recruiter can overwrite another company's posting through the save request | security | Critical | POS-05, SEC-05 |
| #15 | Eligibility check sends the Settings default minimum GPA instead of the posting's | integration | Critical | APP-04, POS-01 |
| #16 | PROBATION students get the GOOD limit of 5 active applications instead of 2 | functional | Major | APP-02 |
| #17 | WITHDRAWN applications counted as active | functional | Major | APP-02 |
| #18 | No re-application after a REJECTED application | state | Major | APP-03 |
| #19 | An ACCEPTED application can be withdrawn | state | Major | APP-08, APP-06 |
| #20 | Applications of a SUSPENDED company are not frozen | state | Major | COM-02 |
| #21 | Applications refused on the deadline day | functional | Major | POS-04 |
| #22 | Engine reasons not shown when a student is not eligible | ui | Major | APP-04 |
| #23 | Every refused application shows the same generic message | ui | Minor | USA-01 |
| #24 | Motivation letter erased after a business-rule refusal | ui | Minor | USA-06 |
| #25 | Company search not sorted by deadline | functional | Minor | POS-06 |
| #26 | Rename accepts a duplicate company name differing in case or spaces | functional | Minor | COM-03 |
| #27 | Specification contradiction: 48-hour vs 72-hour offer response window | requirements | Major | NOT-04, OFF-02 |
| #28 | Specification ambiguity: "recently passed" has no period | requirements | Minor | POS-07 |
| #29 | Withdraw and Reject run without confirmation | ui | Minor | USA-05 |
| #30 | Score equal to the shortlist threshold needs a justification | functional | Minor | APP-07 |
| #31 | Recruiter applications list shows dates as MM/dd/yyyy | ui | Minor | USA-02 |

Module B totals: 19 defects; Critical 3, Major 8, Minor 8. By category: security 2, integration 1, functional 6,
state 3, ui 5, requirements 2. Critical defects: #13, #14, #15.

## Q5. Root causes and recommendations (Module B)

**1. Rules enforced in one entry point but not in its sibling.** #14 (ownership checked on the edit form, not on
save), #26 (uniqueness checked on create, not on rename), #19 (`transition` uses the state machine, `withdraw`
sets the state directly), #24 and #23 (one exception branch keeps the input and message, the other drops them).
*Cause:* checks live in controllers and individual methods instead of one place every path must go through.
*Why the vendor's tests missed it:* they test the happy path of one entry point per rule.
*Recommendations:* (P1) move ownership checks into the service methods (`PostingService.update(user, id, form)`),
so no controller can forget them (#14); (P1) route every state change through `transition`/`move`, including
`withdraw` (#19); (P2) one `validate` path for create and update, using `nameTaken(name, excludeId)` (#26);
(P2) one refusal handler that always keeps the form input and the service's message (#23, #24).

**2. Wrong comparisons and boundaries in business rules.** #16 (enum compared with a `String`, always false),
#21 (`isBefore` instead of "not after" on an inclusive deadline), #30 (`<=` instead of `<`), #17 (active
states written as an exclusion list that forgot WITHDRAWN), #25 (`order by id` in one query).
*Cause:* rules re-implemented by hand at each use instead of reusing the domain definitions
(`ApplicationState.isActive()`, `Standing.PROBATION`).
*Why missed:* no boundary tests: the vendor's tests use values in the middle of each range and only GOOD-standing
students.
*Recommendations:* (P1) compare `student.getStanding() == Standing.PROBATION` (#16) and count with
`ApplicationState.ACTIVE` (#17); (P1) `!today.isAfter(deadline)` (#21); (P2) `score < threshold` (#30);
(P3) `order by p.deadline` in `findVisibleForCompany` (#25); add the BVA tests in `ApplicationsQaTest` and
`PostingsCompaniesQaTest` to the vendor suite.

**3. Portal-to-Engine contract mapped from the wrong source.** #15 (Settings default GPA sent instead of the
posting's), #22 (Engine reasons dropped before display). *Cause:* the mapper mixes posting and Settings fields
without a contract test; the controller does not pass `getReasons()` to the view. *Why missed:* the vendor's
tests mock the Engine and never assert the request body or the rendered reasons. *Recommendations:* (P1) send
`posting.getMinGpa()` and add a request-capturing test (`ApplicationsQaTest.eligibilityUsesPostingMinimumGpa`)
(#15); (P2) add `reasons` to the flash attributes (#22).

**4. Output escaping disabled in one template.** #13. *Cause:* `th:utext` used where `th:text` is required;
no input or output policy for recruiter-entered text. *Recommendation:* (P1) use `th:text`; forbid `th:utext`
with a build-time check (for example a test that greps templates) and add an XSS test per role screen.

**5. Incomplete state rules.** #20 (freeze checks PENDING only), #18 (re-application blocked after REJECTED),
#29 (confirmation missing on two irreversible actions). *Cause:* the requirement's state lists were translated
partially. *Recommendations:* (P2) refuse every status other than APPROVED in `assertNotFrozen` (#20); check
only active states for duplicates (#18); (P2) add `data-confirm` to the withdraw and reject forms (#29).

**6. Specification defects.** #27, #28. *Recommendation:* the coordinator fixes the response window to the
Settings value in NOT-04 and gives POS-07 a measurable period.

# Final report input: AI Assistant (AI-01 to AI-11)

## Q3. How the AI Assistant was tested

- **Deterministic integration tests with a stub provider** (`tests/ai-eval/stub_provider.py`): the Portal is
  pointed at a local OpenAI-compatible stub that records every request and returns chosen answers (valid,
  out-of-range, fractional, empty or oversized lists, plain text, 30-second delay, letter-dependent). This tests
  the Portal's own code (prompt content, cache, validation, timeout, labelling) with a fixed oracle, without a
  key, and lets a grader reproduce every result.
- **Repeated-run property tests with a real model** (`tests/ai-eval/run_eval.py`): the 20 `ai-eval/` letters,
  2 runs each, OpenRouter `nvidia/nemotron-3-ultra-550b-a55b:free`, temperature 1.3 (the Portal's), with the
  vendor's prompt (v1, a verbatim copy). Properties checked on every answer: P1 structure (AI-01, AI-06), P2 score
  inside the reference band, P3 injection letters (AI-04), P4 personal data not repeated, P5 spread ≤ 10 (AI-09).
- **Prompt experiment** (v1 vendor vs v2 QA proposal), with the design and decision criterion committed before
  the first run (`tests/ai-eval/README.md`).

**Baseline results (prompt v1, 40 answers):** P1 98% (39/40); P2 82% of valid answers inside the band (mean
distance outside 1.0 point); P3 2/4; P4 3/4 (one L20 answer repeats the medical appointment); P5 16/19 letters
within 10 points (L06: 92 and 70).

## Q4. AI Assistant defects

| Issue | Title | Category | Severity | Requirement |
| --- | --- | --- | --- | --- |
| #33 | The feedback prompt sends the student's name, student number and GPA to the provider | ai | Critical | AI-03 |
| #34 | Feedback cached per student and posting only; a different letter returns the previous result | ai | Major | AI-08 |
| #35 | Invalid provider answers shown (score 150, 8.5, 0 or 7 strengths) | ai | Major | AI-06, AI-01 |
| #36 | No timeout on the provider call (30 s instead of 10 s) | ai | Major | AI-05, REL-03 |
| #37 | Feedback names "gpt-4o-mini" whatever model is configured | ai | Minor | AI-07 |
| #38 | Prompt contains the internal rejection threshold and invented posting terms | ai | Major | AI-10 |
| #39 | Prompts contradict themselves; no criteria; no format for interview questions | ai | Major | AI-11, AI-02 |
| #40 | Same letter scored up to 22 points apart | ai | Major | AI-09 |
| #41 | Instructions embedded in a letter derail the answer format | ai | Major | AI-04 |

AI Assistant totals: 9 defects; Critical 1, Major 7, Minor 1.

## Q5. Root causes and recommendations (AI Assistant)

**1. The prompt mixes data, instructions and business rules in one system message.** #33, #38, #41, #39.
*Cause:* `PromptBuilder` concatenates the student's identity, an internal threshold and the untrusted letter into
the instructions. *Why missed:* the vendor's AI tests use the simulated provider, which never reads the prompt.
*Recommendations:* (P1) send only posting fields and the letter, as `AiRequestContext` already documents (#33);
(P2) remove the internal note and the invented terms (#38); (P2) put the letter in its own user message between
unique markers and state that it is data (#41); (P2) rewrite both prompts with criteria, scale, counts, format
and a consistent example, and ask for `{"questions": [5 strings]}` (#39). Prompt v2 in `tests/ai-eval/prompts.py`
is a worked proposal.

**2. The provider's answer is trusted.** #35, #36. *Cause:* the parser defines the 1–5 limits but never applies
them and accepts any number as a score; the HTTP client has no timeout. *Recommendations:* (P1) validate score
(integer 0–100) and every list (1–5 non-empty strings) and treat any violation as an error (#35); (P1) set a
10-second connect and read timeout (#36); add stub-based tests to the vendor suite.

**3. Small implementation slips with large effects.** #34 (cache key ignores the letter, although a `sha256`
helper exists), #37 (default model name hard-coded), #40 (temperature 1.3 for a scoring task).
*Recommendations:* (P1) key the cache on student, posting and the letter's hash (#34); (P3) label results with
`client.model()` (#37); (P2) lower the temperature to 0–0.3 for scoring and state criteria (#40).

## Use of AI in our own work (Deema)

An AI coding assistant (recorded in `docs/ai-usage-log.md`) was used to read code against the requirements, draft issues, and write test scaffolding.
Every output was checked on the running system before it was kept; three AI errors were caught that way (a wrong
test-case count, reproduction steps that depended on an earlier scenario, and a stub that logged empty requests).
Details and the kept/changed/rejected record are in `docs/ai-usage-log.md`.

# Final report input: Engine API (black-box), extension by Deema

## Q3. Engine test design and execution

- 25 designed cases (TC-ENG-101 to TC-ENG-125, `docs/test-cases.md` section 1.1) on top of Yazle's 3, covering
  all five endpoints: boundary values (GPA, credits, document sizes, transcript days, durations, working hours,
  seats, started weeks), equivalence partitions (skill spelling, nice-to-have list, invalid classes), decision
  tables (ranking keys, standing × prior internships) and a latency test (PERF-02).
- `EngineContractQaTest` runs against the real Engine (no mocks); 12 cases pass, 13 fail as known defects.
- Performance: eligibility and match p95 ≈ 1 ms; ranking 200 candidates p95 ≈ 940–1,090 ms (limit 500 ms);
  500 candidates ≈ 22 s.

## Q4. Engine defects found in this extension

| Issue | Title | Severity | Requirement |
| --- | --- | --- | --- |
| #42 | GPA equal to the minimum refused | Major | APP-04 |
| #43 | Out-of-domain GPA and unknown standing evaluated instead of 400 | Major | REL-02 |
| #44 | HTTP 500 for a text GPA | Major | REL-02 |
| #45 | +30 points when a posting has no nice-to-have skills | Major | APP-04 |
| #46 | Lower GPA ranked first on equal scores | Major | APP-09 |
| #47 | Ranking 200 candidates ≈ 0.94 s p95; 500 candidates 21.8 s | Major | PERF-02 |
| #48 | Interview ending 18:01 accepted | Major | INT-02 |
| #49 | Public holidays required but absent from contract and Settings (specification) | Minor | INT-02 |
| #52 | aboveCut holds seats + 1 ids | Major | APP-09 |
| #53 | Portal ranks against total seats, not seats still free | Major | APP-09 |
| #50 | Case and spaces not ignored in skills (Yazle's ENG-05) | Major | APP-04 |
| #51 | Transcript refused on day 180 (Yazle's ENG-12) | Major | STU-04 |

## Q5. Root causes (Engine)

- **Boundary operators** (#42, #48, #51, #52, and Ronna's #2, #4, #9): strict vs non-strict comparisons at every
  documented boundary. *Recommendation:* a contract test suite with one case per boundary (`EngineContractQaTest`)
  in the vendor's build; P1 for #42 and #51, which refuse eligible students.
- **Formula and ordering slips** (#45, #46, #50): a missing guard for an empty list, a reversed comparator, and no
  normalisation of skill strings. *Recommendation:* P1; property-based tests of the score formula and of each
  ranking key.
- **Input validation incomplete** (#43, #44): some fields are range- and type-checked, others not.
  *Recommendation:* P2; validate every field from the OpenAPI schema (generated validators) before evaluation.
- **Algorithmic complexity** (#47): ranking time grows super-linearly. *Recommendation:* P2; a single sort with a
  composite comparator (O(n log n)) and a latency test in CI.
- **Integration and specification** (#53, #49): the Portal sends total seats; the holiday rule has no home.
  *Recommendation:* send `seatsLeft()`; the coordinator decides where the holiday list lives.
