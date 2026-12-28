#!/usr/bin/env bash
# End-to-end smoke test for a running flight-manager API.
#
# Required environment variables:
#   BASE_URL        Base URL of the API, e.g. https://flight-manager-api.onrender.com
#   ADMIN_EMAIL     Bootstrap admin email (ADMIN_EMAIL on the server)
#   ADMIN_PASSWORD  Bootstrap admin password (ADMIN_PASSWORD on the server)
# Optional:
#   HEALTH_TIMEOUT  Seconds to wait for /actuator/health (cold starts), default 300
#   REQUEST_TIMEOUT Seconds per HTTP request, default 30
#
# Creates live data (users, crew, schedule, passenger, booking) and exits
# non-zero on the first failure. Requires curl and python3 or python.

set -euo pipefail

die() {
  printf 'FAIL: %s\n' "$*" >&2
  exit 1
}

ok() {
  printf 'OK: %s\n' "$*"
}

require_env() {
  local name="$1"
  if [ -z "${!name:-}" ]; then
    die "$name is required"
  fi
}

require_env BASE_URL
require_env ADMIN_EMAIL
require_env ADMIN_PASSWORD

BASE_URL="${BASE_URL%/}"
HEALTH_TIMEOUT="${HEALTH_TIMEOUT:-300}"
REQUEST_TIMEOUT="${REQUEST_TIMEOUT:-30}"

command -v curl >/dev/null 2>&1 || die "curl is required"

PYTHON=""
for candidate in python3 python; do
  if command -v "$candidate" >/dev/null 2>&1 \
    && "$candidate" -c 'import json, decimal, datetime, re' >/dev/null 2>&1; then
    PYTHON="$candidate"
    break
  fi
done
[ -n "$PYTHON" ] || die "python3 or python is required"

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

# Read a JSON file and run a tiny Python snippet against it.
# The snippet sees: d (parsed JSON), a (extra CLI args), Decimal, json,
# datetime, re, MANILA (UTC+8), UTC.
json_get() {
  local file="$1" code="$2"
  shift 2
  SMOKE_JSON_FILE="$file" SMOKE_JSON_CODE="$code" "$PYTHON" - "$@" <<'PY'
import datetime
import json
import os
import re
import sys
from decimal import Decimal

try:
    with open(os.environ["SMOKE_JSON_FILE"], encoding="utf-8") as f:
        d = json.load(f, parse_float=Decimal)
    a = sys.argv[1:]
    MANILA = datetime.timezone(datetime.timedelta(hours=8))
    UTC = datetime.timezone.utc
    exec(os.environ["SMOKE_JSON_CODE"], {
        "d": d,
        "a": a,
        "Decimal": Decimal,
        "json": json,
        "datetime": datetime,
        "re": re,
        "MANILA": MANILA,
        "UTC": UTC,
    })
except AssertionError as e:
    print(f"JSON check failed: {e}", file=sys.stderr)
    raise SystemExit(1)
except SystemExit:
    raise
except Exception as e:
    print(f"JSON error: {e}", file=sys.stderr)
    raise SystemExit(1)
PY
}

json_check() {
  json_get "$1" "$2" "${@:3}" >/dev/null
}

HTTP_STATUS=""
RESPONSE_FILE=""

request() {
  local method="$1" path="$2" token="${3:-}" body="${4:-}"
  local out="$TMP_DIR/response.json" hdr="$TMP_DIR/headers.txt"
  local args=(-sS --max-time "$REQUEST_TIMEOUT" -o "$out" -D "$hdr"
    -w "%{http_code}" -X "$method" "$BASE_URL$path")
  if [ -n "$token" ]; then
    args+=(-H "Authorization: Bearer $token")
  fi
  if [ -n "$body" ]; then
    args+=(-H "Content-Type: application/json" --data-binary "$body")
  fi
  if ! HTTP_STATUS=$(curl "${args[@]}"); then
    die "$method $path: request failed (network error or timeout)"
  fi
  RESPONSE_FILE="$out"
}

