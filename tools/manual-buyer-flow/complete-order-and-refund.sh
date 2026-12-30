#!/usr/bin/env bash
# Admin ships and delivers the paid order. Buyer requests a return. Admin approves and refunds.
set -euo pipefail

API_URL="${API_URL:-http://localhost:8080/api/v1}"
BUYER_EMAIL="${BUYER_EMAIL:-buyer999@test.com}"
BUYER_PASSWORD="${BUYER_PASSWORD:-BuyerPass123!}"
ADMIN_EMAIL="${ADMIN_EMAIL:-admin@example.com}"
ADMIN_PASSWORD="${ADMIN_PASSWORD:-admin@123}"
RETURN_CATEGORY_ID="${RETURN_CATEGORY_ID:-00000000-0000-0000-0000-000000000001}"
WORK="${WORK:-/c/temp/revocart-manual-flow}"

if [[ ! -f "$WORK/flow.env" ]]; then
  echo "Missing $WORK/flow.env. Run buyer-payment.sh first." >&2
  exit 1
fi
# shellcheck disable=SC1090
source "$WORK/flow.env"
ORDER_ID="${ORDER_ID:?ORDER_ID missing}"
PAYMENT_ID="${PAYMENT_ID:?PAYMENT_ID missing}"

jsonval() {
  node -e '
let s = "";
process.stdin.on("data", d => s += d).on("end", () => {
  let v;
  try { v = JSON.parse(s); } catch (e) { console.error("Invalid JSON response: " + s.slice(0, 500)); process.exit(1); }
  for (const k of process.argv[1].split(".")) v = (v == null ? undefined : v[k]);
  if (v === undefined || v === null) process.exit(2);
  process.stdout.write(typeof v === "object" ? JSON.stringify(v) : String(v));
});' "$1"
}

call() {
  local name="$1"; shift
  local out="$WORK/$name.json"
  local code
  code=$(curl -s -o "$out" -w '%{http_code}' "$@")
  if [[ "$code" != 2* ]]; then
    echo "FAILED $name http=$code" >&2
    head -c 900 "$out" >&2
    echo >&2
    exit 1
  fi
  echo "OK $name http=$code"
}

echo "Using work folder: $WORK"
call buyer_login -X POST "$API_URL/auth/login" -H 'Content-Type: application/json' \
  -d "{\"identifier\":\"$BUYER_EMAIL\",\"password\":\"$BUYER_PASSWORD\"}"
BUYER_TOKEN=$(jsonval accessToken < "$WORK/buyer_login.json")
call admin_login -X POST "$API_URL/auth/login" -H 'Content-Type: application/json' \
  -d "{\"identifier\":\"$ADMIN_EMAIL\",\"password\":\"$ADMIN_PASSWORD\"}"
ADMIN_TOKEN=$(jsonval accessToken < "$WORK/admin_login.json")

# Check that the payment was verified and the order is confirmed.
call payment_check "$API_URL/payments/$PAYMENT_ID" -H "Authorization: Bearer $BUYER_TOKEN"
PAY_STATUS=$(jsonval status < "$WORK/payment_check.json")
echo "Payment status: $PAY_STATUS"
if [[ "$PAY_STATUS" != "SUCCESS" ]]; then
  echo "Payment is not SUCCESS yet. Finish the Razorpay checkout page and verify first." >&2
  exit 1
fi

call order_check "$API_URL/orders/$ORDER_ID" -H "Authorization: Bearer $BUYER_TOKEN"
ORDER_STATUS=$(jsonval status < "$WORK/order_check.json")
echo "Order status: $ORDER_STATUS"
if [[ "$ORDER_STATUS" != "CONFIRMED" ]]; then
  echo "Order is not CONFIRMED. Check payment verify result first." >&2
  exit 1
