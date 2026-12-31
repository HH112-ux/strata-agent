#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${STRATA_APP_URL:-http://localhost:8080}"
response="$(curl -fsS -X POST "${BASE_URL}/api/v1/tasks" \
  -H 'Content-Type: application/json' \
  -d '{"input":"hello strata","model":"stub"}')"

task_id="$(python3 -c 'import json,sys; print(json.load(sys.stdin)["taskId"])' <<<"${response}")"
trace_id="$(python3 -c 'import json,sys; print(json.load(sys.stdin)["traceId"])' <<<"${response}")"

status="queued"
for _ in $(seq 1 30); do
  task="$(curl -fsS "${BASE_URL}/api/v1/tasks/${task_id}")"
  status="$(python3 -c 'import json,sys; print(json.load(sys.stdin)["status"])' <<<"${task}")"
  if [ "${status}" = "completed" ]; then
    break
  fi
  if [ "${status}" = "failed" ]; then
    echo "task failed: ${task}" >&2
    exit 1
  fi
  sleep 1
done

if [ "${status}" != "completed" ]; then
  echo "task did not complete: ${task}" >&2
  exit 1
fi

python3 -c 'import json,sys; data=json.load(sys.stdin); assert "hello strata" in data["output"]' <<<"${task}"
trace="$(curl -fsS "${BASE_URL}/api/v1/tasks/${task_id}/trace")"
python3 -c 'import json,sys; data=json.load(sys.stdin); assert data["traceId"] == sys.argv[1]; assert data["spans"]' "${trace_id}" <<<"${trace}"

echo "smoke passed: taskId=${task_id} traceId=${trace_id}"
