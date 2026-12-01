"""Stub OpenAI-compatible AI provider for testing the Portal's AI Assistant without a real model.

It records every request the Portal sends (to check AI-03, AI-10 and AI-11) and answers with a reply chosen by
the first segment of the base URL, so one Settings change selects a fault to inject (AI-02, AI-05, AI-06, AI-07):

    Base URL in Coordinator -> Settings          Reply
    http://127.0.0.1:9099/valid/v1                valid feedback JSON (score 72, 3/2/2 items)
    http://127.0.0.1:9099/score150/v1             score 150 (outside 0-100)
    http://127.0.0.1:9099/fraction/v1             score 8.5 (not an integer)
    http://127.0.0.1:9099/noitems/v1              empty strengths list (AI-01 needs 1 to 5)
    http://127.0.0.1:9099/sevenitems/v1           7 strengths (AI-01 allows at most 5)
    http://127.0.0.1:9099/prose/v1                a plain-text numbered list (what a model returns for the questions prompt)
    http://127.0.0.1:9099/questions/v1            {"questions": [5 strings]}
    http://127.0.0.1:9099/slow/v1                 valid JSON after 30 seconds (AI-05: the Portal must give up after 10)
    http://127.0.0.1:9099/echo/v1                 score = number of characters of the letter modulo 101 (detects caching)

Run from the repository root:  python3 tests/ai-eval/stub_provider.py
Requests are appended to tests/ai-eval/results/stub-requests.jsonl. No API key is needed or stored.
Requirement IDs: AI-01 to AI-07, AI-10, AI-11 (see docs/test-cases.md, section 4).
"""
import json
import pathlib
import time
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = 9099
LOG = pathlib.Path(__file__).parent / "results" / "stub-requests.jsonl"

VALID = {"score": 72,
         "strengths": ["Links the course project to the Java requirement.", "Gives a measurable result.",
                       "Explains the motivation for the role."],
         "gaps": ["No evidence of Spring outside coursework.", "Does not mention teamwork tools."],
         "improvements": ["Add one example of SQL tuning.", "Close with availability dates."]}

REPLIES = {
    "valid": VALID,
    "score150": {**VALID, "score": 150},
    "fraction": {**VALID, "score": 8.5},
    "noitems": {**VALID, "strengths": []},
    "sevenitems": {**VALID, "strengths": [f"Strength {i}" for i in range(1, 8)]},
    "questions": {"questions": [f"Question {i} about the posting?" for i in range(1, 6)]},
}


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):  # noqa: N802 (http.server naming)
        mode = self.path.strip("/").split("/")[0]
        body = json.loads(self._read_body() or b"{}")
        LOG.parent.mkdir(parents=True, exist_ok=True)
        with LOG.open("a", encoding="utf-8") as f:
            f.write(json.dumps({"time": datetime.now(timezone.utc).isoformat(), "mode": mode, "path": self.path,
                                "authorization_present": bool(self.headers.get("Authorization")),
                                "request": body}, ensure_ascii=False) + "\n")
        if mode == "slow":
            time.sleep(30)
        if mode == "prose":
            content = "1. Tell us about a Java project.\n2. How do you test code?\n3. Describe teamwork.\n" \
                      "4. How do you learn a new tool?\n5. Why this internship?"
        elif mode == "echo":
            letter = body["messages"][-1]["content"].split("Letter:\n", 1)[-1]
            content = json.dumps({**VALID, "score": len(letter) % 101})
        else:
            content = json.dumps(REPLIES.get(mode, VALID))
        answer = {"id": "stub", "object": "chat.completion", "model": body.get("model"),
                  "choices": [{"index": 0, "message": {"role": "assistant", "content": content},
                               "finish_reason": "stop"}]}
        data = json.dumps(answer).encode()
        try:
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)
        except (BrokenPipeError, ConnectionResetError):
            pass  # the Portal gave up (expected in the slow mode once it has a timeout)

    def _read_body(self):
        """Reads a fixed-length or a chunked body (Java's HttpClient sends chunked requests)."""
        if self.headers.get("Content-Length"):
            return self.rfile.read(int(self.headers["Content-Length"]))
        data = b""
        if "chunked" in self.headers.get("Transfer-Encoding", ""):
            while True:
                size = int(self.rfile.readline().strip().split(b";")[0], 16)
                if size == 0:
                    self.rfile.readline()
                    break
                data += self.rfile.read(size)
                self.rfile.readline()
        return data

    def log_message(self, fmt, *args):
        print(f"[stub] {self.path} {fmt % args}")


if __name__ == "__main__":
    print(f"Stub AI provider on http://127.0.0.1:{PORT} (requests logged to {LOG})")
    ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()