fi
ITEM_ID=$(jsonval items.0.id < "$WORK/order_check.json")
PRODUCT_ID=$(jsonval items.0.productId < "$WORK/order_check.json")
ITEM_QTY=$(jsonval items.0.quantity < "$WORK/order_check.json")

# 1. Admin creates shipment, dispatches it, then marks it delivered.
call shipment -X POST "$API_URL/admin/orders/$ORDER_ID/shipments" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H 'Content-Type: application/json' \
  -d "{
    \"fulfillmentType\": \"DELIVERY\",
    \"courierProvider\": \"Test Courier\",
    \"trackingNumber\": \"TEST-TRACK-$ORDER_ID\",
    \"shippingFee\": 0,
    \"items\": [{\"orderItemId\": \"$ITEM_ID\", \"quantity\": $ITEM_QTY}]
  }"
SHIPMENT_ID=$(jsonval id < "$WORK/shipment.json")

call shipment_dispatch -X POST "$API_URL/admin/orders/shipments/$SHIPMENT_ID/status" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H 'Content-Type: application/json' \
  -d "{\"status\":\"DISPATCHED\",\"courierProvider\":\"Test Courier\",\"trackingNumber\":\"TEST-TRACK-$ORDER_ID\"}"
call shipment_delivered -X POST "$API_URL/admin/orders/shipments/$SHIPMENT_ID/status" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H 'Content-Type: application/json' \
  -d '{"status":"DELIVERED"}'

# 2. Buyer requests a return for one unit.
call return_create -X POST "$API_URL/returns" \
  -H "Authorization: Bearer $BUYER_TOKEN" -H 'Content-Type: application/json' \
  -d "{
    \"orderId\": \"$ORDER_ID\",
    \"returnMethod\": \"STORE_HANDOVER\",
    \"reason\": \"Manual end-to-end return test\",
    \"items\": [{
      \"orderItemId\": \"$ITEM_ID\",
      \"productId\": \"$PRODUCT_ID\",
      \"categoryId\": \"$RETURN_CATEGORY_ID\",
      \"quantity\": 1
    }]
  }"
RETURN_ID=$(jsonval id < "$WORK/return_create.json")
echo "Return ID: $RETURN_ID"

# 3. Admin receives, inspects, approves, and processes the refund.
call return_received -X POST "$API_URL/admin/returns/$RETURN_ID/received" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H 'Content-Type: application/json' \
  -d '{"note":"Received at store"}'
call return_inspect -X POST "$API_URL/admin/returns/$RETURN_ID/inspections" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H 'Content-Type: application/json' \
  -d '{"outcome":"PASSED","notes":"Manual test inspection passed"}'
call return_approve -X POST "$API_URL/admin/returns/$RETURN_ID/decision" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H 'Content-Type: application/json' \
  -d '{"decision":"APPROVE","note":"Approved in manual test"}'
call return_refund -X POST "$API_URL/admin/returns/$RETURN_ID/refund" \
  -H "Authorization: Bearer $ADMIN_TOKEN"

RETURN_STATUS=$(jsonval status < "$WORK/return_refund.json")
REFUND_STATUS=$(jsonval refund.status < "$WORK/return_refund.json")
echo
echo "Return status: $RETURN_STATUS"
echo "Return refund status: $REFUND_STATUS"

call payment_refunds "$API_URL/payments/$PAYMENT_ID/refunds" -H "Authorization: Bearer $BUYER_TOKEN"
echo "Payment refunds:"
cat "$WORK/payment_refunds.json"
echo
echo
echo "Done. Notes:"
echo "- Return status REFUND_PROCESSING is expected until the payment refund completes."
echo "- Razorpay refund starts as PROCESSING. A Razorpay webhook or an admin status update completes it."
echo "- When the payment refund becomes COMPLETED, the payment service publishes RefundCompleted and the support service moves the return to COMPLETED."
echo "- To complete the payment refund, use PATCH /api/v1/admin/payments/refunds/{refundId}/status with {\"status\":\"COMPLETED\"}."
