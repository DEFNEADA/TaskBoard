#!/bin/sh
# Sends sample requests to the Task Board so the Grafana panels have data.
# Usage: docker compose run --rm traffic [seconds]
set -eu

BASE_URL="${BASE_URL:-http://localhost:8080}"
DURATION_SECONDS="${1:-120}"
STARTUP_ATTEMPTS=60

# Prints only the HTTP status code
request() {
  curl -s -o /dev/null -w '%{http_code} ' -H 'Content-Type: application/json' "$@"
}

attempt=0
until curl -sf -o /dev/null "$BASE_URL/health"; do
  attempt=$((attempt + 1))
  if [ "$attempt" -ge "$STARTUP_ATTEMPTS" ]; then
    echo "The app is not reachable at $BASE_URL" >&2
    exit 1
  fi
  sleep 1
done

echo "Sending requests to $BASE_URL for $DURATION_SECONDS seconds..."
end=$(($(date +%s) + DURATION_SECONDS))
round=0

while [ "$(date +%s)" -lt "$end" ]; do
  round=$((round + 1))

  # Successful requests: create a task, move it across the board, delete it
  id=$(curl -sf -X POST "$BASE_URL/api/tasks" -H 'Content-Type: application/json' \
    -d "{\"title\": \"Sample task $round\", \"priority\": \"HIGH\"}" |
    sed 's/.*"id":\([0-9]*\).*/\1/')
  request "$BASE_URL/api/tasks"
  request -X PATCH "$BASE_URL/api/tasks/$id/status" -d '{"status": "IN_PROGRESS"}'
  request "$BASE_URL/api/tasks?status=IN_PROGRESS"
  request -X PATCH "$BASE_URL/api/tasks/$id/status" -d '{"status": "DONE"}'
  request -X DELETE "$BASE_URL/api/tasks/$id"

  # Failing requests now and then: unknown task (404) and blank title (400)
  if [ $((round % 3)) -eq 0 ]; then
    request -X DELETE "$BASE_URL/api/tasks/999999999"
    request -X POST "$BASE_URL/api/tasks" -d '{"title": ""}'
  fi

  echo
  sleep 1
done

echo "Done: $round rounds. Open Grafana at http://localhost:3000"