expect_status() {
  local expected="$1" label="$2"
  if [ "$HTTP_STATUS" != "$expected" ]; then
    printf 'FAIL: %s: expected HTTP %s, got %s\n' "$label" "$expected" "$HTTP_STATUS" >&2
    printf '  body: %s\n' "$(cat "$RESPONSE_FILE")" >&2
    exit 1
  fi
  ok "$label"
}

expect_error() {
  local expected="$1" code="$2" label="$3"
  if [ "$HTTP_STATUS" != "$expected" ]; then
    printf 'FAIL: %s: expected HTTP %s, got %s\n' "$label" "$expected" "$HTTP_STATUS" >&2
    printf '  body: %s\n' "$(cat "$RESPONSE_FILE")" >&2
    exit 1
  fi
  local actual
  actual=$(json_get "$RESPONSE_FILE" 'print(d.get("error", ""))') \
    || die "$label: response is not the expected JSON error body"
  if [ "$actual" != "$code" ]; then
    printf 'FAIL: %s: expected error %s, got %s\n' "$label" "$code" "$actual" >&2
    printf '  body: %s\n' "$(cat "$RESPONSE_FILE")" >&2
    exit 1
  fi
  ok "$label"
}

login_body() {
  "$PYTHON" -c 'import json, sys; print(json.dumps({"email": sys.argv[1], "password": sys.argv[2]}))' "$1" "$2"
}

wait_for_health() {
  local deadline=$((SECONDS + HEALTH_TIMEOUT))
  local code
  while [ "$SECONDS" -lt "$deadline" ]; do
    code=$(curl -sS --max-time 20 -o "$TMP_DIR/health.json" -w "%{http_code}" \
      "$BASE_URL/actuator/health" 2>/dev/null) || code="000"
    if [ "$code" = "200" ] \
      && json_get "$TMP_DIR/health.json" 'print(d.get("status", ""))' 2>/dev/null | grep -qx "UP"; then
      json_check "$TMP_DIR/health.json" \
        'assert d.get("status") == "UP", "health is not UP"; assert "components" not in d, "health exposes components"' \
        || die "health check failed"
      ok "health is UP (cold start allowed up to ${HEALTH_TIMEOUT}s)"
      return 0
    fi
    sleep 2
  done
  die "health check did not become UP within ${HEALTH_TIMEOUT}s"
}

printf 'Smoke testing %s\n' "$BASE_URL"

# 1. Health check (allows for cold starts).
wait_for_health

# 2. Public seeded reference data (no auth).
request GET /api/cities ""
expect_status 200 "public cities list"
json_check "$RESPONSE_FILE" '
cities = {c["name"]: c for c in d["content"]}
assert cities["Manila"]["country"] == "PH" and cities["Manila"]["timezone"] == "Asia/Manila", "Manila seed mismatch"
assert cities["Singapore"]["country"] == "SG" and cities["Singapore"]["timezone"] == "Asia/Singapore", "Singapore seed mismatch"
'
MANILA_ID=$(json_get "$RESPONSE_FILE" 'print(next(c["id"] for c in d["content"] if c["name"] == "Manila"))')
SINGAPORE_ID=$(json_get "$RESPONSE_FILE" 'print(next(c["id"] for c in d["content"] if c["name"] == "Singapore"))')

request GET /api/flights ""
expect_status 200 "public flights list"
json_check "$RESPONSE_FILE" '
flights = {f["flightNumber"]: f for f in d["content"]}
assert flights["MA 800"]["originCityId"] == a[0], "MA 800 origin mismatch"
assert flights["MA 800"]["destinationCityId"] == a[1], "MA 800 destination mismatch"
assert flights["MA 801"]["originCityId"] == a[1], "MA 801 origin mismatch"
assert flights["MA 801"]["destinationCityId"] == a[0], "MA 801 destination mismatch"
' "$MANILA_ID" "$SINGAPORE_ID"
FLIGHT_800_ID=$(json_get "$RESPONSE_FILE" 'print(next(f["id"] for f in d["content"] if f["flightNumber"] == "MA 800"))')

