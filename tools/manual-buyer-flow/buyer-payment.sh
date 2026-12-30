#!/usr/bin/env bash
# Buyer flow up to Razorpay payment creation. Prints a link to checkout.html for Razorpay.
set -euo pipefail

API_URL="${API_URL:-http://localhost:8080/api/v1}"
CHECKOUT_PAGE_URL="${CHECKOUT_PAGE_URL:-http://localhost:5500/checkout.html}"
BUYER_EMAIL="${BUYER_EMAIL:-buyer999@test.com}"
BUYER_PASSWORD="${BUYER_PASSWORD:-BuyerPass123!}"
PRODUCT_ID="${PRODUCT_ID:-}"
PAYMENT_METHOD="${PAYMENT_METHOD:-UPI}"
QUANTITY="${QUANTITY:-1}"
CLEAR_CART="${CLEAR_CART:-1}"
ADDR_NAME="${ADDR_NAME:-Test Buyer}"
ADDR_PHONE="${ADDR_PHONE:-9876543210}"
ADDR_LINE1="${ADDR_LINE1:-12 MG Road}"
ADDR_CITY="${ADDR_CITY:-Bengaluru}"
ADDR_STATE="${ADDR_STATE:-Karnataka}"
ADDR_PINCODE="${ADDR_PINCODE:-560001}"

WORK="${WORK:-/c/temp/revocart-manual-flow}"
mkdir -p "$WORK"

PAYMENT_METHOD=$(printf '%s' "$PAYMENT_METHOD" | tr '[:lower:]' '[:upper:]')
case "$PAYMENT_METHOD" in
  UPI|CARD|NETBANKING|WALLET) ;;
  *)
    echo "Invalid PAYMENT_METHOD: $PAYMENT_METHOD. Use UPI, CARD, NETBANKING or WALLET." >&2
    exit 1
    ;;
esac

uuid() { node -e "console.log(require('crypto').randomUUID())"; }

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

echo "Work folder: $WORK"
echo "API: $API_URL"

# 1. Buyer login (try identifier first)
call login -X POST "$API_URL/auth/login" -H 'Content-Type: application/json' \
  -d "{\"identifier\":\"$BUYER_EMAIL\",\"password\":\"$BUYER_PASSWORD\"}"
BUYER_TOKEN=$(jsonval accessToken < "$WORK/login.json")

# 2. Pick a product if PRODUCT_ID is not set
if [[ -z "$PRODUCT_ID" ]]; then
  call products "$API_URL/products?page=0&size=12" -H "Authorization: Bearer $BUYER_TOKEN"
  PRODUCT_ID=$(jsonval content.0.id < "$WORK/products.json")
  echo "Using first listed product: $PRODUCT_ID"
fi

# 3. Cart
if [[ "$CLEAR_CART" == "1" ]]; then
  call cart_clear -X DELETE "$API_URL/carts" -H "Authorization: Bearer $BUYER_TOKEN"
fi
call cart_add -X POST "$API_URL/carts/items" -H "Authorization: Bearer $BUYER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"productId\":\"$PRODUCT_ID\",\"quantity\":$QUANTITY}"

# 4. Checkout preview
call checkout_preview -G "$API_URL/checkout/preview" \
  -H "Authorization: Bearer $BUYER_TOKEN" \
  --data-urlencode 'fulfillmentMode=DELIVERY' \
  --data-urlencode "state=$ADDR_STATE" \
  --data-urlencode "city=$ADDR_CITY" \
  --data-urlencode "pincode=$ADDR_PINCODE"

# 5. Place order
IDEMPOTENCY_KEY=$(uuid)
call order -X POST "$API_URL/checkout/orders" -H "Authorization: Bearer $BUYER_TOKEN" \
  -H 'Content-Type: application/json' -H "Idempotency-Key: $IDEMPOTENCY_KEY" \
  -d "{
    \"fulfillmentMode\": \"DELIVERY\",
    \"shippingAddress\": {
      \"fullName\": \"$ADDR_NAME\",
      \"phone\": \"$ADDR_PHONE\",
      \"line1\": \"$ADDR_LINE1\",
      \"city\": \"$ADDR_CITY\",
      \"state\": \"$ADDR_STATE\",
      \"pincode\": \"$ADDR_PINCODE\"
    }
  }"
ORDER_ID=$(jsonval id < "$WORK/order.json" 2>/dev/null || jsonval orderId < "$WORK/order.json")
echo "Order ID: $ORDER_ID"

# 6. Create Razorpay payment
PAY_KEY=$(uuid)
call payment -X POST "$API_URL/payments" -H "Authorization: Bearer $BUYER_TOKEN" \
  -H 'Content-Type: application/json' -H "Idempotency-Key: $PAY_KEY" \
  -d "{\"orderId\":\"$ORDER_ID\",\"method\":\"$PAYMENT_METHOD\"}"
PAYMENT_ID=$(jsonval id < "$WORK/payment.json")
GATEWAY_ORDER_ID=$(jsonval gatewayOrderId < "$WORK/payment.json")
RAZORPAY_KEY_ID=$(jsonval razorpayKeyId < "$WORK/payment.json")
AMOUNT=$(jsonval amount < "$WORK/payment.json")
echo "Payment ID: $PAYMENT_ID"
echo "Payment method: $PAYMENT_METHOD"
echo "Razorpay order: $GATEWAY_ORDER_ID"
echo "Amount: $AMOUNT INR"

cat > "$WORK/flow.env" <<EOF
ORDER_ID=$ORDER_ID
PAYMENT_ID=$PAYMENT_ID
PRODUCT_ID=$PRODUCT_ID
PAYMENT_METHOD=$PAYMENT_METHOD
EOF

CHECKOUT_URL="${CHECKOUT_PAGE_URL}?api=$(node -e "console.log(encodeURIComponent(process.argv[1]))" "$API_URL")&token=${BUYER_TOKEN}&paymentId=${PAYMENT_ID}&key=${RAZORPAY_KEY_ID}&orderId=${GATEWAY_ORDER_ID}&amount=${AMOUNT}"
echo "$CHECKOUT_URL" > "$WORK/checkout-url.txt"

echo
echo "Checkout URL (served from localhost, for example port 5500):"
echo "$CHECKOUT_URL"
echo
echo "Open it in the mobile checkout window:"
echo "  bash tools/manual-buyer-flow/open-checkout.sh"
echo
echo "In Razorpay test mode, choose a supported test payment method:"
echo "- UPI: UPI -> Apps & UPI ID -> success@razorpay."
echo "- Card: 4111 1111 1111 1111, expiry 12/34, CVV 123 -> demo bank Success."
echo "- Netbanking: choose a test bank such as BOB -> demo bank Success."
echo "- Wallet: Mobikwik -> email buyer999@test.com -> OTP 123456."
echo "See tools/manual-buyer-flow/README.md for full steps."
echo "The verify step stores the method that Razorpay reports."
echo "The page will call /payments/$PAYMENT_ID/verify and show the result."
echo "Then run: bash tools/manual-buyer-flow/complete-order-and-refund.sh"
