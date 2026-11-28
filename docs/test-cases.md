# Test design

A spreadsheet `docs/test-cases.xlsx` may replace this file. At least 10 test cases for each of the three primary modules.

**Note:** `REQ-XXX` is a placeholder. Replace it with the real requirement IDs from the D2L *Project-Requirements* document before M3; a case without a requirement ID is not traceable. The contract source used here is `engine/openapi.yaml`.

## Test case matrix

| Test case ID | Requirement | Module | Level | Technique | Preconditions | Steps | Test data | Expected result | Actual result | Status | Automated test | Issue |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| ENG-05 | REQ-XXX (match score / skill matching — confirm ID) | Engine API | API, black-box | Equivalence partitioning + contract check | Engine running on `127.0.0.1:8081`; stateless, no data setup | `POST /api/v1/match` with the JSON at right; inspect `score` and `matchedRequired` | `{"studentSkills":[" Java ","SQL"],"requiredSkills":["java","SQL","Docker","Git"]}`; no `niceToHaveSkills` | 200; `score` = 35 (70 × 2/4); `matchedRequired` contains both `java` and `SQL` (2 entries) | `score` = 48; `matchedRequired` = `["SQL"]` (1 entry) | Failed — candidate defect | `EngineApiTest.eng05MatchNormalisesSkillsWithoutNiceToHaves` | TBD |
| ENG-12 | REQ-XXX (eligibility / transcript validity — confirm ID) | Engine API | API, black-box | Boundary value analysis | Engine running; `asOf` passed explicitly, so repeatable after `--reset` | `POST /api/v1/eligibility` twice, changing only the transcript `issueDate` | `asOf=2026-11-28`; `issueDate=2026-06-02` (day 180), then `2026-06-01` (day 181); valid CV and transcript PDFs | First response `eligible=true`; second `eligible=false` | First response `eligible=false`, reason: `Transcript issued on 2026-06-02 is not valid on 2026-11-28`; second `false` | Failed — candidate defect | `EngineApiTest.eng12TranscriptValidityBoundary` | TBD |
| ENG-21 | REQ-XXX (input validation / error contract — confirm ID) | Engine API | API, black-box | Invalid-input (negative) test | Engine running; stateless | `POST /api/v1/match` with an empty required-skill list; check status and error body | `{"studentSkills":["Java"],"requiredSkills":[]}` | 400 with `error="validation"`, a non-blank `field`, and a `message`; never 500 | 400 with `error="validation"` and a non-blank `field` | Passed | `EngineApiTest.eng21EmptyRequiredSkillsReturnsValidationError` | None |

## Requirement to test traceability matrix

| Requirement | Test cases | Automated tests | Issues found | Covered? |
| --- | --- | --- | --- | --- |
| REQ-XXX — match score / skill matching | ENG-05 | `EngineApiTest.eng05MatchNormalisesSkillsWithoutNiceToHaves` | TBD (score 48 instead of 35; case/space handling) | Yes |
| REQ-XXX — eligibility / transcript validity | ENG-12 | `EngineApiTest.eng12TranscriptValidityBoundary` | TBD (day 180 rejected) | Yes |
| REQ-XXX — input validation / error contract | ENG-21 | `EngineApiTest.eng21EmptyRequiredSkillsReturnsValidationError` | None | Yes |

## Notes on the two failures

Both failing cases were reproduced directly against the Engine with `curl.exe`; see `docs/ai-usage-log.md` for a short record of the AI help used to get oriented and document the tests. Do not change the assertions to make them pass — the assertions encode the contract. Before filing the issues, confirm that the D2L Requirements forbid the observed behaviour; if they do not, reclassify the case as an enhancement.
