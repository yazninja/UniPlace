"""PERF-02 latency check of the Engine (black-box): TC-ENG-125 in docs/test-cases.md.

Start the Engine (java -jar engine/uniplace-engine.jar or ./start.sh), then from the repository root:

    python3 tests/api/engine_perf.py            # 20 requests per case; writes tests/api/results/perf-<time>.md

PERF-02: eligibility and match at most 200 ms, ranking of 200 candidates at most 500 ms, at the 95th percentile.
Ranking 500 candidates (the contract's maximum) is measured once for information.
"""
import json
import pathlib
import statistics
import time
import urllib.request
from datetime import datetime, timezone

BASE = "http://127.0.0.1:8081/api/v1"
RUNS = 20


def post(path, body, timeout=120):
    req = urllib.request.Request(BASE + path, data=json.dumps(body).encode(), method="POST",
                                 headers={"Content-Type": "application/json"})
    start = time.perf_counter()
    with urllib.request.urlopen(req, timeout=timeout) as r:
        r.read()
        status = r.status
    return status, (time.perf_counter() - start) * 1000


def candidates(n):
    return [{"applicationId": i, "score": i % 101, "gpa": round(2 + (i % 200) / 100, 2),
             "submittedAt": "2026-11-01T10:00:00+03:00"} for i in range(1, n + 1)]


CASES = [
    ("eligibility", "/eligibility", {"gpa": 3, "creditsCompleted": 60, "standing": "GOOD", "priorInternships": 0,
                                     "minGpa": 2, "minCredits": 45, "asOf": "2026-11-28",
                                     "documents": [{"type": "CV", "sizeBytes": 1000, "mimeType": "application/pdf"},
                                                   {"type": "TRANSCRIPT", "sizeBytes": 1000, "mimeType": "application/pdf",
                                                    "issueDate": "2026-11-01"}]}, 200),
    ("match", "/match", {"studentSkills": ["Java", "SQL"], "requiredSkills": ["Java", "SQL", "Git"],
                         "niceToHaveSkills": ["Docker"]}, 200),
    ("rank, 200 candidates", "/rank", {"seats": 5, "candidates": candidates(200)}, 500),
]

if __name__ == "__main__":
    lines = [f"# Engine latency (PERF-02), {datetime.now(timezone.utc):%d/%m/%Y %H:%M} UTC", "",
             f"{RUNS} requests per case after one warm-up request, sequential, Engine alone on the machine.", "",
             "| Case | p50 (ms) | p95 (ms) | max (ms) | Limit p95 (ms) | Result |", "| --- | --- | --- | --- | --- | --- |"]
    for name, path, body, limit in CASES:
        post(path, body)
        times = sorted(post(path, body)[1] for _ in range(RUNS))
        p95 = times[int(0.95 * RUNS) - 1]
        lines.append(f"| {name} | {statistics.median(times):.0f} | {p95:.0f} | {times[-1]:.0f} | {limit} | "
                     f"{'Pass' if p95 <= limit else 'Fail'} |")
        print(lines[-1])
    status, ms = post("/rank", {"seats": 5, "candidates": candidates(500)}, timeout=300)
    lines += ["", f"Ranking 500 candidates (contract maximum), one request: HTTP {status} in {ms:.0f} ms."]
    print(lines[-1])
    out = pathlib.Path(__file__).parent / "results" / f"perf-{datetime.now():%Y%m%d-%H%M}.md"
    out.parent.mkdir(exist_ok=True)
    out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("Written", out)
