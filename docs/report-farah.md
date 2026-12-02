# Final report input: Q5 and Lessons Learned

Author: Yazle Sean Ligot (GitHub: `yazninja`). This file holds the two sections assigned to this owner: Q5
(all team defects grouped by root cause, with prioritised developer and process recommendations) and
Lessons Learned. Q1 to Q4 for the modules are in `docs/report-module-a.md` and `docs/report-module-b.md`;
the designed cases are in `docs/test-cases.md`, `docs/test-cases-module-b.md` and `docs/ron-test-cases-module-c.md`.

All 64 defects filed in GitHub Issues are included once, under their primary root cause. Issue numbers
#2 to #65 were filed by the module owners before this summary; #66 to #68 were filed during this pass
(Engine allowance arithmetic and contract completeness). #32 was never used as an issue number.

## Q5. Defects grouped by root cause, and what to do about them

| # | Root cause | Defects | Issues | What it means | Recommendation | Priority |
| --- | --- | --- | --- | --- | --- | --- |
| RC1 | Boundary comparison is strict where the requirement is inclusive (or the reverse), or the boundary is never tested | 10 | #2, #4, #21, #30, #42, #46, #48, #51, #52, #66 | The same mistake in ten places: `isBefore` instead of `!isAfter`, `<` instead of `<=`, `seats` instead of `seats - 1`, a clamped month counted twice. Each one is a single character or a single boundary condition. | For every "at most / at least / by / until / from" in the Requirements, write the exact expected values at N-1, N and N+1 into the design before coding, and keep them as automated cases. Reviewers check the comparison operator against that table, not against intuition. | P1 |
| RC2 | A rule is enforced at one entry point but not at its twin | 7 | #11, #14, #26, #56, #57, #60, #63 | Edit form checks ownership, save does not (#14). Registration checks name uniqueness, rename does not (#26). The login lookup normalises the username, the failure counter does not (#57). Settings refresh one path but keep a static cache (#11). Every duplicate is a place where the two copies drifted. | One choke point per rule: a single service method or entity method called by every path, plus a test that calls both paths. When a screen and a request both exist, test both with the same request body. | P1 |
| RC3 | The wrong rule or the wrong value is selected where components meet | 8 | #3, #9, #15, #22, #45, #50, #53, #59 | The Portal sends the Settings GPA instead of the posting's minimum (#15), total seats instead of seats still free (#53), offset-less timestamps that the Engine reads as UTC (#3); the Engine drops the transport supplement and makes the nice-to-have term 30 even when the list is empty (#9, #45). Each is a mapping decision made twice. | One request mapper per Engine call, built from the posting and the student, never from ambient Settings. A contract test asserts every field of the outgoing request. Derived values (standing, seats free) are recomputed where they are read, not stored and patched. | P1 |
| RC4 | A state change bypasses the state machine or has no invariant guard | 7 | #5, #6, #7, #8, #10, #19, #20 | An ACCEPTED application can be withdrawn (#19), an offer can be issued on SUBMITTED (#5), the last seat has no row lock (#8), accepting an offer does not cascade (#7), a reminder repeats every cycle (#10), a suspended company is not frozen (#20). The state machine exists and is correct; the handlers do not all use it. | All state changes go through `ApplicationStateMachine` and one transactional service method. Add database constraints for the invariants (`seats_taken <= seats`, one active application per student and posting) so a bypass fails loudly. Add an idempotency key or a sent flag to every notification. | P1 |
| RC5 | Access control, output encoding or secret handling missing at a trust boundary | 5 | #13, #61, #62, #64, #65 | One handler without `AccessGuard` exposes another student's application or CV (#61, #62). One `th:utext` renders a company name as HTML (#13). Error pages print the stack trace (#64) and the log holds the AI key (#65). | Enforce authorisation in one place (a guard called by every handler, or Spring method security), encode on output by default, and configure one error page and one log filter. Add a controller sweep test that fails when a handler has no guard. | P1 |
| RC6 | Untrusted AI output is used without validation, and the prompts are not designed | 9 | #33 to #41 | The model's JSON is shown unchecked (#35), PII goes to the provider (#33), there is no timeout (#36), the cache key ignores the letter (#34), the prompt contains the rejection threshold (#38), contradicts itself (#39), and can be overridden by text inside the letter (#41). | Validate the response against a schema, drop out-of-range values, and show a safe fallback. Send no name, number or GPA. Set a hard timeout and a cache key over the letter content. Treat every AI feature as an untrusted external service with a fixed test double. | P2 |
| RC7 | The specification is ambiguous, contradictory or incomplete | 4 | #27, #28, #49, #68 | 48-hour and 72-hour offer windows (#27), "recently passed" with no period (#28), a holiday rule that exists in the Requirements but nowhere in the contract or Settings (#49), and Engine limits that the contract does not publish (#68). | A requirements review before design: list every qualitative word ("recently", "promptly"), every number that appears twice, and every limit that the contract does not state. Resolve each with the client owner and record the answer as an ADR-style note. | P2 |
| RC8 | Wrong query predicate or missing sort/filter | 4 | #16, #17, #18, #25 | PROBATION students get the GOOD limit of 5 (#16), WITHDRAWN applications count as active (#17), a rejected student cannot re-apply (#18), company search ignores the deadline order (#25). | Keep counting and filtering in one repository query per rule, with one test per state. Test the count against a student who has one application of every state. | P2 |
| RC9 | User feedback, formatting or the printed statement is wrong | 5 | #23, #24, #29, #31, #67 | Refusals are generic (#23), the typed letter is lost (#24), destructive actions run without confirmation (#29), the recruiter sees MM/dd/yyyy (#31), and the allowance statement prints a rounded month count that does not multiply to the amount (#67). | One message catalogue keyed by rule, one date formatter, one confirmation component. Test the rendered text, not only the HTTP status: a wrong message is a defect a user sees. | P3 |
| RC10 | Input validation is inconsistent at the API boundary | 3 | #43, #44, #58 | GPA 4.01 and an unknown standing are accepted (#43), a text GPA returns 500 (#44), a password change accepts a password without a digit (#58). | One validation layer per service, with the same rule on create and change; return 400 with the field name for every invalid input, and never a 500 for well-formed JSON. | P2 |
| RC11 | Unbounded work: no paging, no index, no load budget | 2 | #12, #47 | The outbox renders every notification (#12) and ranking 200 candidates takes about 1.1 s against a 500 ms budget (#47). | Page every list by default, add the index the query needs, and keep a latency test in CI with the contract limits (500 candidates). A performance requirement is a functional requirement with a number. | P2 |