request GET /api/cabin-classes ""
expect_status 200 "public cabin classes list"
json_check "$RESPONSE_FILE" '
names = {c["name"] for c in d["content"]}
assert {"ECONOMY", "BUSINESS"} <= names, "missing seeded cabin classes"
'
ECONOMY_ID=$(json_get "$RESPONSE_FILE" 'print(next(c["id"] for c in d["content"] if c["name"] == "ECONOMY"))')
BUSINESS_ID=$(json_get "$RESPONSE_FILE" 'print(next(c["id"] for c in d["content"] if c["name"] == "BUSINESS"))')

request GET /api/additional-items ""
expect_status 200 "public additional items list"
json_check "$RESPONSE_FILE" '
items = {i["description"]: Decimal(str(i["unitPrice"])) for i in d["content"]}
assert len(d["content"]) == 3, "expected 3 active add-ons"
assert items["Additional baggage allowance (5 kg)"] == Decimal("237.00"), "baggage price mismatch"
assert items["Terminal Fees"] == Decimal("273.00"), "terminal fees price mismatch"
assert items["Travel Insurance"] == Decimal("208.00"), "insurance price mismatch"
'
BAGGAGE_ID=$(json_get "$RESPONSE_FILE" 'print(next(i["id"] for i in d["content"] if i["description"] == "Additional baggage allowance (5 kg)"))')

# 3. Anonymous and invalid-token calls are rejected.
request GET /api/auth/me ""
expect_error 401 UNAUTHORIZED "anonymous GET /api/auth/me"
request GET /api/auth/me "not-a-valid-token" ""
expect_error 401 UNAUTHORIZED "invalid token GET /api/auth/me"
request GET /actuator/env ""
expect_error 401 UNAUTHORIZED "anonymous GET /actuator/env"
request GET /api/passengers ""
expect_error 401 UNAUTHORIZED "anonymous GET /api/passengers"
request POST /api/passengers "" '{"firstName":"No","lastName":"Auth","birthDate":"1990-01-01","gender":"FEMALE"}'
expect_error 401 UNAUTHORIZED "anonymous POST /api/passengers"
request GET /api/bookings ""
expect_error 401 UNAUTHORIZED "anonymous GET /api/bookings"
request POST /api/crew "" '{"firstName":"No","lastName":"Auth"}'
expect_error 401 UNAUTHORIZED "anonymous POST /api/crew"
request GET /api/schedules ""
expect_error 401 UNAUTHORIZED "anonymous GET /api/schedules"
request GET "/api/reports/sales?from=2026-01-01&to=2026-01-01&period=DAY" ""
expect_error 401 UNAUTHORIZED "anonymous GET /api/reports/sales"

# 4. Admin login and /me.
request POST /api/auth/login "" "$(login_body "$ADMIN_EMAIL" "$ADMIN_PASSWORD")"
expect_status 200 "admin login"
json_check "$RESPONSE_FILE" '
assert d.get("role") == "ADMIN", "login role is not ADMIN"
assert isinstance(d.get("token"), str) and len(d["token"]) > 20, "missing token"
assert d.get("expiresAt"), "missing expiresAt"
'
ADMIN_TOKEN=$(json_get "$RESPONSE_FILE" 'print(d["token"])')
ADMIN_EMAIL_NORM=$("$PYTHON" -c 'import sys; print(sys.argv[1].strip().lower())' "$ADMIN_EMAIL")

request GET /api/auth/me "$ADMIN_TOKEN" ""
expect_status 200 "admin /api/auth/me"
json_check "$RESPONSE_FILE" '
assert d.get("role") == "ADMIN", "me role is not ADMIN"
assert d.get("email") == a[0], "me email mismatch"
' "$ADMIN_EMAIL_NORM"

