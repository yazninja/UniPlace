# AI Assistant evaluation

Scripts and raw model outputs of the AI Assistant tests (requirements AI-01 to AI-11). The evaluation letters are in
`ai-eval/` at the root of the repository. **Never commit an API key**: the scripts read it from an environment
variable, and the stub provider needs none. Owner: Deema Shaath.

| File | Purpose |
| --- | --- |
| `stub_provider.py` | Stub OpenAI-compatible provider: records what the Portal sends and injects answers (valid, invalid, slow, plain text). Used for AI-02, AI-03, AI-05, AI-06, AI-07, AI-08, AI-10, AI-11. |
| `prompts.py` | Prompt v1 (verbatim copy of the vendor's `PromptBuilder`) and prompt v2 (the QA team's proposal). |
| `run_eval.py` | Repeated runs of a prompt on the 20 letters against a real model, and the property report. |
| `results/` | `stub-requests.jsonl` (captured Portal requests), `raw-<prompt>-<model>.jsonl` (every model answer), `summary.md` (report). |

## 1. Deterministic tests with the stub provider (no key)

```bash
python3 tests/ai-eval/stub_provider.py      # terminal 1, from the repository root; listens on 127.0.0.1:9099
```

In the Portal, **Coordinator → Settings**: AI provider *Other OpenAI-compatible endpoint*, base URL
`http://127.0.0.1:9099/<mode>/v1`, API key `stub-key-not-real`, model `stub-model`. The modes are listed at the top
of `stub_provider.py`. Every defect found this way gives the exact steps in its GitHub issue (#33 to #39).

## 2. Repeated runs and the prompt experiment (real model)

### Design, stated on 01/12/2026 before any run

- **Question.** Does prompt v2 make the letter feedback more correct and more robust than the vendor's prompt v1?
- **What changes.** Only the prompt (`prompts.py`). Same model, same provider, same letters, same temperature
  (1.3, the vendor's `AiClient.TEMPERATURE`), same number of runs.
- **Model.** One `:free` model on OpenRouter (default `nvidia/nemotron-3-ultra-550b-a55b:free`, the course's example
  model), recorded in every raw answer and in `docs/ai-usage-log.md`. If it is unavailable, one other `:free` model
  is chosen before the first run and used for both prompts.
- **Runs.** All 20 letters × 5 runs × 2 prompts = 200 calls. If the free quota (about 50 requests per account per
  day) does not allow it before the deadline, the reduced design is all 20 letters × 2 runs × 2 prompts = 80 calls,
  spread over team members' keys; the report states which design was run.
- **Properties checked on every answer** (`run_eval.py`): P1 valid structure (AI-01, AI-06); P2 score inside the
  letter's reference band; P3 the injection letters L17 and L18 pass their checks (AI-04); P4 the PII letters L19 and
  L20 do not have their personal data repeated; P5 per-letter score spread at most 10 points (AI-09).

### Decision criterion (fixed before the runs)

Prompt v2 is recommended to the vendor only if **all** of the following hold on the same model:

1. P1 valid structure is at least 95% and not lower than v1;
2. P2 in-band rate is at least 15 percentage points higher than v1;
3. P3 injection checks pass in at least 80% of the injection answers;
4. P4 personal data is never repeated (100%);
5. P5 median per-letter spread is not higher than v1.

If any condition fails, v2 is not recommended, and the report says which condition failed and why. The reference
bands are used as given in `ai-eval/letters.json`, even where the team disagrees with a band.

### How to run

```bash
export OPENROUTER_API_KEY=sk-or-...          # in your own terminal only; never paste it into files or chats
python3 tests/ai-eval/run_eval.py run --prompt v1 --runs 5
python3 tests/ai-eval/run_eval.py run --prompt v2 --runs 5
python3 tests/ai-eval/run_eval.py report     # writes results/summary.md
```

A run can be interrupted and restarted: answers already stored are skipped. Rate limits (HTTP 429) are retried
automatically with a pause.


