#!/bin/sh
# Checks a running app that was started with the dev profile: logs in and places an order.
set -eu
BASE_URL="${1:-http://localhost:8080}"

curl -fsS -o /dev/null --retry 30 --retry-delay 2 --retry-all-errors "$BASE_URL/actuator/health/readiness"

token=$(curl -fsS "$BASE_URL/api/auth/login" -H 'Content-Type: application/json' \
  -d '{"email":"customer@test.com","password":"123456"}' | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')

order=$(curl -fsS "$BASE_URL/api/orders" -H "Authorization: Bearer $token" -H 'Content-Type: application/json' \
  -d '{"items":[{"productId":1,"quantity":1},{"productId":2,"quantity":2}]}')
echo "$order"
echo "$order" | grep -q '"status":"NEW"'
echo "Smoke test passed"
