#!/bin/sh
# Checks a running app that was started with the dev profile: logs in, places an order and pays it.
set -eu
BASE_URL="${1:-http://localhost:8080}"

curl -fsS -o /dev/null --retry 30 --retry-delay 2 --retry-all-errors "$BASE_URL/actuator/health/readiness"

token=$(curl -fsS "$BASE_URL/api/auth/login" -H 'Content-Type: application/json' \
  -d '{"email":"customer@test.com","password":"123456"}' | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')

order=$(curl -fsS "$BASE_URL/api/orders" -H "Authorization: Bearer $token" -H 'Content-Type: application/json' \
  -d '{"items":[{"productId":1,"quantity":1},{"productId":2,"quantity":2}]}')
echo "$order"
echo "$order" | grep -q '"status":"NEW"'

# The mock provider sends a signed webhook back to the app
id=$(echo "$order" | sed 's/^{"id":\([0-9]*\).*/\1/')
reference=$(echo "$order" | sed 's/.*"reference":"\([^"]*\)".*/\1/')
curl -fsS -X POST "$BASE_URL/api/dev/payments/$reference" -H "Authorization: Bearer $token" | grep '"webhookStatus":204'
curl -fsS "$BASE_URL/api/orders/$id" -H "Authorization: Bearer $token" | grep -q '"status":"PAID"'
echo "Smoke test passed"