request POST /api/auth/login "" "$(login_body "$ADMIN_EMAIL" "definitely-wrong-password")"
expect_error 401 INVALID_CREDENTIALS "admin login with wrong password"

# 5. Customer registration, login, /me.
RUN_ID="$(date -u +%Y%m%d%H%M%S)-$$-${RANDOM}"
CUSTOMER_EMAIL="smoke-customer-${RUN_ID}@example.com"
CUSTOMER_PASSWORD="Sm0ke-${RUN_ID}"
INTRUDER_EMAIL="smoke-intruder-${RUN_ID}@example.com"

request POST /api/auth/register "" "$(login_body "$CUSTOMER_EMAIL" "$CUSTOMER_PASSWORD")"
expect_status 201 "customer registration"
json_check "$RESPONSE_FILE" '
assert d.get("role") == "CUSTOMER", "registered role is not CUSTOMER"
assert d.get("email") == a[0], "registered email mismatch"
assert "password" not in d, "response must not contain password"
assert set(d.keys()) == {"id", "email", "role"}, "unexpected registration fields"
' "$CUSTOMER_EMAIL"
CUSTOMER_ID=$(json_get "$RESPONSE_FILE" 'print(d["id"])')

request POST /api/auth/register "" "$(login_body "$CUSTOMER_EMAIL" "$CUSTOMER_PASSWORD")"
expect_error 409 EMAIL_TAKEN "duplicate customer registration"

request POST /api/auth/login "" "$(login_body "$CUSTOMER_EMAIL" "$CUSTOMER_PASSWORD")"
expect_status 200 "customer login"
json_check "$RESPONSE_FILE" 'assert d.get("role") == "CUSTOMER", "login role mismatch"'
CUSTOMER_TOKEN=$(json_get "$RESPONSE_FILE" 'print(d["token"])')

request GET /api/auth/me "$CUSTOMER_TOKEN" ""
expect_status 200 "customer /api/auth/me"
json_check "$RESPONSE_FILE" '
assert d.get("id") == a[0] and d.get("email") == a[1] and d.get("role") == "CUSTOMER", "customer me mismatch"
' "$CUSTOMER_ID" "$CUSTOMER_EMAIL"

# 6. Customer cannot use admin endpoints; admin cannot use customer-only create endpoints.
request GET /api/crew "$CUSTOMER_TOKEN" ""
expect_error 403 ACCESS_DENIED "customer GET /api/crew"
request POST /api/crew "$CUSTOMER_TOKEN" '{"firstName":"No","lastName":"Access"}'
expect_error 403 ACCESS_DENIED "customer POST /api/crew"
request GET /api/schedules "$CUSTOMER_TOKEN" ""
expect_error 403 ACCESS_DENIED "customer GET /api/schedules"
request DELETE "/api/schedules/00000000-0000-0000-0000-000000000000" "$CUSTOMER_TOKEN" ""
expect_error 403 ACCESS_DENIED "customer DELETE /api/schedules/{id}"
request GET "/api/reports/sales?from=2026-01-01&to=2026-01-01&period=DAY" "$CUSTOMER_TOKEN" ""
expect_error 403 ACCESS_DENIED "customer GET /api/reports/sales"
request GET "/api/reports/crew-assignments?from=2026-01-01&to=2026-01-01" "$CUSTOMER_TOKEN" ""
expect_error 403 ACCESS_DENIED "customer GET /api/reports/crew-assignments"

request POST /api/passengers "$ADMIN_TOKEN" '{"firstName":"No","lastName":"Access","birthDate":"1990-01-01","gender":"FEMALE"}'
expect_error 403 ACCESS_DENIED "admin POST /api/passengers"
request POST /api/bookings "$ADMIN_TOKEN" '{"passengerId":"00000000-0000-0000-0000-000000000000","legs":["00000000-0000-0000-0000-000000000000"]}'
expect_error 403 ACCESS_DENIED "admin POST /api/bookings"

