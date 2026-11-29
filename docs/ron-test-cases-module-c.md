# Module C Test Cases — Interviews, Offers, Notifications, Admin & Non-Functional

- **Owner:** Ronna (`track-ronna-interviews-offers`)
- **Primary Module Scope:** Interviews (`INT-01..05`), Offers & Allowance (`OFF-01..07`), Notifications (`NOT-01..05`), Administration (`ADM-01..05`), plus Performance & Usability (`PERF-01`, `PERF-03`, `PERF-05`, `USA-02`, `USA-04`, `USA-05`)
- **Precondition:** Fresh start via `.\start.cmd --reset` (`./start.sh --reset`) with Portal on `:8080` and Engine on `:8081`.

## 1. Test Cases

| Test Case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test Data | Expected Result | Actual Result | Status | Automated Test | Issue |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **TC-INT-001** | `INT-01` | Interviews | System / Integration | BVA | Logged in as `recruiter.qtech`; application in `SHORTLISTED` state on next Sunday. | 1. Open shortlisted application.<br>2. Schedule interview with durations `14`, `15`, `120`, and `121` minutes between `09:00` and `11:30`. | Durations: `14m`, `15m`, `120m`, `121m` | `14m` and `121m` refused; `15m` and `120m` accepted and move state to `INTERVIEW`. | `120m` slot refused by Engine upper bound. | Fail | `test_engine_api.py` (`TC-ENG-052`) | TBD |
| **TC-INT-002** | `INT-02`, `INT-05` | Interviews | Integration | BVA / Timezone | Logged in as `recruiter.qtech`; application in `SHORTLISTED` state. | 1. Try scheduling Friday `10:00–11:00`.<br>2. Try Sunday `07:59–08:30`.<br>3. Schedule Monday `16:00–17:00`.<br>4. Try Monday `17:30–18:01`. | Mon `16:00–17:00`, Mon `17:30–18:01`, Fri `10:00–11:00` | Fri, `07:59`, and `18:01` refused; Mon `16:00–17:00` accepted. | Mon `16:00–17:00` refused due to offset-less timestamp read as UTC. | Fail | `InterviewServiceQaTest` | TBD |
| **TC-INT-003** | `INT-03` | Interviews | Integration | BVA (Overlap vs Adjacent) | `recruiter.qtech` has an interview on Monday `10:00–11:00`. | 1. Schedule overlapping interview Monday `10:30–11:30`.<br>2. Schedule back-to-back interview Monday `11:00–11:30`. | Existing `10:00–11:00`; `10:30–11:30`; `11:00–11:30` | `10:30–11:30` refused; `11:00–11:30` accepted. | Back-to-back `11:00–11:30` refused as conflict. | Fail | `test_engine_api.py` (`TC-ENG-061/062`) | TBD |
| **TC-INT-004** | `INT-04`, `USA-05` | Interviews | System | State Transition | Application is in `INTERVIEW` state. | 1. As `student.amal`, request reschedule once, then a second time.<br>2. As `recruiter.qtech`, cancel interview and check confirmation prompt. | Active `INTERVIEW` application | First reschedule succeeds; second refused; cancel asks confirmation and returns state to `SHORTLISTED`. | Pending verification on running app | Pending | — | — |
| **TC-OFF-001** | `OFF-01`, `APP-06` | Offers | System / White-Box | State Transition | Logged in as `recruiter.qtech`; application is in `SUBMITTED` state. | 1. Issue offer on `SUBMITTED` application via UI or `POST /applications/{id}/offer`. | `SUBMITTED` application ID + offer details | Refused (`APP-06` / `OFF-01` requires `INTERVIEW`). | Offer set to `OFFERED` without state check. | Fail | `OfferServiceQaTest` | TBD |
| **TC-OFF-002** | `OFF-02` | Offers | Unit / White-Box | BVA / Time Window | Settings response hours = `72`. | 1. Issue offer at `15:00` today.<br>2. Check response deadline.<br>3. Try accepting after deadline before scheduler runs. | Issued at `15:00`, `72h` window | Deadline is `issueTime + 72h`; accepting after deadline is refused. | Deadline truncated to `+3d 00:00` (`57h`) and `accept` lacks `respondBy` check. | Fail | `OfferServiceQaTest` | TBD |
| **TC-OFF-003** | `OFF-03`, `NOT-01` | Offers | System | Decision Table | Posting has `1` seat; `student.amal` has an `OFFERED` app + 1 other active app; `student.omar` has an active app on same posting. | 1. As `student.amal`, accept the offer.<br>2. Check `amal`'s other active app, posting status/seats, `omar`'s app, and Outbox. | `1` seat; `amal` + `omar` active | Posting becomes `FILLED`; `amal`'s other active app becomes `WITHDRAWN`; `omar`'s app becomes `REJECTED` with Outbox notification. | Cascading withdraw/reject/notify missing in `accept`. | Fail | `OfferServiceQaTest` | TBD |
| **TC-OFF-004** | `OFF-04` | Offers | Integration | Concurrency | Posting has `1` seat left; `student.amal` and `student.omar` both have `OFFERED` apps on it. | 1. Send two concurrent offer-acceptance requests at the same time. | `1` seat; 2 simultaneous accepts | At most 1 succeeds; seats never `< 0`; other is refused with explanation. | `findByIdForUpdate` not used in `OfferService.accept`. | Fail | — | TBD |
| **TC-OFF-005** | `OFF-05`, `USA-04` | Offers & Allowance | Black-Box API & UI | EP & BVA | Engine running on `:8081`; `transportSupplement=300`, `monthlyCap=5000`, `penaltyRate=0.05`, `penaltyCap=0.20`. | 1. Call `POST /allowance` with `monthlyAllowance=4800`, `weeklyHours=29` vs `30`, `60` days (`2` months), `lateDays=0`.<br>2. Check `QAR` formatting (`USA-04`). | `4800`, `30h`, `60d`, `0` late days | `+300` transport at `30h`, capped at `5000/mo` -> `QAR 10,000.00`. | Transport omitted and cap not applied in Engine. | Fail | `test_engine_api.py` (`TC-ENG-073/075/076`) | TBD |
| **TC-OFF-006** | `OFF-05`, `OFF-06`, `OFF-07` | Offers & Allowance | System / Integration | BVA | Offer is `ACCEPTED` with start date = today. | 1. Check statement before agreement date (`0%` penalty).<br>2. As `coordinator`, set agreement received dates at `+0d`, `+1d`, `+22d`, `+35d`.<br>3. Check statement (`OFF-06`). | Late days: `0`, `1`, `22`, `35` | No penalty until date set; `+1d` = `5%`; `+22d` = `20%`; `+35d` = `20%` cap; visible to Student & Coordinator. | Pending verification on running app | Pending | — | — |
| **TC-NOT-001** | `NOT-01`, `NOT-02`, `NOT-03` | Notifications | System | Role Access & Content | Clean `--reset`; submit & shortlist an application for `student.amal`. | 1. Check Outbox as `student.amal`, `student.omar`, and `coordinator`.<br>2. Check posting/company names and absence of secrets. | Submission & shortlist events | `amal` sees own notifications; `omar` does not; `coordinator` sees all; posting & company named; no secrets. | Pending verification on running app | Pending | — | — |
| **TC-NOT-002** | `NOT-04` | Notifications | White-Box / System | State / Scheduler | Pending offer within `24h` of response deadline. | 1. Run/trigger `MaintenanceScheduler` reminder logic twice.<br>2. Check Outbox entries. | Offer `< 24h` to deadline | Only one reminder recorded per offer window. | Reminder flag not persisted; repeats every cycle. | Fail | `OfferServiceQaTest` | TBD |
| **TC-NOT-003** | `NOT-05` | Notifications | Integration | Fault Injection | Logged in as `coordinator`. | 1. Set SMTP host in Settings to `127.0.0.1:9999`.<br>2. As `recruiter.qtech`, shortlist an application. | Unreachable SMTP `127.0.0.1:9999` | Shortlist succeeds without blocking; failure logged. | Pending verification on running app | Pending | — | — |
| **TC-ADM-001** | `ADM-01`, `ADM-03`, `MAINT-02` | Admin & Settings | System / White-Box | Dynamic Config & Audit | Logged in as `coordinator`. | 1. Change `GOOD` active app limit from `5` to `1` in Settings without restart.<br>2. Check Audit Log.<br>3. Try applying as `student.amal`. | `GOOD` limit `5` -> `1` | Audit log records old/new values; limit `1` applies immediately without restart. | `SettingsService` static fields keep old limit until restart. | Fail | `SettingsServiceQaTest` | TBD |
| **TC-ADM-002** | `ADM-02` | Admin Reports | System | Functional & CSV | Logged in as `coordinator` with seeded data. | 1. Open all 4 Coordinator reports.<br>2. Export each to CSV and check header rows. | Seeded data | All 4 reports display values and export CSVs with header rows. | Pending verification on running app | Pending | — | — |
| **TC-ADM-003** | `ADM-04` | Admin Dashboard | System | Boundary / Overdue | Logged in as `coordinator` with an overdue unanswered offer. | 1. Open Coordinator Dashboard and verify open postings, active apps, pending offers, and overdue offers. | Seeded + overdue offer | Accurate counts shown for all four metrics. | Pending verification on running app | Pending | — | — |
| **TC-ADM-004** | `ADM-05`, `PERF-01`, `PERF-05` | Admin & Perf | Non-Functional | Load & Pagination | Logged in as `coordinator`. | 1. Generate `1,000` synthetic applications via `Tools -> Generate test data`.<br>2. Check `"Generated ..."` users cannot log in.<br>3. Check pagination (`20/page`) and response time (`<= 2s` p95). | `1,000` generated applications | Generated users cannot log in; lists are paginated (`<= 2s` p95). | Unbounded loading in Outbox/Coordinator/Dashboard (`PERF-05`). | Fail | — | TBD |
| **TC-USA-001** | `USA-02`, `USA-05` | Usability | Non-Functional | UI / Confirmation | Logged in as `recruiter.qtech` and `student.amal`. | 1. Check dates (`dd/MM/yyyy`) and times (`HH:mm`).<br>2. Trigger irreversible actions (`withdraw`, `reject`, `decline`, `suspend`). | Dates, times, irreversible actions | Dates `dd/MM/yyyy`, times `HH:mm`, confirmation prompt before irreversible actions. | Pending verification on running app | Pending | — | — |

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