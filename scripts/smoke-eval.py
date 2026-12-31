#!/usr/bin/env python3
import json
import os
import time
import urllib.request

base_url = os.getenv("STRATA_APP_URL", "http://localhost:8080")
failures = []

with open("evals/smoke.jsonl", encoding="utf-8") as handle:
    cases = [json.loads(line) for line in handle if line.strip()]

for case in cases:
    payload = json.dumps({"input": case["input"], "model": "stub"}).encode()
    request = urllib.request.Request(
        f"{base_url}/api/v1/tasks",
        data=payload,
        headers={"Content-Type": "application/json"},
    )
    with urllib.request.urlopen(request, timeout=5) as response:
        submitted = json.load(response)
    task_id = submitted["taskId"]
    task = submitted
    for _ in range(30):
        with urllib.request.urlopen(f"{base_url}/api/v1/tasks/{task_id}", timeout=5) as response:
            task = json.load(response)
        if task["status"] in {"completed", "failed", "pending_human"}:
            break
        time.sleep(1)
    output = task.get("output") or ""
    passed = task["status"] == "completed" and all(
        expected in output for expected in case["expected_contains"]
    )
    print(f"{case['id']}: {'PASS' if passed else 'FAIL'} status={task['status']}")
    if not passed:
        failures.append(case["id"])

raise SystemExit(1 if failures else 0)