# 7. Admin creates a crew member.
CREW_LAST="Crew-${RUN_ID}"
request POST /api/crew "$ADMIN_TOKEN" "{\"firstName\":\"Smoke\",\"lastName\":\"${CREW_LAST}\"}"
expect_status 201 "admin creates crew member"
CREW_ID=$(json_get "$RESPONSE_FILE" 'print(d["id"])')
json_check "$RESPONSE_FILE" '
assert d.get("firstName") == "Smoke" and d.get("lastName") == a[0], "crew names mismatch"
' "$CREW_LAST"

request GET /api/crew "$ADMIN_TOKEN" ""
expect_status 200 "admin lists crew"
json_check "$RESPONSE_FILE" '
assert d.get("totalElements", 0) >= 1 and len(d["content"]) >= 1, "crew list is empty"
'

# 8. Admin creates a future schedule with one economy seat and two business seats.
"$PYTHON" - > "$TMP_DIR/times.json" <<'PY'
import datetime
import json

now = datetime.datetime.now(datetime.timezone.utc)
departure = (now + datetime.timedelta(days=10)).replace(microsecond=0)
arrival = departure + datetime.timedelta(hours=3, minutes=30)
manila = datetime.timezone(datetime.timedelta(hours=8))
print(json.dumps({
    "departureAt": departure.strftime("%Y-%m-%dT%H:%M:%SZ"),
    "arrivalAt": arrival.strftime("%Y-%m-%dT%H:%M:%SZ"),
    "departureDateManila": departure.astimezone(manila).date().isoformat(),
}))
PY
DEPARTURE_AT=$(json_get "$TMP_DIR/times.json" 'print(d["departureAt"])')
ARRIVAL_AT=$(json_get "$TMP_DIR/times.json" 'print(d["arrivalAt"])')
DEPARTURE_MANILA_DATE=$(json_get "$TMP_DIR/times.json" 'print(d["departureDateManila"])')

request POST /api/schedules "$ADMIN_TOKEN" "$(cat <<EOF
{"flightId":"${FLIGHT_800_ID}","departureAt":"${DEPARTURE_AT}","arrivalAt":"${ARRIVAL_AT}",
 "fares":[
   {"cabinClassId":"${ECONOMY_ID}","farePrice":1000.00,"seatCapacity":1},
   {"cabinClassId":"${BUSINESS_ID}","farePrice":2500.00,"seatCapacity":2}
 ],
 "crew":[{"crewMemberId":"${CREW_ID}","role":"PILOT"}]}