**Prioritised recommendations**

1. **P1, developer:** one choke point per rule, one mapper per Engine call, all state changes through the state
   machine plus a database constraint. RC1 to RC5 are 37 of the 64 defects and they share that single idea:
   the rule was written more than once, or the boundary was written from memory.
2. **P1, process:** a boundary table and a request/response field list in the review checklist of every story.
   Both are cheap to produce and directly cover RC1 and RC3.
3. **P2, developer:** treat the AI provider as an untrusted service: schema validation, timeout, no PII, and a
   cache key that contains the input. RC6 is the only group where the product depends on a non-deterministic
   component.
4. **P2, process:** a requirements review before design, with an explicit ambiguity list and a contract each
   endpoint must publish. RC7 shows that three of these were found only because a test could not have an oracle.
5. **P3, developer:** a message catalogue and a date formatter, and render-level tests. The five defects in RC9
   are the ones users report as "the system is broken" even when the server is right.

## Lessons Learned

- **The contract is the oracle, and the expected value must be computed before the request.** For a black box
  there is nothing else to compare against. Writing the expected number first is what separated #45 from #50:
  one score was wrong for two different reasons, and a result-first reading would have merged them.
- **Asymmetry is the best defect heuristic.** Every duplicate of a rule is a defect waiting to happen: form and
  save, create and change, button and endpoint, screen and request. Comparing the siblings found the most
  severe defects in this project (#14, #26, #57).
- **One partition per case.** Cases that combine three rules fail for the first one that breaks and hide the
  rest. Splitting them turned three "match score is wrong" findings into distinct, fixable issues.
- **A boundary is only tested when the value on each side is written down.** "The deadline is inclusive" is a
  sentence; 23:59 on the deadline day and 00:00 the next day are a test.
- **Reproduce from a fresh reset, twice.** One draft report (APP-02) only reproduced after a step from another
  scenario. Running the second time from a clean start caught it and rewrote the steps; a defect report that
  needs leftover state is not reproducible by the developer who has to fix it.
- **A known-defect tag keeps CI honest.** Tests that assert the requirement must fail while the defect is open.
  Excluding them from the default run kept the vendor suite green and made the failure of each tagged test the
  executable evidence for its issue. When one starts passing, the issue is fixed, not the test.
- **Performance and formatting are requirements, not polish.** Ranking 200 candidates at 1.1 s against a
  500 ms budget and a statement that prints `0.93 months x 3000.00 = 2800.00` are both defects a user can
  measure. Put the number in the requirement and the check in CI.
- **File the issue while the evidence is fresh.** Every issue in this set has the request, the response, the
  environment and the date. That is what made a second person able to reproduce them, and it is much cheaper
  than reconstructing the evidence from memory at report time.
- **Test design is where the time goes.** Reading the code and writing the expected values took longer than
  running the tests. That ratio is normal; a run that finds nothing usually means the design was thin.
- **What I would do differently:** start with the sibling comparison across every controller on day one, and
  keep a single boundary table from the Requirements that all three modules share. Both would have found the
  same defects earlier and in one place.
