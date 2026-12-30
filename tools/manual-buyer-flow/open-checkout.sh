#!/usr/bin/env bash
# Open the manual checkout page in a mobile-sized Chrome/Edge window.
# Razorpay Standard Checkout exposes UPI Collect (the UPI ID input) on mobile web.
set -euo pipefail

WORK="${WORK:-/c/temp/revocart-manual-flow}"
URL="${1:-}"

if [[ -z "$URL" ]]; then
  if [[ ! -f "$WORK/checkout-url.txt" ]]; then
    echo "Missing $WORK/checkout-url.txt. Run buyer-payment.sh first, or pass the checkout URL." >&2
    exit 1
  fi
  URL="$(cat "$WORK/checkout-url.txt")"
fi

if ! command -v node >/dev/null 2>&1; then
  echo "Node is required to check the payment status before opening Razorpay." >&2
  exit 1
fi

# Refuse to open Razorpay when the link is incomplete, expired, already paid, or failed.
if ! node - "$URL" <<'NODE'
const raw = process.argv[2];

function fail(message) {
  console.error('Cannot open Razorpay Checkout: ' + message);
  process.exit(1);
}

let url;
try {
  url = new URL(raw);
} catch (err) {
  fail('the checkout URL is not valid.');
}

const params = url.searchParams;
const required = ['api', 'token', 'paymentId', 'orderId', 'key', 'amount'];
const missing = required.filter((name) => !params.get(name));
if (missing.length > 0) {
  fail('the checkout URL is missing: ' + missing.join(', ') + '.');
}

const token = params.get('token');
const jwtParts = token.split('.');
if (jwtParts.length === 3) {
  try {
    const payload = JSON.parse(Buffer.from(jwtParts[1], 'base64url').toString('utf8'));
    if (payload.exp && Date.now() >= payload.exp * 1000) {
      fail('the checkout link has expired.');
    }
  } catch (err) {
    fail('the checkout link token is not valid.');
  }
}

const api = params.get('api').replace(/\/+$/, '');
const paymentId = params.get('paymentId');
let response;
try {
  response = await fetch(`${api}/payments/${encodeURIComponent(paymentId)}`, {
    headers: { Authorization: 'Bearer ' + token },
    signal: AbortSignal.timeout(10000)
  });
} catch (err) {
  fail('could not check the payment status. Make sure the local stack is running. (' + err.message + ')');
}

const text = await response.text();
if (response.status === 401 || response.status === 403) {
  fail('the checkout link has expired or is not valid for this payment (HTTP ' + response.status + ').');
}
if (!response.ok) {
  let detail = '';
  try { detail = JSON.parse(text).message || ''; } catch (err) {}
  fail('could not check the payment status (HTTP ' + response.status + (detail ? ': ' + detail : '') + ').');
}

let payment;
try {
  payment = JSON.parse(text);
} catch (err) {
  fail('the payment status response is not valid JSON.');
}

const status = String(payment.status || '').toUpperCase();
if (['SUCCESS', 'PAID_PENDING_CONFIRMATION', 'PARTIALLY_REFUNDED', 'REFUNDED'].includes(status)) {
  fail('this payment is already paid (status ' + status + ').');
}
if (status === 'FAILED') {
  fail('this payment has already failed (status FAILED).');
}
if (['EXPIRED', 'CANCELLED', 'CANCELED'].includes(status)) {
  fail('this payment has expired or was cancelled (status ' + status + ').');
}
if (status !== 'PROCESSING') {
  fail('this payment is not ready to pay (status ' + (status || 'unknown') + ').');
}

console.log('Payment status: ' + status);
NODE
then
  echo >&2
  echo "Run buyer-payment.sh again to create a new payment and checkout link." >&2
  echo "Do not reuse the old checkout URL." >&2
  exit 1
fi

PROFILE="${WORK}/mobile-checkout-profile"
mkdir -p "$PROFILE"
PROFILE_ARG="$PROFILE"
if command -v cygpath >/dev/null 2>&1; then
  PROFILE_ARG="$(cygpath -w "$PROFILE")"
fi

MOBILE_UA="Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"

find_browser() {
  if [[ -n "${BROWSER_BIN:-}" ]]; then
    if [[ -x "$BROWSER_BIN" ]]; then
      printf '%s\n' "$BROWSER_BIN"
      return 0
    fi
    echo "BROWSER_BIN is not executable: $BROWSER_BIN" >&2
    return 1
  fi

  local candidate
  for candidate in \
    "/c/Program Files/Google/Chrome/Application/chrome.exe" \
    "/c/Program Files (x86)/Google/Chrome/Application/chrome.exe" \
    "/c/Program Files (x86)/Microsoft/Edge/Application/msedge.exe" \
    "/c/Program Files/Microsoft/Edge/Application/msedge.exe"; do
    if [[ -x "$candidate" ]]; then
      printf '%s\n' "$candidate"
      return 0
    fi
  done

  for candidate in google-chrome chromium chromium-browser microsoft-edge; do
    if command -v "$candidate" >/dev/null 2>&1; then
      command -v "$candidate"
      return 0
    fi
  done
  return 1
}

BROWSER=$(find_browser) || {
  echo "No Chrome or Edge browser found. Set BROWSER_BIN to a Chromium-based browser." >&2
  exit 1
}

echo "Opening checkout in a mobile Chrome/Edge window..."
echo "  Browser: $BROWSER"
echo "  Profile: $PROFILE"
echo "  URL: $URL"
echo "Click Open Razorpay Checkout, then choose a supported test payment method."
echo "See tools/manual-buyer-flow/README.md for UPI, card, netbanking, and wallet steps."

nohup "$BROWSER" \
  "--user-data-dir=$PROFILE_ARG" \
  "--user-agent=$MOBILE_UA" \
  "--window-size=430,932" \
  "--no-first-run" \
  "--no-default-browser-check" \
  "--disable-sync" \
  "--new-window" \
  "$URL" >/dev/null 2>&1 &