EOF
)"
expect_status 201 "admin creates schedule"
json_check "$RESPONSE_FILE" '
assert d.get("flightNumber") == "MA 800", "schedule flight mismatch"
assert len(d["fares"]) == 2 and len(d["crew"]) == 1, "schedule fares/crew count mismatch"
assert d.get("departureAt") and d.get("arrivalAt"), "schedule times missing"
assert d["crew"][0]["crewMemberId"] == a[0] and d["crew"][0]["role"] == "PILOT", "crew assignment mismatch"
' "$CREW_ID"
SCHEDULE_ID=$(json_get "$RESPONSE_FILE" 'print(d["id"])')
ECONOMY_FARE_ID=$(json_get "$RESPONSE_FILE" '
print(next(f["id"] for f in d["fares"] if f["cabinClassId"] == a[0]))
' "$ECONOMY_ID")
BUSINESS_FARE_ID=$(json_get "$RESPONSE_FILE" '
print(next(f["id"] for f in d["fares"] if f["cabinClassId"] == a[0]))
' "$BUSINESS_ID")

request GET "/api/schedules/${SCHEDULE_ID}" "$ADMIN_TOKEN" ""
expect_status 200 "admin reads created schedule"
json_check "$RESPONSE_FILE" 'assert d.get("id") == a[0], "schedule id mismatch"' "$SCHEDULE_ID"

# 9. Public search returns the schedule with fares, seats left and duration.
request GET "/api/schedules/search?originCityId=${MANILA_ID}&destinationCityId=${SINGAPORE_ID}&date=${DEPARTURE_MANILA_DATE}" ""
expect_status 200 "public schedule search"
json_check "$RESPONSE_FILE" '
match = next((s for s in d["content"] if s["id"] == a[0]), None)
assert match is not None, "created schedule not found in search"
assert match["flightNumber"] == "MA 800", "search flight number mismatch"
assert match["durationMinutes"] == 210, "search duration mismatch"
fares = {f["cabinClassId"]: f for f in match["fares"]}
assert fares[a[1]]["seatsLeft"] == 1, "economy seats left mismatch"
assert fares[a[2]]["seatsLeft"] == 2, "business seats left mismatch"
assert Decimal(str(fares[a[1]]["farePrice"])) == Decimal("1000.00"), "economy fare mismatch"
' "$SCHEDULE_ID" "$ECONOMY_ID" "$BUSINESS_ID"

# 10. Customer creates and reads a passenger; admin can read it too.
request POST /api/passengers "$CUSTOMER_TOKEN" \
  '{"firstName":"Smoke","lastName":"Passenger","birthDate":"1990-01-15","gender":"FEMALE"}'
expect_status 201 "customer creates passenger"
json_check "$RESPONSE_FILE" '
assert d.get("userId") == a[0], "passenger owner mismatch"
assert "password" not in d, "passenger response must not contain password"
' "$CUSTOMER_ID"
PASSENGER_ID=$(json_get "$RESPONSE_FILE" 'print(d["id"])')

request GET "/api/passengers/${PASSENGER_ID}" "$CUSTOMER_TOKEN" ""
expect_status 200 "customer reads own passenger"
request GET "/api/passengers/${PASSENGER_ID}" "$ADMIN_TOKEN" ""
expect_status 200 "admin reads passenger"

# 11. Customer books the only economy seat with one add-on.
request POST /api/bookings "$CUSTOMER_TOKEN" "$(cat <<EOF
{"passengerId":"${PASSENGER_ID}","legs":["${ECONOMY_FARE_ID}"],
 "addOns":[{"itemId":"${BAGGAGE_ID}","quantity":1}]}
EOF
)"
expect_status 201 "customer creates booking"
json_check "$RESPONSE_FILE" '
assert d.get("status") == "CONFIRMED", "booking status mismatch"
assert re.fullmatch(r"FM-[0-9]{4}-[A-HJ-NP-Z2-9]{5}", d.get("reference", "")), "booking reference format mismatch"
assert d["passenger"]["id"] == a[0], "booking passenger mismatch"
assert len(d["legs"]) == 1 and d["legs"][0]["flightNumber"] == "MA 800", "booking legs mismatch"
assert len(d["addOns"]) == 1 and d["addOns"][0]["additionalItemId"] == a[1], "booking add-on mismatch"
assert Decimal(str(d["addOns"][0]["lineTotal"])) == Decimal("237.00"), "add-on line total mismatch"
assert Decimal(str(d["totalCost"])) == Decimal("1237.00"), "booking total mismatch"
assert d.get("cancelledAt") is None, "new booking must not be cancelled"
assert Decimal(str(d["refundAmount"])) == Decimal("0"), "new booking refund must be 0"
assert d.get("bookedAt"), "booking bookedAt missing"
' "$PASSENGER_ID" "$BAGGAGE_ID"
BOOKING_ID=$(json_get "$RESPONSE_FILE" 'print(d["id"])')
BOOKING_REFERENCE=$(json_get "$RESPONSE_FILE" 'print(d["reference"])')
BOOKING_FILE="$TMP_DIR/booking.json"
cp "$RESPONSE_FILE" "$BOOKING_FILE"

# Sold-out cabin: search shows 0 and a second booking is rejected.
request GET "/api/schedules/search?originCityId=${MANILA_ID}&destinationCityId=${SINGAPORE_ID}&date=${DEPARTURE_MANILA_DATE}" ""
expect_status 200 "public search after booking"
json_check "$RESPONSE_FILE" '
match = next(s for s in d["content"] if s["id"] == a[0])
fare = next(f for f in match["fares"] if f["cabinClassId"] == a[1])
assert fare["seatsLeft"] == 0, "economy seats should be 0 after booking"
assert next(f for f in match["fares"] if f["cabinClassId"] == a[2])["seatsLeft"] == 2, "business seats changed"
' "$SCHEDULE_ID" "$ECONOMY_ID" "$BUSINESS_ID"

request POST /api/bookings "$CUSTOMER_TOKEN" "$(cat <<EOF
{"passengerId":"${PASSENGER_ID}","legs":["${ECONOMY_FARE_ID}"]}
EOF
)"
expect_error 409 INSUFFICIENT_CAPACITY "booking a sold-out cabin is rejected"

