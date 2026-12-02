# Final report input: Module A (Users and Students)

Author: Erin Chavez. Text for the final report (`docs/final-report.pdf`), organised by the questions of the
Submission Template. Issue numbers refer to GitHub Issues (`#56` to `#65` are replaced by the real
numbers once the issues are filed); every defect was reproduced on a fresh `./start.sh --reset` with a control case.

## Q1. How we understood Module A

- **Flow.** A user logs in with a username and password. The username is lower-cased and looked up
  (`PortalUserDetailsService`); five failed logins set `lockedUntil` (`LoginAttemptService`); the session lasts 30
  minutes. A Coordinator creates users and students (`UserService.create`, `StudentService.create`) and edits the
  academic record (`StudentService.updateAcademicRecord`); a student edits their own name, e-mail and skills and
  uploads a CV and a transcript (`DocumentService`). Ownership is checked by `AccessGuard`, called by each
  controller handler.
- **Where each rule lives.** Password rule: `UserService.checkPassword`. Lock-out: `SecurityConfig` (failure
  handler) and `LoginAttemptService`. Logout: Spring's `/logout` and the page's own `/account/logout`
  (`AccountController`). Standing: `Standing.fromGpa`. Documents used by the eligibility check: the cache in
  `DocumentService.forEligibility`. Errors: `application.properties` and `error.html`.
- **What reverse engineering showed.** The same rule is often written twice, in two places, and only one of them is
  complete: create against change of a password, the constructor against the update of a student, the Log out
  button against Spring's own logout, one handler that calls `AccessGuard` against its neighbour that does not.
  These pairs became the main test targets (the *sibling comparison*).

## Q3. Module A test design and execution

- 22 designed test cases (`docs/test-cases.md`, section 5): 16 functional and 6 non-functional; 20 automated
  white-box tests (`ModuleAQaTest` at service level, `ModuleAWebQaTest` through MockMvc) and 2 system-level
  black-box checks. Every defect was also reproduced black-box on the running system. Techniques: BVA, EP, state
  transition testing, access-control (IDOR) testing, configuration and log review.
- The default run (`./mvnw test -Dtest='ModuleA*'`) passes 9 tests; the 11 `known-defect` tests fail by design and
  run with `./mvnw test -Dqa.defects -Dtest='ModuleA*' -Dmaven.test.failure.ignore=true` (`tests/README.md`). The
  whole suite has 238 tests; the only failures are the two known Engine ones (#50, #51).
- Results by area: passwords and lock-out 4 cases (2 fail), sessions and access control 7 cases (4 fail), student
  record, standing and documents 7 cases (2 fail), security checks 4 cases (3 fail).

## Q4. Module A defects

| Issue | Title | Category | Severity | Requirement |
| --- | --- | --- | --- | --- |
| #56 | Log out does not end the server session | security | Critical | USR-04 |
| #57 | Failed logins typed in another letter case are not counted, so the account is never locked | security | Major | USR-03 |
| #58 | Changing a password does not require a digit | functional | Major | USR-02 |
| #59 | Academic standing is not recomputed when a Coordinator updates the GPA | functional | Major | STU-03 |
| #60 | A document uploaded after a refused application is ignored by the eligibility check | functional | Critical | STU-04, APP-04 |
| #61 | Any recruiter can download any student's CV or transcript | security | Critical | USR-05 |
| #62 | Any logged-in user can open any application page | security | Critical | USR-05 |
| #63 | The Settings form is not protected against CSRF | security | Major | SEC-02 |
| #64 | Error pages show the exception class and a full stack trace | security | Major | SEC-03 |
| #65 | API keys and the SMTP password are written to the log in clear text | security | Major | SEC-04 |

Module A totals: 10 defects; Critical 4, Major 6. By category: security 7, functional 3. Critical defects:
#56, #60, #61, #62. None was closed as duplicate or invalid.

## Q5. Root causes and recommendations (Module A)

**1. A rule written twice and complete in only one of the copies.** #58 (`create` checks the digit,
`changePassword` does not), #59 (the constructor sets the standing, `updateAcademicRecord` does not), #56
(Spring's `/logout` invalidates the session, the page's `/account/logout` does not), #57 (login lower-cases
the username, the failure handler does not), #63 (every form has the CSRF token except the Settings form).
*Cause:* each entry point re-implements the rule instead of calling one shared method.
*Why the vendor's tests missed it:* they test each rule through one entry point with typical values (for example the
lock-out test calls `failed("omar")` with the exact stored name; the password tests call `checkPassword` and never
`changePassword`).
*Recommendations:* (P1) delete `/account/logout` and post the button to Spring's `/logout` (#56); (P1) normalise
the username once, in `LoginAttemptService.failed` (#57); (P2) call `checkPassword` from `changePassword`
(#58); (P1) set `standing = Standing.fromGpa(gpa)` inside `updateAcademicRecord` (#59); (P2) remove the
CSRF exception for `/coordinator/settings/**` (#63); add a test per entry point of each rule.

**2. Access control applied by hand in each handler.** #62 (`ApplicationController.view` never calls
`AccessGuard`), #61 (the download handler lets every RECRUITER in). *Cause:* ownership is checked, or forgotten, in
every controller method; one handler uses a role-wide shortcut. *Why missed:* the vendor's security tests check
role-level pages (students against `/coordinator/settings`), not ownership of a record.
*Recommendations:* (P1) call `guard.assertCanView(user, application)` in `view` (#62); (P1) allow a recruiter to
download a document only when the student has an application to a posting of the recruiter's company (#61);
(P2) move the ownership check into the service methods so no handler can omit it, and add one IDOR test for every
handler that takes an id.

**3. State kept in a cache that nothing refreshes.** #60 (the per-student document list used by the
eligibility check is stored once and not updated by `upload`, although its comment promises it is).
*Cause:* a performance cache added without an invalidation rule. *Why missed:* the vendor's document tests check
the upload, and the application tests use documents saved directly, so the two are never combined.
*Recommendations:* (P1) clear the student's entry in `upload`, or remove the cache and read the documents each time
(#60); add a test that uploads after a refused application.

**4. Unsafe defaults left in configuration and logging.** #64 (`server.error.include-stacktrace=always`),
#65 (the changed value of every setting is logged, secrets included, although the audit call masks them).
*Cause:* development settings shipped as production settings. *Recommendations:* (P2) `never` for the three
`server.error.include-*` properties and a generic error page (#64); (P2) log the key only, or the masked value
used for the audit log (#65); add a configuration test that fails on the unsafe values (`ModuleAQaTest`
already does for the error properties).

## Use of AI in our own work (Erin)

An AI coding assistant (recorded in `docs/ai-usage-log.md`) was used to read the code against the requirements, to
draft the tests, the test cases and the issues. Every candidate defect was reproduced on the running system with a
control case before it was kept, and the case counts were recounted with a script. Two of the ten defects (the
application page without a guard and the secret in the log) were found by probing further after the first list, not
by the first pass. Details, including what was rejected, are in `docs/ai-usage-log.md`.
