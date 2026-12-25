#!/usr/bin/env bash
# Reproducible end-to-end TicketFlow demonstration script (§9.1)
# Requires: curl, jq, and the local Docker Compose stack running (Gateway :8080, Keycloak :8180).
set -euo pipefail

GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
KEYCLOAK_URL="${KEYCLOAK_URL:-http://localhost:8180}"
REALM="${KEYCLOAK_REALM:-ticketflow}"
CLIENT_ID="${KEYCLOAK_CLIENT_ID:-ticketflow-cli}"

ORG_USER="${DEMO_ORGANIZER_USER:-organizer}"
ORG_PASS="${DEMO_ORGANIZER_PASS:-organizer123}"
CLIENT_USER="${DEMO_CLIENT_USER:-client}"
CLIENT_PASS="${DEMO_CLIENT_PASS:-client123}"

token_for() {
  local user="$1" pass="$2"
  curl -fsS -X POST "${KEYCLOAK_URL}/realms/${REALM}/protocol/openid-connect/token" \
    -H "Content-Type: application/x-www-form-urlencoded" \
    -d "grant_type=password&client_id=${CLIENT_ID}&username=${user}&password=${pass}" \
    | jq -r '.access_token'
}

echo "1) Checking Gateway health..."
curl -fsS "${GATEWAY_URL}/actuator/health" | jq .

echo "2) Obtaining demo tokens from Keycloak..."
ORG_TOKEN="$(token_for "${ORG_USER}" "${ORG_PASS}")"
CLIENT_TOKEN="$(token_for "${CLIENT_USER}" "${CLIENT_PASS}")"

echo "3) Organizer creates and publishes a synthetic event..."
STARTS_AT="$(date -u -d '+30 days' +%Y-%m-%dT%H:%M:%SZ 2>/dev/null || date -u -v+30d +%Y-%m-%dT%H:%M:%SZ)"
EVENT_ID="$(curl -fsS -X POST "${GATEWAY_URL}/api/v1/events" \
  -H "Authorization: Bearer ${ORG_TOKEN}" \
  -H "Content-Type: application/json" \
  -d "{\"title\":\"TicketFlow Demo Night\",\"summary\":\"Synthetic E2E event\",\"description\":\"Demo concert\",\"category\":\"MUSIC\",\"venue\":\"Casablanca\",\"organizerName\":\"TicketFlow Demo\",\"startsAt\":\"${STARTS_AT}\",\"price\":150.00,\"capacity\":50}" \
  | jq -r '.id')"
curl -fsS -X POST "${GATEWAY_URL}/api/v1/events/${EVENT_ID}/publish" \
  -H "Authorization: Bearer ${ORG_TOKEN}" | jq '{id, title, status}'

echo "4) Visitor queries public catalog..."
curl -fsS "${GATEWAY_URL}/api/v1/events/${EVENT_ID}" | jq '{id, title, venue, price, status}'

echo "5) Client creates a booking with Idempotency-Key..."
IDEM_KEY="demo-$(date +%s)"
BOOKING_ID="$(curl -fsS -X POST "${GATEWAY_URL}/api/v1/bookings" \
  -H "Authorization: Bearer ${CLIENT_TOKEN}" \
  -H "Idempotency-Key: ${IDEM_KEY}" \
  -H "Content-Type: application/json" \
  -d "{\"eventId\":${EVENT_ID},\"customerId\":1,\"quantity\":2}" \
  | jq -r '.id')"
echo "   Created booking #${BOOKING_ID}"

echo "6) Waiting for async PaymentAttempt creation and simulating SUCCESS..."
sleep 2
PAYMENT_ID="$(curl -fsS "${GATEWAY_URL}/api/v1/payments?bookingId=${BOOKING_ID}" \
  -H "Authorization: Bearer ${ORG_TOKEN}" 2>/dev/null || true)"
ADMIN_TOKEN="$(token_for "${DEMO_ADMIN_USER:-admin}" "${DEMO_ADMIN_PASS:-admin123}")"
PAYMENT_ID="$(curl -fsS "${GATEWAY_URL}/api/v1/payments?bookingId=${BOOKING_ID}" \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" | jq -r '.content[0].id')"
curl -fsS -X POST "${GATEWAY_URL}/api/v1/payments/${PAYMENT_ID}/simulate" \
  -H "Authorization: Bearer ${CLIENT_TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{"scenario":"SUCCESS"}' | jq '{id, bookingId, status}'

echo "7) Waiting for booking confirmation & ticket issuance..."
sleep 2
curl -fsS "${GATEWAY_URL}/api/v1/me/bookings" \
  -H "Authorization: Bearer ${CLIENT_TOKEN}" | jq '.content[0] | {id, status, quantity, totalPrice}'
TICKET_CODE="$(curl -fsS "${GATEWAY_URL}/api/v1/me/tickets" \
  -H "Authorization: Bearer ${CLIENT_TOKEN}" | jq -r '.content[0].controlCode')"

echo "8) Public ticket verification and organizer gate scan..."
curl -fsS "${GATEWAY_URL}/api/v1/tickets/verify/${TICKET_CODE}" | jq .
curl -fsS -X POST "${GATEWAY_URL}/api/v1/tickets/verify/${TICKET_CODE}/use" \
  -H "Authorization: Bearer ${ORG_TOKEN}" | jq .

echo "Demo E2E completed successfully."