# Read booking as owner/admin; another customer gets 404.
request GET "/api/bookings/${BOOKING_ID}" "$CUSTOMER_TOKEN" ""
expect_status 200 "customer reads booking"
json_check "$RESPONSE_FILE" '
assert d.get("id") == a[0] and d.get("reference") == a[1], "booking read mismatch"
assert Decimal(str(d.get("totalCost"))) == Decimal("1237.00"), "booking read total mismatch"
' "$BOOKING_ID" "$BOOKING_REFERENCE"

request GET "/api/bookings?passengerId=${PASSENGER_ID}" "$CUSTOMER_TOKEN" ""
expect_status 200 "customer lists own bookings"
json_check "$RESPONSE_FILE" '
assert any(b["id"] == a[0] for b in d["content"]), "booking missing from customer list"
' "$BOOKING_ID"

request GET "/api/bookings/${BOOKING_ID}" "$ADMIN_TOKEN" ""
expect_status 200 "admin reads booking"

request POST /api/auth/register "" "$(login_body "$INTRUDER_EMAIL" "$CUSTOMER_PASSWORD")"
expect_status 201 "second customer registration"
request POST /api/auth/login "" "$(login_body "$INTRUDER_EMAIL" "$CUSTOMER_PASSWORD")"
expect_status 200 "second customer login"
INTRUDER_TOKEN=$(json_get "$RESPONSE_FILE" 'print(d["token"])')

request GET "/api/bookings/${BOOKING_ID}" "$INTRUDER_TOKEN" ""
expect_error 404 NOT_FOUND "other customer cannot read booking"
request POST "/api/bookings/${BOOKING_ID}/cancel" "$INTRUDER_TOKEN" ""
expect_error 404 NOT_FOUND "other customer cannot cancel booking"

# 12. Cancel within the grace window: full refund and seats released.
request POST "/api/bookings/${BOOKING_ID}/cancel" "$CUSTOMER_TOKEN" ""
expect_status 200 "customer cancels booking"
json_check "$RESPONSE_FILE" '
assert d.get("status") == "CANCELLED", "cancelled status mismatch"
assert d.get("cancelledAt"), "cancelledAt missing"
assert Decimal(str(d.get("totalCost"))) == Decimal("1237.00"), "cancelled total mismatch"
assert Decimal(str(d.get("refundAmount"))) == Decimal("1237.00"), "refund must be full within grace window"
' 
CANCEL_FILE="$TMP_DIR/cancel.json"
cp "$RESPONSE_FILE" "$CANCEL_FILE"

request POST "/api/bookings/${BOOKING_ID}/cancel" "$CUSTOMER_TOKEN" ""
expect_error 409 BOOKING_ALREADY_CANCELLED "second cancellation is rejected"

