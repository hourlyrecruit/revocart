# Manual buyer flow with Razorpay checkout (no RevoCart frontend)

This kit runs the buyer flow with curl and a small Razorpay Checkout page.

## Files

- `buyer-payment.sh`: login buyer, add product to cart, checkout, create a payment with the selected `PAYMENT_METHOD`, and print a checkout link. Default method is `UPI`.
- `checkout.html`: minimal Razorpay Checkout page. It shows only UPI, cards, netbanking, and wallets, opens the popup, and calls `POST /payments/{id}/verify` after payment.
- `open-checkout.sh`: opens `checkout.html` in a mobile-sized Chrome/Edge window with an iPhone user agent, so Razorpay shows mobile payment options such as the UPI ID input.
- `complete-order-and-refund.sh`: admin ships and delivers the order, buyer requests a return, admin approves it and processes the refund.

## Prerequisites

- Local stack is running. Gateway: `http://localhost:8080`.
- Payment service has Razorpay test keys (`rzp_test_...`). They are set in `.env` and passed to `revocart-payment-service`.
- Node is available. The helper scripts use Node to read JSON and build UUIDs.

## Step 1: Serve the checkout page from localhost

In one terminal:

```bash
cd tools/manual-buyer-flow
python -m http.server 5500
```

Open pages as `http://localhost:5500/checkout.html?...`. Do not use `file://`. The gateway CORS allows `http://localhost:*`.

## Step 2: Create the order and payment

In a second terminal, from the repository root:

```bash
bash tools/manual-buyer-flow/buyer-payment.sh
```

Optional environment variables:

- `PRODUCT_ID=<uuid>`: product to buy. If empty, the script uses the first product from `GET /products`.
- `PAYMENT_METHOD=UPI`: initial payment method. Use `UPI`, `CARD`, `NETBANKING`, or `WALLET`. The verify step stores the method that Razorpay reports for the payment.
- `QUANTITY=1`
- `BUYER_EMAIL=buyer999@test.com` and `BUYER_PASSWORD=BuyerPass123!`
- `CLEAR_CART=1`: clears the buyer cart before adding the product. Set to `0` to keep it.
- `ADDR_NAME`, `ADDR_PHONE`, `ADDR_LINE1`, `ADDR_CITY`, `ADDR_STATE`, `ADDR_PINCODE`
- `API_URL`, `CHECKOUT_PAGE_URL`, `WORK`

The script prints a checkout URL and saves it to `/c/temp/revocart-manual-flow/checkout-url.txt`.

## Step 3: Pay in Razorpay test mode

1. Open the mobile checkout window:

   ```bash
   bash tools/manual-buyer-flow/open-checkout.sh
   ```

   The helper reads `checkout-url.txt` and starts Chrome or Edge with an iPhone user agent and a narrow window. Set `BROWSER_BIN` if your browser is in a different location. You can also pass a checkout URL as the first argument. Before it opens Razorpay, the helper checks the payment status. If the link is expired or the payment is already paid or failed, it stops and tells you to run `buyer-payment.sh` again.

2. Click **Open Razorpay Checkout**. If Razorpay asks for a mobile number, enter a valid Indian mobile number (for example `8707253755`).
3. On **Payment Options**, choose a supported test payment method:
   - **UPI ID**: choose **UPI** → **Apps & UPI ID**, then enter `success@razorpay` under **Pay with UPI ID**. Use `failure@razorpay` to test failure.
   - **Card**: choose **Cards**, enter `4111 1111 1111 1111`, expiry `12/34`, CVV `123`, name, and email. On the Razorpay demo bank page, click **Success**.
   - **Netbanking**: choose **Netbanking**, then select a test bank such as **BOB**. On the Razorpay demo bank popup, click **Success**.
   - **Wallet**: choose **Wallet** → **Mobikwik**, enter an email such as `buyer999@test.com`, and enter OTP `123456`.

   The page shows only these four methods, so unsupported methods such as EMI and Pay Later are hidden.
4. After Razorpay returns, the page calls `POST /payments/{paymentId}/verify`. It shows the backend response.
5. A successful result shows payment status `SUCCESS`. The stored payment method matches the method that Razorpay reports, such as `CARD`, `UPI`, `NETBANKING`, or `WALLET`. The order becomes `CONFIRMED`.

Razorpay Standard Checkout exposes UPI Collect (the UPI ID input) only on mobile web. Use the helper, a mobile browser, or a mobile device emulation in DevTools (iPhone user agent and narrow viewport).

If verify fails, the page shows the raw error. Retry from the same page or read `GET /payments/{paymentId}`.

## Step 4: Complete delivery, return, and refund

```bash
bash tools/manual-buyer-flow/complete-order-and-refund.sh
```

Optional environment variables:

- `ADMIN_EMAIL=admin@example.com`, `ADMIN_PASSWORD=admin@123`
- `BUYER_EMAIL`, `BUYER_PASSWORD`
- `RETURN_CATEGORY_ID`: category used for the return policy. Default is the seeded policy category `00000000-0000-0000-0000-000000000001`.
- `WORK`

The script checks that the payment is `SUCCESS` and the order is `CONFIRMED`, then:

1. Creates a shipment, moves it to `DISPATCHED`, then `DELIVERED`.
2. Creates a return as the buyer for one unit.
3. Marks the return received, records a `PASSED` inspection, approves it, and calls `/admin/returns/{id}/refund`.

Expected result: the return moves to `REFUND_PROCESSING`. The Razorpay refund starts in `PROCESSING`. When the refund completes, the payment service publishes `RefundCompleted` through its outbox, and the support service consumes it and moves the return and return refund to `COMPLETED`.

To complete the payment refund without a public webhook, mark it done as admin:

```bash
curl -X PATCH "http://localhost:8080/api/v1/admin/payments/refunds/<refundId>/status" \
  -H "Authorization: Bearer <adminToken>" \
  -H "Content-Type: application/json" \
  -d '{"status":"COMPLETED"}'
```

The payment-service refund row becomes `COMPLETED` and publishes `RefundCompleted`. The support service consumes the event and moves the return and return refund to `COMPLETED`, writes a `ReturnRefunded` outbox event, and sends the buyer notification.

## Notes

- The checkout URL contains the buyer access token. Use it only on your local machine. Tokens expire after 15 minutes. Re-run `buyer-payment.sh` if it expires.
- Test keys, cards, banks, wallets, and UPI IDs do not move real money.
- To test the failure path, use `failure@razorpay`, or stop at a COD order. A COD order has no refundable online payment, so return refund returns `PAYMENT_NOT_FOUND`.
- The scripts write state and API responses to `/c/temp/revocart-manual-flow`. Delete that folder when done.