request GET "/api/schedules/search?originCityId=${MANILA_ID}&destinationCityId=${SINGAPORE_ID}&date=${DEPARTURE_MANILA_DATE}" ""
expect_status 200 "public search after cancellation"
json_check "$RESPONSE_FILE" '
match = next(s for s in d["content"] if s["id"] == a[0])
fare = next(f for f in match["fares"] if f["cabinClassId"] == a[1])
assert fare["seatsLeft"] == 1, "cancelled seat was not released"
' "$SCHEDULE_ID" "$ECONOMY_ID"

# Used schedule and booked passenger cannot be deleted.
request DELETE "/api/schedules/${SCHEDULE_ID}" "$ADMIN_TOKEN" ""
expect_error 409 SCHEDULE_IN_USE "schedule with a booking cannot be deleted"
request DELETE "/api/passengers/${PASSENGER_ID}" "$CUSTOMER_TOKEN" ""
expect_error 409 DATA_CONFLICT "passenger with a booking cannot be deleted"

# 13. Admin reports include the booking, refund and crew assignment.
SALES_FROM=$(json_get "$BOOKING_FILE" '
b = datetime.datetime.fromisoformat(d["bookedAt"].replace("Z", "+00:00"))
c = datetime.datetime.fromisoformat(a[0].replace("Z", "+00:00"))
print(min(b, c).astimezone(MANILA).date().isoformat())
' "$(json_get "$CANCEL_FILE" 'print(d["cancelledAt"])')")
SALES_TO=$(json_get "$BOOKING_FILE" '
b = datetime.datetime.fromisoformat(d["bookedAt"].replace("Z", "+00:00"))
c = datetime.datetime.fromisoformat(a[0].replace("Z", "+00:00"))
print(max(b, c).astimezone(MANILA).date().isoformat())
' "$(json_get "$CANCEL_FILE" 'print(d["cancelledAt"])')")

request GET "/api/reports/sales?from=${SALES_FROM}&to=${SALES_TO}&period=DAY" "$ADMIN_TOKEN" ""
expect_status 200 "admin sales report"
json_check "$RESPONSE_FILE" '
gross = sum((Decimal(str(r["gross"])) for r in d), Decimal("0"))
refunds = sum((Decimal(str(r["refunds"])) for r in d), Decimal("0"))
cancellations = sum(r["cancellations"] for r in d)
fees = sum((Decimal(str(r["fees"])) for r in d), Decimal("0"))
net = sum((Decimal(str(r["net"])) for r in d), Decimal("0"))
assert gross >= Decimal("1237.00"), "sales gross missing smoke booking"
assert refunds >= Decimal("1237.00"), "sales refunds missing smoke cancellation"
assert cancellations >= 1, "sales cancellations missing smoke booking"
assert fees >= Decimal("0"), "sales fees must not be negative"
assert net == gross - refunds, "sales net != gross - refunds"
for r in d:
    assert Decimal(str(r["net"])) == Decimal(str(r["gross"])) - Decimal(str(r["refunds"])), "row net mismatch"
' 

request GET "/api/reports/crew-assignments?from=${DEPARTURE_MANILA_DATE}&to=${DEPARTURE_MANILA_DATE}" "$ADMIN_TOKEN" ""
expect_status 200 "admin crew assignments report"
json_check "$RESPONSE_FILE" '
row = next((r for r in d if r["scheduleId"] == a[0] and r["crewMemberId"] == a[1]), None)
assert row is not None, "crew assignment missing from report"
assert row["flightNumber"] == "MA 800" and row["role"] == "PILOT", "crew report row mismatch"
assert row["originCityId"] == a[2] and row["destinationCityId"] == a[3], "crew report route mismatch"
' "$SCHEDULE_ID" "$CREW_ID" "$MANILA_ID" "$SINGAPORE_ID"

ok "smoke test passed (booking ${BOOKING_REFERENCE})"
