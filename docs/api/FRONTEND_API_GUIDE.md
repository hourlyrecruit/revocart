# RevoCart Backend API Guide for the Frontend Team

This guide explains how to call the RevoCart backend from the web frontend.
It is based on the real controllers and DTOs in `services/` and `infrastructure/revocart-gateway`.
Where a field or enums list is not fixed here, open Swagger for that service.

Related docs:
- `docs/architecture/02-api-security-and-integration-standards.md`
- `docs/architecture/01-architecture-overview-and-service-reconciliation.md`
- `docs/modules/module-01-identity-and-access.md`

---

## 1. Base URL and services

| Item | Value |
| --- | --- |
| Local API base URL | `http://localhost:8080/api/v1` |
| Gateway port | `8080` |
| Config in frontend | `VITE_API_BASE_URL` in `REVOCART-FRONTEND/.env` |
| Swagger UI (gateway) | `http://localhost:8080/swagger-ui.html` |
| Swagger groups | Gateway + one per service (see `application-local.yml` of the gateway) |

All browser traffic goes through the gateway. The gateway forwards each path to a service by prefix.
The frontend must never call a service port directly.

| Path prefix | Service |
| --- | --- |
| `/auth/**`, `/users/**`, `/admin/staff-users/**`, `/admin/users/**`, `/admin/customers/**`, `/admin/roles/**`, `/admin/outbox-events/**` | Identity |
| `/categories/**`, `/brands/**`, `/products/**`, `/search/**`, `/recommendations/**`, `/wishlist/**`, `/admin/products/**`, `/admin/search/**`, `/admin/attributes/**`, `/admin/recommendation-rules/**` | Catalog and Search |
| `/inventory/**`, `/admin/inventory/**` | Inventory and Refurbishment |
| `/pricing/**`, `/carts/**`, `/checkout/**`, `/admin/pricing/**`, `/admin/promotions/**` | Pricing and Checkout |
| `/orders/**`, `/admin/orders/**`, `/admin/invoices/**`, `/admin/gst/**` | Order and Fulfillment |
| `/payments/**`, `/selling-payments/**`, `/admin/payments/**` | Payment |
| `/stores/**`, `/repairs/**`, `/selling-requests/**`, `/homepage/**`, `/media/**`, `/admin/marketplace/**`, `/admin/stores/**`, `/admin/selling-requests/**`, `/admin/appointments/**`, `/admin/suppliers/**`, `/admin/purchase-orders/**`, `/admin/homepage/**`, `/admin/media/**`, `/admin/inspection-checklists/**` | Operations |
| `/support/**`, `/returns/**`, `/warranty/**`, `/notifications/**`, `/admin/support/**`, `/admin/returns/**`, `/admin/warranty/**`, `/admin/notifications/**`, `/admin/notification-delivery-logs/**` | Support and Notification |
| `/admin/analytics/**`, `/admin/reports/**` | Reporting |

**Return-policy routes (fixed 2026-12-21, checked live):** `/return-policies/**` and
`/admin/return-policies/**` are now in the gateway route list. Calls through
`http://localhost:8080` reached the support service in the live test: `GET /admin/return-policies`
and `GET /return-policies/effective?categoryId=<id>` returned `200`. Use the gateway paths.

---

## 2. Authentication and security

### 2.1 Tokens

- The API uses JWT access tokens. Send them on every protected call:
  `Authorization: Bearer <accessToken>`
- On sign in or OTP verify, the API returns:
  `accessToken`, `refreshToken`, `tokenType`, `expiresInSeconds`, `user { userId, roles, isInternalStaff }`.
- Public roles are `BUYER` and `ADMIN`. Staff roles (`SELLER`, support, store, etc.) are not public web roles.
  The gateway maps the token `roles` claim to `ROLE_ADMIN` / `ROLE_BUYER`.
  It also maps each code in the token `permissions` claim to an authority with the same name
  (for example `ORDER_READ`). Admin controllers check these permission codes (see section 5).
- The gateway removes the `Cookie` header before forwarding. Do not depend on cookies for auth.
  Send the refresh token in the request body (the frontend `apiClient.js` already does this).

### 2.2 Public paths (no token needed)

The gateway allows only these paths without a token:

- `POST /api/v1/auth/**` (except `/auth/logout`, which needs a token)
- `GET /categories/**`, `/brands/**`, `/products/**`, `/search/**`, `/stores/**`, `/inventory/availability/**`
- `GET /pricing/products/**`
- Webhooks are open to the payment/shipping provider.

All other paths need a valid token, even if the service controller has no extra role check.
This includes `/homepage/**`, `/media/**`, `/pricing/gst-configuration`, `/return-policies/effective`,
and `/warranty/policies/effective`. Send the Bearer token to them.

### 2.3 Role rules at the gateway

- `/api/v1/admin/**` needs `ROLE_ADMIN`.
- Buyer flows (`carts`, `checkout`, `orders`, `payments`, `wishlist`, `support`, `returns`, `warranty`,
  `notifications`, `selling-requests`, `selling-payments`, `repairs`) need `ROLE_ADMIN` or `ROLE_BUYER`.
  The service may still require `BUYER` only. For example, wishlist and buyer orders require `ROLE_BUYER`.
- Any other path needs a valid token.

### 2.4 Token refresh

- `POST /auth/token/refresh` with body `{ "refreshToken": "..." }`.
- The refresh token rotates. Store the new pair and discard the old pair.
- If two calls fail with `401` at the same time, share one refresh request and retry both once.
  `apiClient.js` does this with a single `refreshingPromise`.

### 2.5 Auth flow for buyers

1. `POST /auth/register` with `{ fullName, email, phone, password, requestedRole: "BUYER" }`
   → `201` with `{ userId, accountStatus: "PENDING_VERIFICATION", roles, message }`.
2. `POST /auth/otp/request` with `{ target: email, channel: "EMAIL", purpose: "REGISTRATION" }`
   → `{ target, expiresAt, message, devCode }`. `devCode` is returned only in local dev.
3. `POST /auth/otp/verify` with `{ target, purpose: "REGISTRATION", otpCode }`
   → tokens and the account becomes active.
4. Sign in later with `POST /auth/login` with `{ identifier (email or phone), password }`.
5. Sign out with `POST /auth/logout` and `{ refreshToken, revokeAllSessions }` (needs a valid access token).
6. After the first sign in, call `GET /users/me` to load the full profile.

Validation notes:
- `password` on register: 8 to 128 characters (the frontend enforces a stronger policy).
- Password reset new password: 12 to 128 characters.
- `phone` must be E.164, for example `+919876543210`.
- OTP code is 6 digits.

---

## 3. Common conventions

### 3.1 Error response

Services return this JSON shape (gateway errors are similar):

```json
{
  "timestamp": "2026-01-01T10:00:00Z",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "message": "Human readable message",
  "path": "/api/v1/carts/items",
  "correlationId": "abc-123",
  "fieldErrors": [{ "field": "email", "code": "NotBlank", "message": "Email is required" }]
}
```

- Read `message` first. It is safe to show to the user.
- Use `code` for branching.
- Common HTTP codes: `400` validation, `401` not signed in or token expired, `403` wrong role or blocked
  account, `404` not found, `409` duplicate or state conflict, `429` rate limited.
- For the full list per area, with when each code occurs and what the UI should show, see section 3.7.

### 3.2 Pagination

Catalog, search, admin products, orders, payments, support tickets, and returns use:

```json
{ "content": [], "page": 0, "size": 12, "totalElements": 0, "totalPages": 0, "first": true, "last": true }
```

- `page` starts at `0`.
- Default sizes differ by endpoint. Always send `page` and `size` from the UI.

### 3.3 Rate limits (gateway)

| Policy | Limit |
| --- | --- |
| Default | 120 requests / 1 minute |
| `POST /auth/login` | 10 / 1 minute |
| `/auth/otp/**` | 5 / 1 minute |
| `/checkout/**` | 20 / 1 minute |
| `/payments/**` | 20 / 1 minute |

On `429`, read the `Retry-After` header and show a wait message.

### 3.4 Idempotency

- `POST /checkout/orders` accepts an optional `Idempotency-Key` header. The backend also accepts the
  call without the header, but send one UUID per checkout attempt. Reuse the same key on retry of
  the same attempt.
- `POST /payments` also accepts an `Idempotency-Key` header.

### 3.5 CORS

- Allowed origins are configured by `revocart.gateway.security.allowed-origin-patterns`
  (local default `http://localhost:*`).
- Methods: `GET, POST, PUT, PATCH, DELETE, OPTIONS`. Credentials are allowed.
- Run the dev server on `localhost` / `127.0.0.1` with a port that matches the allowed pattern.

### 3.6 Status values from the backend code

Most status fields are plain uppercase strings, not Java enums. Compare them as exact, case-sensitive strings. Always give your `switch` or map a default fallback for unknown values, so a new backend value does not break the UI.

**Account status** (`accountStatus` in auth/user responses; Java enum `AccountStatus`, DB check in identity `V1`)

| Value | Meaning |
| --- | --- |
| `PENDING_VERIFICATION` | Account created, OTP not verified yet. Sign in is blocked. |
| `ACTIVE` | Account is active. |
| `SUSPENDED` | Account is blocked by an admin. |
| `DEACTIVATED` | Account is closed. |

**Order status** (`status` in order responses; `OrderRepository` and `FulfillmentRepository`)

| Value | Meaning |
| --- | --- |
| `PENDING_PAYMENT` | Order placed, waiting for payment. |
| `CONFIRMED` | Payment confirmed, or COD payment started. |
| `PACKED` | A shipment was created for the order. |
| `SHIPPED` | Admin moved the order to shipped. |
| `DELIVERED` | All order items are delivered. |
| `CANCELLED` | Order cancelled by buyer, admin, or full item cancellation. |

The backend has no `RETURN_REQUESTED`, `RETURNED`, or `REFUNDED` order status. Returns and refunds are separate records with their own status fields.

**Payment status** (`status` in payment responses; payment DB checks in `V2` and `V3`, `PaymentRepository`)

| Field | Values |
| --- | --- |
| Purchase payment (`PurchasePaymentResponse.status`) | `PROCESSING`, `PAID_PENDING_CONFIRMATION`, `SUCCESS`, `FAILED`, `PENDING_COD`, `PARTIALLY_REFUNDED`, `REFUNDED` |
| Refund (`RefundResponse.status`) | `PROCESSING`, `COMPLETED`, `FAILED` |
| Selling payment (`SellingPaymentResponse.status`) | `COMPLETED`, `FAILED` |

- `PROCESSING`: online payment started, not verified yet.
- `PAID_PENDING_CONFIRMATION`: gateway confirmed the payment, order confirmation is in progress.
- `SUCCESS`: payment confirmed and order confirmed.
- `PENDING_COD`: cash on delivery, cash is due at delivery.
- `FAILED`: payment or gateway order creation failed.
- `PARTIALLY_REFUNDED` / `REFUNDED`: some or all of the amount was refunded.

**Repair booking status** (`status` in `RepairBookingResponse`; `RepairServiceImpl`)

| Value | Meaning |
| --- | --- |
| `REQUESTED` | New booking (default). |
| `CONFIRMED`, `UNDER_DIAGNOSIS`, `AWAITING_CUSTOMER_APPROVAL` | Admin workflow steps before work starts. |
| `REPAIR_IN_PROGRESS` | Set when the customer approves the estimate, or by admin update. |
| `QUALITY_CHECK`, `COMPLETED` | Final steps. |
| `CANCELLED` | Booking cancelled, or the customer declined the estimate. |

**Shipment status** (`status` in `ShipmentResponse`; order `V4` DB check, `FulfillmentRepository`)

| Value | Meaning |
| --- | --- |
| `PENDING` | Shipment created and not dispatched or ready yet (default). |
| `READY_FOR_PICKUP` | Pickup shipment is ready for the buyer or store. |
| `PICKED_UP` | Pickup shipment was picked up. |
| `DISPATCHED` | Shipment handed to the courier. Courier provider and tracking number are required before this step. |
| `IN_TRANSIT` | Shipment is on the way. Courier provider and tracking number are required. |
| `DELIVERED` | Shipment delivered. The order becomes `DELIVERED` when all non-cancelled items are delivered. |
| `CANCELLED` | Shipment cancelled. Terminal. |

Allowed moves: `PENDING` -> `READY_FOR_PICKUP`, `DISPATCHED`, `CANCELLED`; `READY_FOR_PICKUP` -> `PICKED_UP`, `CANCELLED`; `PICKED_UP` -> `DELIVERED`; `DISPATCHED` -> `IN_TRANSIT`, `DELIVERED`; `IN_TRANSIT` -> `DELIVERED`. `DELIVERED` and `CANCELLED` are terminal. A bad move returns `409 INVALID_SHIPMENT_TRANSITION`.

**Order cancellation status** (`status` in `CancellationResponse`; order `V4` DB check, `FulfillmentRepository`)

| Value | Meaning |
| --- | --- |
| `COMPLETED` | Cancellation done with no refund to send (`refundAmount` is zero). |
| `REFUND_PENDING` | Refund amount is more than zero. Refund is requested or a refund attempt failed. Use the refund retry endpoint. |
| `REFUNDED` | Payment refund completed. Terminal. |

`cancellationType` is `PARTIAL` or `FULL` (not a status). A full cancellation sets the order status to `CANCELLED`.

**Return status** (`status` in `ReturnSummary` and `ReturnDetail`; support `V3` DB check, `ReturnsRepository`)

| Value | Meaning |
| --- | --- |
| `REQUESTED` | Return created; waiting for pickup or drop-off. |
| `PICKUP_SCHEDULED` | Admin scheduled the return pickup. |
| `INSPECTION_PENDING` | Return marked as received; waiting for inspection. |
| `INSPECTION_PASSED` | Physical inspection outcome was `PASSED`. |
| `INSPECTION_FAILED` | Physical inspection outcome was `FAILED`. |
| `NEEDS_FURTHER_REVIEW` | Inspection needs another review. Admin can inspect again. |
| `APPROVED` | Admin approved the return after passed inspection; a refund record is created. |
| `REJECTED` | Admin rejected the return after inspection. Terminal. |
| `REFUND_PROCESSING` | Refund was sent to the payment service and is still processing. |
| `REFUNDED` | Allowed by the DB check for a completed refund. The current refund action sets `COMPLETED` when the payment refund completes. |
| `COMPLETED` | Refund completed; return finished. Terminal. |
| `CANCELLED` | Buyer cancelled the return before inspection. Terminal. |

- Buyer can cancel only in `REQUESTED`, `PICKUP_SCHEDULED`, or `INSPECTION_PENDING`.
- `ReturnDetail` refund object `status`: `PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`.
- Inspection outcome (`InspectionRequest.outcome`, `inspectionOutcome`): `PASSED`, `FAILED`, `NEEDS_FURTHER_REVIEW`.
- Admin decision (`DecisionRequest.decision`): `APPROVE` or `REJECT`. Approval needs `INSPECTION_PASSED`.

**Warranty claim status** (`status` in `ClaimDetail` and `ClaimSummary`; support `V3` DB check, `WarrantyRepository`)

| Value | Meaning |
| --- | --- |
| `SUBMITTED` | Buyer submitted the claim (default). |
| `UNDER_REVIEW` | Claim is under review by the support team. |
| `INSPECTION_SCHEDULED` | Admin scheduled an inspection or pickup appointment. |
| `INSPECTED` | Admin recorded the inspection result. |
| `APPROVED` | Resolution is `REFUND`; claim is waiting for refund processing. |
| `REJECTED` | Resolution is `REJECTION`. Terminal. |
| `REPAIR_IN_PROGRESS` | Resolution is `REPAIR`; repair work is ongoing. |
| `REPLACED` | Resolution is `REPLACEMENT`; replacement is done. |
| `REFUNDED` | Refund completed. Terminal. |
| `CLOSED` | Admin closed the claim after `REPAIR_IN_PROGRESS`, `REPLACED`, `REFUNDED`, or `REJECTED`. Terminal. |
| `CANCELLED` | Claim cancelled. Terminal. |

- Resolution (`resolution`): `REPAIR`, `REPLACEMENT`, `REFUND`, `REJECTION`.
- Additional charge status (`additionalChargeStatus`): `NOT_REQUIRED` (default), `PENDING`, `PAID`, `WAIVED`. Admin can set `PENDING`, `PAID`, or `WAIVED`. Additional charges apply only to `REJECTION` claims.
- Inspection outcome (`inspectionOutcome`, `InspectionRequest.outcome`): `PASSED`, `FAILED`, `NEEDS_FURTHER_REVIEW`.
- Resolution maps to status: `REPAIR` -> `REPAIR_IN_PROGRESS`; `REPLACEMENT` -> `REPLACED`; `REFUND` -> `APPROVED` (then `REFUNDED` when refund completes); `REJECTION` -> `REJECTED`.

**Selling request status** (`status` in `AdminSummary`, `AdminDetail`, and customer selling responses; `AcquisitionStatus.ALL_STATUSES`)

| Value | Meaning |
| --- | --- |
| `SUBMITTED` | Request submitted; waiting for review. |
| `UNDER_REVIEW` | Team is reviewing the device details. |
| `CONTACT_PENDING` | Team will contact the customer to confirm next steps. |
| `CONTACTED` | Team contacted the customer; visit preference is pending. |
| `VISIT_SCHEDULED` | Customer visit is scheduled. |
| `INSPECTION_IN_PROGRESS` | Device inspection is in progress. |
| `INSPECTION_COMPLETED` | Inspection is complete; team is preparing the offer. |
| `OFFER_MADE` | Final offer sent; waiting for customer decision. |
| `CUSTOMER_ACCEPTED` | Customer accepted the offer; device collection is next. |
| `DEVICE_COLLECTED` | Device collected; payout processing starts next. |
| `PAYMENT_PENDING` | Payout is being processed. |
| `PAYMENT_COMPLETED` | Payout completed; request is ready to complete. |
| `COMPLETED` | Request complete. Terminal. |
| `REJECTED` | Request rejected. Terminal. |
| `CUSTOMER_CANCELLED` | Request cancelled. Terminal. |
| `CUSTOMER_UNAVAILABLE` | Visit not completed because the customer was unavailable. Terminal. |
| `VISIT_RESCHEDULED` | Visit was moved to a new time; returns to `VISIT_SCHEDULED`. |
| `OFFER_DECLINED` | Customer declined the offer. Terminal. |
| `INSPECTION_FAILED` | Device did not pass inspection. Terminal. |
| `PAYMENT_FAILED` | Payout failed; can move back to `PAYMENT_PENDING` for retry. |

Buyer can cancel only in `SUBMITTED`, `UNDER_REVIEW`, `CONTACT_PENDING`, `CONTACTED`, `VISIT_SCHEDULED`, `INSPECTION_IN_PROGRESS`, or `INSPECTION_COMPLETED`. The generic admin status endpoint accepts only `UNDER_REVIEW`, `CONTACT_PENDING`, `CONTACTED`, `CUSTOMER_UNAVAILABLE`, `REJECTED`, `CUSTOMER_CANCELLED`, `INSPECTION_FAILED`, and `COMPLETED` without another workflow action.

**Appointment status**

Store visit appointments and selling request visits (`status` in `AppointmentSummary` and `AppointmentResponse`; operations `V2` DB check, `AppointmentRepository`):

| Value | Meaning |
| --- | --- |
| `SCHEDULED` | Visit booked (default). |
| `COMPLETED` | Visit completed. |
| `CANCELLED` | Visit cancelled. |
| `MISSED` | Customer did not attend the visit. |

Admin can move an appointment only from `SCHEDULED` to `COMPLETED`, `CANCELLED`, or `MISSED`. Reschedule keeps the status as `SCHEDULED` and increases `rescheduleCount`; `RESCHEDULED` appears in appointment history, not in `status`.

Warranty appointments (`warranty_appointments.status` inside `ClaimDetail`; support `V3` DB check):

| Value | Meaning |
| --- | --- |
| `SCHEDULED` | Appointment created for a claim. |
| `COMPLETED` | Appointment done. Recording the claim inspection marks the latest scheduled appointment as `COMPLETED`. |
| `CANCELLED` | Appointment cancelled. |
| `RESCHEDULED` | Appointment moved. |

**Support ticket status** (`status` in `TicketSummary` and `TicketDetail`; support `V2` DB check, `SupportRepository`)

| Value | Meaning |
| --- | --- |
| `OPEN` | New ticket; waiting for support action (default). |
| `IN_PROGRESS` | Support is working on the ticket. A public admin reply moves an `OPEN` ticket to `IN_PROGRESS`. |
| `RESOLVED` | Ticket resolved. Buyer cannot add more messages. |
| `CLOSED` | Ticket closed. Terminal. Buyer and admin cannot add more messages. |

Admin cannot move `OPEN` directly to `CLOSED`; move it to `IN_PROGRESS` or `RESOLVED` first.

**Notification delivery status** (`status` in `DeliveryResponse`; support `V3` DB check, `NotificationDeliveryRepository`)

| Value | Meaning |
| --- | --- |
| `PENDING` | Delivery queued and not sent yet. |
| `RETRY_SCHEDULED` | A send attempt failed; another retry is scheduled. |
| `SENT` | Delivery sent successfully. Manual retry returns `409 DELIVERY_ALREADY_SENT`. |
| `FAILED` | Allowed by the DB check for a failed delivery. The current automatic sender marks failed attempts as `RETRY_SCHEDULED` or `ESCALATED`. |
| `ESCALATED` | Maximum retry attempts reached; the delivery is escalated for admin action. |

### 3.7 Error code reference by area

Use `code` to choose the UI state. Use `message` for the text the user reads. The tables below group
codes by the service area that returns them. Shared gateway and service codes are in section 3.7.1 and
apply to every area. A code can be absent from a table if a later backend version adds it; always keep
a default error state.

**UI rules used in the tables**

- `400`: show the message under the related field or at the top of the form. Keep entered values. If `fieldErrors` is present, show each field error under its field.
- `401`: clear the session and send the user to sign-in with a session-expired message.
- `403`: show an access-denied message and hide the action. Do not retry.
- `404`: show a not-found state and a link back to the list.
- `409`: show the message, refresh the record, and disable the action until the state changes.
- `502`, `503`, `504`: show a temporary service message and a Retry button. Keep form or cart data.

#### 3.7.1 Gateway and shared error codes

| Code | HTTP | When it occurs | UI should show |
| --- | --- | --- | --- |
| `UNAUTHORIZED` | 401 | No Bearer token, expired access token, or invalid signature at the gateway. | Clear the session and open the sign-in screen with a "Session expired" message. |
| `FORBIDDEN` | 403 | The token lacks the required role or permission, or the account is blocked from the action. | Show "You do not have access to this action." Hide the action. Do not retry. |
| `AUTH_TOKEN_REVOKED` | 401 | The access token was revoked by logout, or its `tokenVersion` changed after an account or permission change. | Clear tokens and open the sign-in screen with a "Session ended" message. |
| `RATE_LIMIT_EXCEEDED` | 429 | Too many requests hit a gateway rate-limit policy. Read the `Retry-After` header. | Show "Too many tries. Wait a moment and retry." Disable the submit button until `Retry-After` passes. |
| `SERVICE_UNAVAILABLE` | 503 | The gateway cannot find or reach the target service instance. | Show a temporary service error with a Retry button. Keep form values. |
| `GATEWAY_TIMEOUT` | 504 | The downstream service did not answer before the gateway timeout. | Show "The request took too long. Try again." Keep form values. |
| `DOWNSTREAM_CONNECTION_FAILED` | 503 | The gateway cannot open a connection to the downstream service. | Show a temporary service error with a Retry button. |
| `GATEWAY_INTERNAL_ERROR` | 500 | The gateway hit an unexpected error. | Show a generic error with a Retry button. Do not show technical details. |
| `GATEWAY_<STATUS>` | varies | The gateway received a `ResponseStatusException` and builds a code from the HTTP status, for example `GATEWAY_NOT_FOUND`. | Treat it like a generic HTTP error with the same status. Show a retry or not-found state as fits. |
| `VALIDATION_FAILED` | 400 | Request body, query, or path value fails field validation or has a wrong type. | Show `fieldErrors` under each field and the top-level message above the form. Keep entered values. |
| `REQUEST_REJECTED` | varies | A Spring `ResponseStatusException` is returned by a service (for example, unsupported method or media type). | Show the message in an error banner. Refresh or retry only if the action still fits. |
| `NOT_FOUND` | 404 | Identity service cannot find the requested route or static resource (`NoResourceFoundException`). | Show a not-found page with a link to the dashboard. |
| `FILE_TOO_LARGE` | 413 | An uploaded file is larger than the service limit (operations attachments: 10 MB per file). | Show the file limit and ask for a smaller file. Keep other form values. |
| `INTERNAL_ERROR` | 500 | A service hit an unexpected error that has no specific handler. | Show a generic error with a Retry button. Log `correlationId` for support. Do not show stack details. |
| `INTERNAL_TOKEN_INVALID` | 403 | An internal service-to-service token is wrong. Browser users do not call these routes. | Not a browser flow. Log it for admins. If it reaches the screen, show a generic error. |
| `INVALID_DATE` | 400 | A date or timestamp input is not ISO `yyyy-MM-dd` format. | Show a date-format hint under the date field and keep the value. |
| `CATALOG_SERVICE_ERROR` | 502 | A service call to Catalog failed or returned an invalid response. | Show a temporary service error with a Retry button. |
| `CATALOG_SERVICE_UNAVAILABLE` | 503 | The Catalog service is not reachable. | Show a temporary service error with a Retry button. |
| `INVENTORY_SERVICE_ERROR` | 502 | A service call to Inventory failed or returned an invalid response. | Show a temporary service error with a Retry button. Refresh stock if possible. |
| `INVENTORY_SERVICE_UNAVAILABLE` | 503 | The Inventory service is not reachable. | Show a temporary service error with a Retry button. |
| `ORDER_SERVICE_ERROR` | 502 | A service call to Orders failed or returned an invalid response. | Show a temporary order error with a Retry button. Do not create a duplicate order. |
| `ORDER_SERVICE_UNAVAILABLE` | 503 | The Orders service is not reachable. | Show a temporary order error with a Retry button. Do not create a duplicate order. |
| `PAYMENT_SERVICE_ERROR` | 502 | A service call to Payments failed or returned an invalid response. | Show a temporary payment error with a Retry button. Do not show payment success. |
| `PAYMENT_SERVICE_UNAVAILABLE` | 503 | The Payments service is not reachable. | Show a temporary payment error with a Retry button. Do not show payment success. |
| `PRICING_SERVICE_ERROR` | 502 | A service call to Pricing failed or returned an invalid response. | Show a temporary pricing error with a Retry button. Show no stale price as final. |
| `PRICING_SERVICE_UNAVAILABLE` | 503 | The Pricing service is not reachable. | Show a temporary pricing error with a Retry button. |
| `REFUND_SERVICE_ERROR` | 502 | The Payments service did not return refund details. | Show "Refund is not confirmed yet." Refresh the record before retry. |
| `EXPORT_FAILED` | 500 | PDF report export could not be generated. | Show an export error with a Retry button. Keep report filters. |
| `UPLOAD_FAILED` | 500 | The uploaded file could not be stored. | Show an upload error near the file field. Ask the user to try again. |

#### 3.7.2 Identity and account

Shared codes in section 3.7.1 also apply.

| Code | HTTP | When it occurs | UI should show |
| --- | --- | --- | --- |
| `AUTH_ACCOUNT_DEACTIVATED` | 403 | Account is deactivated. | Show a closed-account screen. Sign out and show support contact. |
| `AUTH_ACCOUNT_LOCKED` | 423 | Too many failed sign-in tries. Try again in 15 minutes or reset your password. | Show the lock message and a password reset link. Disable sign-in for 15 minutes. |
| `AUTH_ACCOUNT_NOT_VERIFIED` | 403 | Sign in before the email OTP is verified. | Open the OTP verification screen and show a resend option. |
| `AUTH_ACCOUNT_SUSPENDED` | 403 | Account is suspended. | Show a blocked-account screen. Sign out and show support contact. Do not retry sign-in. |
| `AUTH_INVALID_CREDENTIALS` | 401 | Email or password is incorrect. | Show "Email or password is incorrect." under the sign-in form. |
| `AUTH_INVALID_REFRESH_TOKEN` | 401 | Invalid refresh token. / Refresh token has expired. / Account not found. | Clear tokens and open the sign-in screen with a session-expired message. |
| `AUTH_OTP_INVALID_OR_EXPIRED` | 400 | OTP challenge is invalid or expired. / OTP challenge has expired. / Invalid OTP code. / OTP challenge has expired or exceeded maximum attempts. / Associated user account not found. | Stay on the OTP screen. Show the message and a resend OTP button. |
| `AUTH_REFRESH_TOKEN_REUSE_DETECTED` | 401 | Refresh token reuse detected. All sessions in this family have been revoked. | Clear tokens, open sign-in, and show the security message. Ask the user to sign in again. |
| `IDENTITY_ADMIN_LOCKOUT_PREVENTED` | 409 | This change would leave no active administrator able to manage role permissions. | Show an admin warning banner. Keep the form values and explain that one active admin is required. |
| `IDENTITY_BREACHED_PASSWORD` | 400 | Password has appeared in a known data breach. Choose a different password. | Show the breach warning under the new-password field and ask for another password. |
| `IDENTITY_DUPLICATE_EMAIL_OR_PHONE` | 409 | A user with this email or phone already exists. / An account with this email already exists. / An account with this phone number already exists. | Show the message under the email/phone field and ask for another value. |
| `IDENTITY_INVALID_ROLE_REQUEST` | 403 | ADMIN role cannot be assigned via self-registration. | Show an access message. Do not offer ADMIN role on self-registration. |
| `IDENTITY_INVALID_STATE_TRANSITION` | 409, 400 | Deactivated accounts cannot be reactivated. / Cannot transition user back to PENDING_VERIFICATION. | Show the account-status message, refresh the customer, and offer only actions valid for the current status. |
| `IDENTITY_PASSWORD_REUSED` | 400 | New password must not reuse a recent password. | Show the message under the new-password field and ask for a different password. |
| `IDENTITY_ROLE_NOT_FOUND` | 404 | Public role is not configured. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `IDENTITY_USER_NOT_FOUND` | 404 | User account not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `IDENTITY_WEAK_PASSWORD` | 400 | Password must be at least 12 characters. / Password must include upper, lower, digit, and symbol. | Show the password rule under the new-password field. |
| `OUTBOX_EVENT_NOT_FOUND` | 404 | Outbox event was not found. | Show an event-not-found state and return to the outbox list. |
| `OUTBOX_EVENT_NOT_REPLAYABLE` | 409 | Only FAILED outbox events can be replayed. | Show the event status. Disable replay and refresh the event. |
| `PERMISSION_NOT_FOUND` | 400 | Request has an unknown permission code. | Highlight the permission row and show the unknown permission code. |
| `ROLE_NOT_FOUND` | 400, 500 | Role was not found or the requested public role is not configured. | Show the error near the role field and refresh the role list. |
| `USER_NOT_FOUND` | 400, 404 | User not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |

#### 3.7.3 Catalog and search

Shared codes in section 3.7.1 also apply.

| Code | HTTP | When it occurs | UI should show |
| --- | --- | --- | --- |
| `ATTRIBUTE_INACTIVE` | 409 | Save a value for an attribute whose `active` flag is false. | Show that the attribute is inactive and disable its actions. |
| `ATTRIBUTE_NOT_FOUND` | 404, 400 | Attribute was not found or the attribute id is unknown. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `INVALID_ATTRIBUTE_VALUE` | 400 | Send a non-numeric value for a `NUMBER` attribute. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVALID_DATA_TYPE` | 400 | Data type must be TEXT, NUMBER or BOOLEAN. | Show the allowed attribute data types (TEXT, NUMBER, BOOLEAN). |
| `INVALID_MEDIA` | 400 | Media belongs to another product. | Show the message near the media picker and refresh the product media list. |
| `INVALID_PRICE` | 400 | Variant price cannot be negative. / Price must be zero or greater. | Show that price must be zero or greater. |
| `INVALID_PRODUCT_TYPE` | 400 | Only NEW and REFURBISHED products can be sold to customers. | Show that only NEW and REFURBISHED products can be sold. |
| `INVALID_RULE_TYPE` | 400 | Unsupported rule type. | Show the supported recommendation rule types. |
| `INVALID_VARIANT` | 400 | Variant belongs to another product. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `MEDIA_NOT_FOUND` | 404 | Product media was not found. | Show the missing-media state and refresh the media list. |
| `PRODUCT_NOT_FOUND` | 404 | Product was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `PRODUCT_UNAVAILABLE` | 409 | Save an inactive product to the wishlist, or use a product that is not available. | Show that the product is inactive. Disable the wishlist and buy actions. |
| `RULE_NOT_FOUND` | 404 | Recommendation rule was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `VARIANT_NOT_FOUND` | 404 | Product variant was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `WISHLIST_ITEM_NOT_FOUND` | 404 | Wishlist item was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |

#### 3.7.4 Inventory and refurbishment

Shared codes in section 3.7.1 also apply.

| Code | HTTP | When it occurs | UI should show |
| --- | --- | --- | --- |
| `CATALOG_PRODUCT_NOT_FOUND` | 404 | Catalog product was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `CATALOG_PRODUCT_REQUIRED` | 400 | A catalog product must be linked before the device can be made available. / A catalog product id is required. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `DUPLICATE_DEVICE_IDENTIFIER` | 409 | An inventory device with this IMEI or serial number already exists. | Show the duplicate/already-processing message and refresh the record. Do not start a second request. |
| `INSUFFICIENT_STOCK` | 409 | Adjust or transfer stock by more than the on-hand or unreserved quantity. | Show the message in the stock form. Refresh the on-hand quantity and limit the amount. |
| `INVALID_CONDITION_FILTER` | 400 | Unknown condition grade. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVALID_CONDITION_GRADE` | 400 | Supplier stock condition grade must be NEW, GRADE_A, GRADE_B, or GRADE_C. / Unknown condition grade. | Show the allowed supplier condition grades. |
| `INVALID_COST` | 400 | Unit cost cannot be negative. / Acquisition cost cannot be negative. | Show that unit cost cannot be negative. |
| `INVALID_CURRENCY` | 400 | Currency must be a 3-letter code. | Show that currency must be a 3-letter code. |
| `INVALID_IMEI` | 400 | IMEI must be 15 digits. | Show that IMEI must contain 15 digits. |
| `INVALID_INVENTORY_MODEL` | 400 | Inventory model must be SERIALIZED or QUANTITY. | Show the two inventory models (SERIALIZED or QUANTITY). |
| `INVALID_LOCATION_TYPE` | 400 | Location type must be WAREHOUSE or STORE. | Show the two location types (WAREHOUSE or STORE). |
| `INVALID_LOW_STOCK_THRESHOLD` | 400 | Low-stock threshold cannot be negative. | Show that the threshold cannot be negative. |
| `INVALID_QUALITY_RESULT` | 400 | Quality check result must be PASS or FAIL. | Show the quality results (PASS or FAIL). |
| `INVALID_QUANTITY` | 400 | Quantity must be between 1 and 500 for each stock item. / Reservation quantity must be between 1 and 10000. / Received quantity must be between 1 and 100000. / Transfer quantity must be greater than zero. | Set the quantity field limits and show the allowed range. |
| `INVALID_REFERENCE_TYPE` | 400 | Reservation reference type must be CHECKOUT or ORDER. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVALID_RESERVATION_EXPIRY` | 400 | Reservation expiry must be in the future. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVALID_SOURCE_FILTER` | 400 | Unknown inventory source type. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVALID_STATUS_FILTER` | 400 | Unknown inventory status. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVALID_STATUS_TRANSITION` | 409 | Record quality checks, start refurbishment, move, or scrap a device in a status that does not allow it. | Show the message and refresh the device. Disable actions that do not fit its status. |
| `INVALID_STOCK_DELTA` | 400 | Stock adjustment delta must be non-zero. | Show that stock adjustment must not be zero. |
| `INVENTORY_DEVICE_NOT_FOUND` | 404 | Inventory device was not found. / No inventory device exists for this selling request. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `INVENTORY_INTAKE_CONFLICT` | 409 | An inventory device with this selling request, IMEI, or serial number already exists. | Show the duplicate/already-processing message and refresh the record. Do not start a second request. |
| `INVENTORY_MODEL_MISMATCH` | 409 | This catalog product is tracked as serialized units and cannot use quantity stock. | Show the message, refresh the record, and disable the action until its state changes. |
| `INVENTORY_PRODUCT_CONFIG_NOT_FOUND` | 404 | No inventory configuration exists for this catalog product. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `LOCATION_NOT_A_STORE` | 409 | Only STORE inventory locations can be mapped to a store. | Show the message, refresh the record, and disable the action until its state changes. |
| `NO_ACTIVE_REFURBISHMENT_TASK` | 409 | No in-progress refurbishment task exists for this device. | Show the message, refresh the record, and disable the action until its state changes. |
| `NO_ACTIVE_WAREHOUSE` | 409 | No active warehouse is configured for inventory intake. | Show the message, refresh the record, and disable the action until its state changes. |
| `QUALITY_CHECK_REQUIRED` | 409 | All recorded quality checks must pass before the device can be approved. | Show the message, refresh the record, and disable the action until its state changes. |
| `REFURBISHMENT_INCOMPLETE` | 409 | Required refurbishment must be completed before the device can be approved. | Show the message, refresh the record, and disable the action until its state changes. |
| `RESERVATION_CONFLICT` | 409 | Reservation changed concurrently. Retry checkout. | Show a stock-changed message, refresh the cart/order, and let the user retry. |
| `RESERVATION_NOT_ACTIVE` | 409 | This reservation reference is no longer active. Start checkout again. / Only an active reservation can be committed. | Show "Checkout expired." Start a new checkout. |
| `RESERVATION_NOT_FOUND` | 404 | Reservation was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `RESERVATION_STOCK_MISMATCH` | 409 | Reserved stock no longer matches the reservation. / Reserved stock is inconsistent. / Reserved device is no longer available for commit. / Reserved device could not be released. | Show a stock-changed message and refresh the cart/order before retry. |
| `SAME_LOCATION` | 400 | Source and destination inventory locations must differ. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `SAME_WAREHOUSE` | 400 | Device is already stored in the requested warehouse. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `STOCK_ITEM_NOT_FOUND` | 404 | Stock item was not found. / No stock item exists for this product, variant and location. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `STOCK_TRANSFER_FAILED` | 409 | Destination stock item could not be created. | Show the message, refresh the record, and disable the action until its state changes. |
| `STORE_ALREADY_MAPPED` | 409 | This store is already mapped to another inventory location. | Show the duplicate/already-processing message and refresh the record. Do not start a second request. |
| `STORE_REFERENCE_NOT_ALLOWED` | 400 | A warehouse cannot be mapped to a store id. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `USED_NOT_CUSTOMER_SELLABLE` | 409 | Used devices cannot be offered as catalog products until approved/refurbished. | Disable customer-sellable listing and show that approval or refurbishment is required first. |
| `WAREHOUSE_CODE_EXISTS` | 409 | A warehouse or store location with this code or store mapping already exists. | Show the duplicate/already-processing message and refresh the record. Do not start a second request. |
| `WAREHOUSE_NOT_FOUND` | 404 | Warehouse was not found. / Active warehouse was not found. / Active inventory location was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |

#### 3.7.5 Pricing, cart and checkout

Shared codes in section 3.7.1 also apply.

| Code | HTTP | When it occurs | UI should show |
| --- | --- | --- | --- |
| `CART_EMPTY` | 400 | Your cart is empty. | Show the empty-cart state with a "Browse products" link. Hide checkout. |
| `CART_ITEM_NOT_FOUND` | 404 | Cart item was not found. | Remove the stale cart line and refresh the cart. |
| `CHECKOUT_IN_PROGRESS` | 409 | A checkout with this idempotency key is already in progress. | Keep the current checkout request. Show "Checkout already in progress." Do not start another one. |
| `COUPON_CODE_EXISTS` | 409 | Coupon code already exists. | Show the message under the coupon code field and ask for another code. |
| `COUPON_INACTIVE` | 409 | Coupon is not active. | Show the message at the coupon field and clear the coupon. |
| `COUPON_MINIMUM_NOT_MET` | 409 | Cart total is below the coupon minimum order amount. | Show the required minimum at the coupon field. Keep the coupon code visible. |
| `COUPON_NOT_ACTIVE` | 409 | Coupon is not valid at this time. | Show the message at the coupon field and clear the coupon. |
| `COUPON_NOT_APPLICABLE` | 409 | Coupon is not applicable to items in your cart. | Show the message at the coupon field and keep the cart items. |
| `COUPON_NOT_FOUND` | 404 | Coupon was not found. / Coupon code was not found. | Show "Coupon not found." at the coupon field. |
| `COUPON_USAGE_LIMIT_REACHED` | 409 | Coupon usage limit has been reached. | Show the limit message and clear the coupon. |
| `COUPON_USER_LIMIT_REACHED` | 409 | Coupon usage limit for this account has been reached. | Show the per-account limit message and clear the coupon. |
| `GST_CONFIGURATION_NOT_FOUND` | 404, 409 | Tax configuration was not found, or no GST configuration exists for the product. | Show that GST details are not configured and block checkout or invoice creation. Do not show a tax-free total. |
| `INSUFFICIENT_STOCK` | 409 | Requested cart quantity is more than the available stock. | Show the message on the cart or stock line. Refresh stock and limit the quantity. |
| `INVALID_FULFILLMENT_MODE` | 400 | Fulfillment mode must be DELIVERY or PICKUP. | Show the fulfillment modes (DELIVERY or PICKUP). |
| `INVALID_QUANTITY` | 400 | Quantity must be between 1 and 20. | Set the quantity field limits and show the allowed range. |
| `INVENTORY_RESERVATION_REJECTED` | 400 | Inventory service rejected the reservation request. | Show a cart refresh prompt. Reload availability and let the user retry checkout. |
| `PRODUCT_NOT_FOUND` | 404 | Product was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `PRODUCT_UNAVAILABLE` | 409 | Product is not available for purchase. | Show the message on the item. Refresh the item and disable purchase or checkout. |
| `PROMOTION_NOT_FOUND` | 404 | Promotion rule was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `SHIPPING_NOT_SERVICEABLE` | 409 | Shipping is not serviceable for the supplied address. | Show the message under the address fields. Ask for another address or fulfillment mode. |
| `SHIPPING_RATE_NOT_FOUND` | 404 | Shipping rate was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `SHIPPING_ZONE_NOT_FOUND` | 404 | Shipping zone was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `TAX_CONFIGURATION_NOT_FOUND` | 404, 409 | Tax configuration was not found, or no GST configuration exists for the product. | Show that tax details are not configured and block checkout. Do not show a tax-free total. |

#### 3.7.6 Orders, fulfillment and invoices

Shared codes in section 3.7.1 also apply.

| Code | HTTP | When it occurs | UI should show |
| --- | --- | --- | --- |
| `CANCELLATION_NOT_FOUND` | 404 | Cancellation was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `CANCEL_NOT_ALLOWED` | 409 | Partial cancellation is allowed only before dispatch. / Order items cannot be cancelled after dispatch. | Disable partial cancellation after dispatch and show the reason. |
| `CANCEL_QUANTITY_EXCEEDED` | 409 | Cancellation quantity exceeds the remaining cancellable quantity. | Limit cancellation quantity to the remaining cancellable quantity. |
| `CREDIT_NOTE_EXCEEDS_INVOICE` | 409 | Credit note amount exceeds the remaining invoice value. | Show the remaining invoice value next to the credit-note amount. |
| `DISCOUNT_EXCEEDS_SUBTOTAL` | 400 | Discount cannot exceed the order subtotal. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `GST_CONFIGURATION_NOT_FOUND` | 409 | Tax configuration was not found, or no GST configuration exists for the product. | Show that GST details are not configured and block checkout or invoice creation. Do not show a tax-free total. |
| `HSN_MISSING` | 409 | Issue an invoice for an order item that has no HSN/SAC code. | Highlight the order item that needs an HSN/SAC code before invoice creation. |
| `IDEMPOTENCY_KEY_REUSED` | 409 | Idempotency key was already used with a different order request. | Show the message and refresh the record. Do not reuse the key for a different request. |
| `INVALID_ORDER_TRANSITION` | 409 | Create a shipment or change an order when its status does not allow it. | Show the message, refresh the record, and disable the action until its state changes. |
| `INVALID_SHIPMENT_STATUS` | 400 | Unsupported shipment status. | Show the message in the order/shipment/invoice panel. Refresh the record and disable the action until its state fits. |
| `INVALID_SHIPMENT_TRANSITION` | 409 | Move a shipment to a status that is not the next allowed step. | Show the message in the order/shipment/invoice panel. Refresh the record and disable the action until its state fits. |
| `INVALID_TARGET_STATUS` | 400 | Send an order target status outside `CONFIRMED`, `PACKED`, `SHIPPED`, `DELIVERED`, `CANCELLED`. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVOICE_ALREADY_EXISTS` | 409 | A GST invoice already exists for this order. | Open the existing invoice and hide the create-invoice action. |
| `INVOICE_HAS_NOTES` | 409 | Invoice cannot be cancelled after credit or debit notes were issued. | Disable invoice cancel and show that notes already exist. |
| `INVOICE_ITEMS_MISSING` | 409 | Order has no invoice items. | Disable invoice creation and show that the order has no invoice items. |
| `INVOICE_NOT_ACTIVE` | 409 | Issue a credit or debit note for an invoice that is not `ISSUED`. | Disable note actions and show that the invoice is not active. |
| `INVOICE_NOT_ALLOWED` | 409 | Issue an invoice for an order in status `PENDING_PAYMENT` or `CANCELLED`. | Disable invoice creation and show the order status. |
| `INVOICE_NOT_FOUND` | 404 | Invoice was not found. | Show the message in the order/shipment/invoice panel. Refresh the record and disable the action until its state fits. |
| `ORDER_IN_PROGRESS` | 409 | Order creation with this idempotency key is already in progress. | Keep the current order request. Show "Order already in progress." Do not resubmit. |
| `ORDER_ITEM_NOT_FOUND` | 404 | Order item was not found in this order. | Show the message in the order/shipment/invoice panel. Refresh the record and disable the action until its state fits. |
| `ORDER_NOT_FOUND` | 404 | Order was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `REFUND_PAYMENT_NOT_FOUND` | 409 | No refundable payment was found for the order. | Show the message in the return/refund section, refresh the record, and disable actions that do not fit its status. |
| `RESERVATION_CONFLICT` | 409 | Inventory reservation could not be committed for this order. / Inventory reservation could not be released for this order. | Show a stock-changed message, refresh the cart/order, and let the user retry. |
| `SHIPMENT_NOT_FOUND` | 404 | Shipment was not found. | Show the message in the order/shipment/invoice panel. Refresh the record and disable the action until its state fits. |
| `SHIPMENT_QUANTITY_EXCEEDED` | 409 | Shipment quantity exceeds the remaining unshipped quantity. | Limit shipment quantity to the remaining unshipped quantity. |
| `SHIPPING_CHARGE_CONFLICT` | 409 | Shipment shipping fee cannot exceed the order shipping fee. | Show that shipment fee cannot exceed the order shipping fee. |
| `TAX_SPLIT_MISMATCH` | 400 | CGST, SGST and IGST must add up to the total tax amount. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `TOTAL_MISMATCH` | 400 | Order subtotal does not match item totals. / Order total does not match item totals. | Show the message under the related field or at the top of the form. Keep the entered values. |

#### 3.7.7 Payments and refunds

Shared codes in section 3.7.1 also apply.

| Code | HTTP | When it occurs | UI should show |
| --- | --- | --- | --- |
| `GATEWAY_PAYMENT_MISSING` | 409 | Payment has no gateway payment reference; cannot process online refund. | Disable online refund and show that this payment has no gateway reference. |
| `IDEMPOTENCY_KEY_REUSED` | 409 | Idempotency key was already used for another order. | Show the message and refresh the record. Do not reuse the key for a different request. |
| `INVALID_PAYMENT_METHOD` | 400 | Send a payment or payout method outside the allowed methods. | Show the allowed payment or payout methods in the select and keep entered values. |
| `INVALID_PAYMENT_OUTCOME` | 400 | Send an outcome outside `COMPLETED` or `FAILED`. | Show the two allowed outcomes (COMPLETED or FAILED). |
| `INVALID_PAYMENT_TYPE` | 400 | Type must be PURCHASE or SELLING. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVALID_REFUND_STATUS` | 400 | Refund status must be PROCESSING, COMPLETED or FAILED. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `NOT_ONLINE_PAYMENT` | 409 | COD payments do not require verification. | Hide verification for COD and show the COD status. |
| `ORDER_ALREADY_PAID` | 409 | An active or completed payment already exists for this order. | Show the existing payment status and open the order instead of paying again. |
| `ORDER_CANCELLATION_FAILED` | 502 | Payment failure could not cancel the order. | Show a temporary service error with a Retry button. Keep the form values. |
| `ORDER_CONFIRMATION_FAILED` | 502 | Payment could not be confirmed against the order. | Show a temporary service error with a Retry button. Keep the form values. |
| `ORDER_NOT_FOUND` | 404 | Order was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `ORDER_NOT_PAYABLE` | 409 | Order is not awaiting payment. | Refresh the order. Show that payment is not open for this order. |
| `PAYMENT_AMOUNT_MISMATCH` | 400 | The gateway payment amount does not match the order amount. | Show "Payment details do not match this order." Do not confirm payment; ask support to check. |
| `PAYMENT_CURRENCY_MISMATCH` | 400 | The gateway payment currency does not match the payment currency. | Show "Payment details do not match this order." Do not confirm payment; ask support to check. |
| `PAYMENT_FAILED` | 409 | Payment has already failed. | Show the payment as failed. Allow a new payment only if the order is still payable. |
| `PAYMENT_GATEWAY_AUTH_FAILED` | 502 | Payment gateway rejected the configured credentials. | Show "Online payment is not available right now." Keep the order and offer another payment method. |
| `PAYMENT_GATEWAY_ERROR` | 502 | Payment gateway did not return an order reference. / Payment gateway did not return a refund reference. / Payment gateway did not return payment details. | Show "Online payment could not start." Offer retry or another payment method. |
| `PAYMENT_GATEWAY_MISMATCH` | 409 | The verified gateway payment id does not match the payment record. | Show "Payment details do not match this order." Do not confirm payment; ask support to check. |
| `PAYMENT_GATEWAY_NOT_CONFIGURED` | 503 | Online payment gateway credentials are not configured. | Show "Online payment is not available right now." Hide online payment and offer COD if safe. |
| `PAYMENT_GATEWAY_ORDER_MISMATCH` | 400 | The gateway payment does not belong to this gateway order. | Show "Payment details do not match this order." Do not confirm payment; ask support to check. |
| `PAYMENT_GATEWAY_REJECTED` | 502 | The payment gateway rejects the request to create an order or a refund. | Show "Payment could not be started." Keep the order and allow another try. |
| `PAYMENT_GATEWAY_UNAVAILABLE` | 503 | Payment gateway is currently unavailable. | Show a temporary payment error with a Retry button. Keep the order details. |
| `PAYMENT_NOT_CAPTURED` | 409 | The gateway payment is authorized but not captured, or not captured at all. | Show "Payment is not complete yet." Reload the payment and wait before retrying verification. Do not mark the order paid. |
| `PAYMENT_NOT_FOUND` | 404 | No refundable payment was found for the order. / Payment was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `PAYMENT_NOT_REFUNDABLE` | 409 | Only successful payments can be refunded. | Hide or disable refund and show the payment status. |
| `PAYMENT_NOT_VERIFIABLE` | 409 | Verify a payment that is not in `PROCESSING` or `PAID_PENDING_CONFIRMATION`. | Show the message, refresh the record, and disable the action until its state changes. |
| `PAYMENT_ORDER_MISMATCH` | 400 | Payment does not belong to this gateway order. | Show "Payment details do not match this order." Do not confirm payment; ask support to check. |
| `PAYMENT_SIGNATURE_INVALID` | 400 | Payment signature verification failed. | Show "Payment verification failed." Do not mark the order paid; ask the user to refresh or contact support. |
| `PAYMENT_WEBHOOK_NOT_CONFIGURED` | 503 | Payment webhook secret is not configured. | Webhook or server-only event. Do not call from the browser; log it for admins and show a generic error if it reaches the screen. |
| `REFUND_EXCEEDS_BALANCE` | 409 | Refund amount is more than the remaining refundable balance. | Show the remaining refundable amount next to the amount field. |
| `REFUND_NOT_FOUND` | 404 | Process a return refund when no refund record exists. | Show the missing refund state and refresh the return. |
| `SIGNATURE_CALCULATION_FAILED` | 500 | Unable to calculate payment signature. | Webhook or server-only event. Do not call from the browser; log it for admins and show a generic error if it reaches the screen. |
| `WEBHOOK_EVENT_ID_MISSING` | 400 | Webhook event id is missing. | Webhook or server-only event. Do not call from the browser; log it for admins and show a generic error if it reaches the screen. |
| `WEBHOOK_EVENT_INVALID` | 400 | Webhook event type is missing. | Webhook or server-only event. Do not call from the browser; log it for admins and show a generic error if it reaches the screen. |
| `WEBHOOK_PAYLOAD_INVALID` | 400 | Webhook payload is invalid. | Webhook or server-only event. Do not call from the browser; log it for admins and show a generic error if it reaches the screen. |
| `WEBHOOK_SIGNATURE_INVALID` | 401 | Webhook signature verification failed. | Webhook or server-only event. Do not call from the browser; log it for admins and show a generic error if it reaches the screen. |

#### 3.7.8 Operations: selling requests, stores, appointments, marketplace, content, procurement, shipping

Shared codes in section 3.7.1 also apply.

| Code | HTTP | When it occurs | UI should show |
| --- | --- | --- | --- |
| `APPOINTMENT_NOT_FOUND` | 404 | Appointment was not found. | Show appointment-not-found and return to the appointment list. |
| `APPOINTMENT_NOT_RESCHEDULABLE` | 409 | Only scheduled appointments can be rescheduled. | Disable reschedule and show that only scheduled appointments can move. |
| `ATTACHMENT_NOT_ALLOWED` | 409 | Upload an attachment after the selling request left the editable upload stages. | Show the message near the upload/export control. Keep the form and let the user pick another file. |
| `ATTACHMENT_NOT_FOUND` | 404 | Attachment was not found. | Remove the stale attachment row and refresh the list. |
| `BANNER_MEDIA_NOT_PUBLIC` | 409 | Use media with `visibility=PRIVATE` for a homepage banner. | Show the message near the media picker and offer only public media. |
| `BANNER_NOT_FOUND` | 404 | Banner was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `CAMPAIGN_NOT_FOUND` | 404 | Campaign was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `CHECKLIST_INACTIVE` | 409 | Use an inspection checklist whose `active` flag is false. | Disable the inspection form and show that the checklist is not active. |
| `CHECKLIST_NOT_FOUND` | 404 | Inspection checklist was not found. / No active inspection checklist exists for this category. | Show the message in the checklist editor or inspection form and highlight the affected item. |
| `CHECKLIST_RESPONSE_REQUIRED` | 400 | Submit an inspection without an answer for a required checklist item. | Highlight the required checklist item and block submit. |
| `COURIER_CODE_EXISTS` | 409 | Courier provider code already exists. | Show the duplicate/already-processing message and refresh the record. Do not start a second request. |
| `COURIER_PROVIDER_INACTIVE` | 409 | Override or select a courier provider that is not active. | Show that the record is inactive and disable actions for it. Refresh the list. |
| `COURIER_PROVIDER_NOT_FOUND` | 404 | Courier provider was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `COURIER_REGION_NOT_FOUND` | 404 | Courier service region was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `CUSTOMER_APPOINTMENT_CONFLICT` | 409 | You already have another visit scheduled at this time. | Show the message under the slot and keep the current appointment. |
| `DEDICATED_ACTION_REQUIRED` | 400 | Set a selling request status that needs its own workflow action. | Show the message and point to the dedicated workflow action. Do not retry this button. |
| `DUPLICATE_CHECKLIST_ITEM` | 400 | Create a checklist that has duplicate item keys. | Highlight the duplicate item key and ask for a unique key. |
| `FILE_NOT_FOUND` | 404 | Attachment file was not found. | Show that the attachment file is missing and refresh the list. |
| `FILE_REQUIRED` | 400 | Please select a file to upload. | Show the file picker error and ask the user to select a file. |
| `HOMEPAGE_SECTION_NOT_FOUND` | 404 | Homepage section was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `IDEMPOTENCY_KEY_REUSED` | 409 | Idempotency key was already used for another purchase order. | Show the message and refresh the record. Do not reuse the key for a different request. |
| `INSPECTION_NOT_FOUND` | 404 | Acquisition inspection was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `INVALID_APPOINTMENT_STATUS` | 400 | Send an appointment status outside `SCHEDULED`, `COMPLETED`, `CANCELLED`, `MISSED`. | Show the allowed appointment statuses in the status select. |
| `INVALID_APPOINTMENT_TRANSITION` | 409 | Move an appointment from a status other than `SCHEDULED`. | Refresh the appointment and disable status actions for non-SCHEDULED appointments. |
| `INVALID_ATTACHMENT_TYPE` | 400 | Acquisition submissions accept product photos only; documents and identity files are not accepted. | Show that only product photos are accepted for acquisition submissions. |
| `INVALID_CAPACITY` | 400 | Slot capacity must be positive. | Show that slot capacity must be positive. |
| `INVALID_CHECKLIST_RESPONSE` | 400 | Submit an answer that does not match the checklist item type or options. | Highlight the checklist item and show the expected answer format. |
| `INVALID_EMAIL` | 400 | Email address is not valid. | Show an email-format error under the email field. |
| `INVALID_FILE` | 400 | Send an upload path that is not valid. | Show the message near the upload/export control. Keep the form and let the user pick another file. |
| `INVALID_INSPECTION_OUTCOME` | 400 | Outcome must be PASSED, FAILED or NEEDS_FURTHER_REVIEW. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVALID_INSPECTION_RESULT` | 400 | Inspection result must be PASSED or FAILED. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVALID_PAYMENT_METHOD` | 400 | Send a payment or payout method outside the allowed methods. | Show the allowed payment or payout methods in the select and keep entered values. |
| `INVALID_PAYMENT_OUTCOME` | 400 | Send an outcome outside `COMPLETED` or `FAILED`. | Show the two allowed outcomes (COMPLETED or FAILED). |
| `INVALID_PHONE` | 400 | Phone number is not valid. | Show a phone-format error under the phone field. |
| `INVALID_PO_TRANSITION` | 409 | Approve a purchase order that is not `DRAFT`. | Disable approve and show that only DRAFT purchase orders can be approved. |
| `INVALID_PURCHASE_YEAR` | 400 | Purchase year is not valid. | Show a valid purchase-year range under the field. |
| `INVALID_RESPONSE_TYPE` | 400 | Response type must be BOOLEAN, TEXT, NUMBER or SELECT. | Show BOOLEAN, TEXT, NUMBER and SELECT as the response types. |
| `INVALID_SECTION_TYPE` | 400 | Unsupported homepage section type. | Show the allowed homepage section types. |
| `INVALID_SLOT_DURATION` | 400 | Slot duration must be positive. | Show that slot duration must be positive. |
| `INVALID_STATUS_TRANSITION` | 409 | Cancel or move a selling request, or run a visit, inspection, collection, payout, or payment step, in a status that does not allow it. | Show the message and refresh the selling request. Hide actions not valid for its status. |
| `INVALID_STORE_HOURS` | 400 | Closing time must be after opening time. | Show that closing time must be after opening time. |
| `INVALID_TIMESTAMP` | 400 | Timestamp must use ISO-8601 format. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVALID_TRACKING_SOURCE` | 400 | Send a tracking source outside the allowed courier tracking sources. | Show the allowed tracking sources. |
| `INVALID_TRACKING_STATUS` | 400 | Send a tracking event status outside the allowed tracking values. | Show the allowed tracking statuses. |
| `INVALID_VISIBILITY` | 400 | Send a visibility value outside the allowed values for the field. | Show the allowed visibility values for that field. |
| `INVALID_VISIT_DURATION` | 400 | Visit duration must be between 15 minutes and 8 hours. | Show the 15-minute to 8-hour rule next to the time fields. |
| `INVALID_VISIT_TIME` | 400 | Send a visit whose end time is not after its start time. | Show the time error next to the end-time field. |
| `INVALID_VISIT_TYPE` | 400 | Send a visit type outside `HOME_VISIT` or `STORE_VISIT`. | Show the visit type options next to the visit type field. |
| `INVENTORY_INTAKE_ALREADY_CREATED` | 409 | Inventory entry was already recorded for this acquisition. | Show the duplicate/already-processing message and refresh the record. Do not start a second request. |
| `MEDIA_ACCESS_DENIED` | 403 | You do not have access to this private media asset. | Show an access message for this private file. Do not retry. |
| `MEDIA_NOT_FOUND` | 404 | Media asset was not found. | Show the missing-media state and refresh the media list. |
| `MEDIA_REFERENCED` | 409 | Delete media that is still used by a product, banner, section, or campaign. | Show the message and list where the media is used. Allow delete only after unlink. |
| `NO_COURIER_AVAILABLE` | 409 | No courier provider serves the supplied destination. | Show that no courier serves this destination and ask for another address or pickup. |
| `OFFER_AMOUNT_MISSING` | 409 | Record a selling payment before an offer amount is accepted. | Show the message, refresh the record, and disable the action until its state changes. |
| `OFFER_NOT_FOUND` | 404 | Offer was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `OUTSIDE_STORE_HOURS` | 409 | Selected time is outside the store's working hours. | Show the message under the time field and show the store working hours. |
| `PAYMENT_FAILED` | 409 | Failed payment cannot be reconciled. | Show the failed payment status. Disable reconcile and refresh the supplier payment. |
| `PAYMENT_REJECTED` | 400 | Selling payment details were rejected. Check the amount and payout method. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `PO_HAS_RECEIPTS` | 409 | Cancel a purchase order that already has received quantities. | Disable cancel and show that received purchase orders cannot be cancelled. |
| `PO_NOT_RECEIVABLE` | 409 | Receive a purchase order that is not `APPROVED` or `PARTIALLY_RECEIVED`. | Disable receive and show the current purchase order status. |
| `PURCHASE_ORDER_NOT_FOUND` | 404 | Purchase order was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `RECEIPT_IN_PROGRESS` | 409 | This receipt is already being processed. | Show the duplicate/already-processing message and refresh the record. Do not start a second request. |
| `RECEIPT_NOT_FOUND` | 404 | Purchase order receipt was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `RECEIPT_QUANTITY_EXCEEDED` | 409 | Receipt quantity exceeds the remaining ordered quantity. | Limit receipt quantity to the remaining ordered quantity. |
| `REPAIR_ESTIMATE_UNAVAILABLE` | 400 | Approve a repair estimate that is not waiting for customer approval. | Show the message on the repair form or booking. Refresh the booking and keep the entered values. |
| `REPAIR_INVALID` | 400 | Fill all repair booking details. | Show the message on the repair form or booking. Refresh the booking and keep the entered values. |
| `REPAIR_INVALID_STATUS` | 400 | Unsupported repair status. | Show the message on the repair form or booking. Refresh the booking and keep the entered values. |
| `REPAIR_NOT_FOUND` | 404 | Booking not found. | Show the message on the repair form or booking. Refresh the booking and keep the entered values. |
| `SECTION_ITEM_NOT_FOUND` | 404 | Section item was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `SELLING_REQUEST_NOT_FOUND` | 404 | Selling request was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `SLOT_UNAVAILABLE` | 409 | The selected store slot is fully booked. Please choose another time. / A home visit is already scheduled in this area at the selected time. Please choose another slot. | Show the message under the date/time field and ask the user to pick another slot. |
| `STORE_CLOSED` | 409 | The selected store is closed on this day. | Show the message under the date/store field and ask for another date. |
| `STORE_NOT_FOUND` | 404 | Store was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `STORE_UNAVAILABLE` | 409 | Selected store is not available. | Show the message at the store field and refresh the store list. |
| `SUPPLIER_CODE_EXISTS` | 409 | Supplier code already exists. | Show the duplicate/already-processing message and refresh the record. Do not start a second request. |
| `SUPPLIER_INACTIVE` | 409 | Supplier is not active. | Show that the record is inactive and disable actions for it. Refresh the list. |
| `SUPPLIER_MISMATCH` | 400 | Purchase order does not belong to the selected supplier. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `SUPPLIER_NOT_FOUND` | 404 | Supplier was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `SUPPLIER_PAYMENT_NOT_FOUND` | 404 | Supplier payment was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `UNSUPPORTED_FILE_TYPE` | 400 | Only JPEG, PNG and WebP product photos are accepted. | Show the accepted image types (JPEG, PNG, WebP) and keep the picker open. |
| `VISIT_TIME_IN_PAST` | 400 | Preferred visit time must be in the future. | Show that the visit time must be in the future and focus the date field. |
| `WEBHOOK_UNAUTHORIZED` | 401 | Invalid shipping webhook token. | Webhook or server-only event. Do not call from the browser; log it for admins and show a generic error if it reaches the screen. |

#### 3.7.9 Support, returns, warranty and notifications

Shared codes in section 3.7.1 also apply.

| Code | HTTP | When it occurs | UI should show |
| --- | --- | --- | --- |
| `ADDITIONAL_CHARGE_NOT_ALLOWED` | 400, 409 | Additional charges are not allowed for approved warranty claims. / Additional charges are only allowed for rejected claims. / Additional charges cannot be applied to approved claims. | Hide the additional-charge control for approved claims and show the message. |
| `ADDITIONAL_CHARGE_NOT_REQUIRED` | 409 | Claim does not have an additional charge. | Hide or disable the additional-charge action and show the message. |
| `CLAIM_NOT_CLOSABLE` | 409 | Close a claim that is not in a closable status. | Disable close and show the current claim status. |
| `DELIVERY_ALREADY_SENT` | 409 | Notification was already delivered. | Show the sent status. Disable retry and refresh the delivery log. |
| `DELIVERY_NOT_FOUND` | 404 | Notification delivery was not found. | Show a delivery-not-found state and return to the delivery log. |
| `ENTITLEMENT_EXISTS` | 409 | Warranty entitlement already exists for this order item. | Show the existing entitlement and do not create a duplicate. |
| `ENTITLEMENT_NOT_FOUND` | 404 | Warranty entitlement was not found. | Show the message in the warranty section and refresh the claim. Disable actions that do not fit its status. |
| `FULL_RETURN_NOT_ALLOWED` | 409 | Request a full return when the active policy allows partial returns only. | Show the policy message and let the user choose items for a partial return. |
| `INSPECTION_REQUIRED` | 409 | Approve a return before its physical inspection passed. | Disable approval and show that inspection must pass first. |
| `INVALID_APPOINTMENT_MODE` | 400 | Mode must be HOME_COURIER_PICKUP, STORE_HANDOVER or INSPECTION. | Show HOME_COURIER_PICKUP, STORE_HANDOVER and INSPECTION as the mode values. |
| `INVALID_CHANNEL` | 400 | Channel must be EMAIL, SMS or IN_APP. | Show EMAIL, SMS and IN_APP as the channel values. |
| `INVALID_CHARGE_STATUS` | 400 | Additional charge status must be PENDING, PAID or WAIVED. | Show the allowed charge statuses next to the control. |
| `INVALID_CLAIM_TRANSITION` | 409 | Inspect a warranty claim in a status that is not open for inspection. | Refresh the claim and hide the inspection action for this status. |
| `INVALID_INSPECTION_OUTCOME` | 400 | Outcome must be PASSED, FAILED or NEEDS_FURTHER_REVIEW. | Show the message under the related field or at the top of the form. Keep the entered values. |
| `INVALID_RESOLUTION` | 400 | Resolution must be REPAIR, REPLACEMENT, REFUND or REJECTION. | Show the allowed resolutions next to the resolution select. |
| `INVALID_RETURN_DECISION` | 400 | Send a return decision outside `APPROVE` or `REJECT`. | Show the allowed decisions (APPROVE or REJECT). |
| `INVALID_RETURN_METHOD` | 400 | Send a return method outside `STORE_HANDOVER` or `HOME_PICKUP`. | Show the allowed return methods next to the method field. |
| `INVALID_RETURN_QUANTITY` | 400 | Request a return for more units than the customer ordered. | Limit the quantity field to the ordered quantity. |
| `INVALID_RETURN_TRANSITION` | 409 | Schedule pickup, mark received, inspect, or decide a return in a status that does not allow it. | Refresh the return and disable actions that do not fit its status. |
| `INVALID_STATUS` | 400 | Unsupported delivery status. | Show the allowed delivery statuses in the filter or status field. |
| `INVALID_TICKET_CATEGORY` | 400 | Category must be ORDER, PAYMENT, SELLING, ACCOUNT, PRODUCT or OTHER. | Highlight the category select and show the allowed categories. |
| `INVALID_TICKET_STATUS` | 400 | Status must be OPEN, IN_PROGRESS, RESOLVED or CLOSED. | Highlight the status select and show the four allowed values. |
| `INVALID_TICKET_TRANSITION` | 409 | Move the ticket to IN_PROGRESS or RESOLVED before closing it. | Show the message and disable the Close action until the ticket is IN_PROGRESS or RESOLVED. |
| `OPEN_WARRANTY_CLAIM_EXISTS` | 409 | An open warranty claim already exists for this entitlement. | Show the existing claim link and block a second claim for the entitlement. |
| `ORDER_ITEM_NOT_FOUND` | 404 | Order item was not found in this order. | Show the message in the order/shipment/invoice panel. Refresh the record and disable the action until its state fits. |
| `ORDER_NOT_FOUND` | 404 | Order was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `PARTIAL_RETURN_NOT_ALLOWED` | 409 | Request a partial return when the active policy allows full returns only. | Show the policy message and select the full return option. |
| `PAYMENT_NOT_FOUND` | 404 | No refundable payment was found for the order. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `REFUND_ALREADY_COMPLETED` | 409 | Reject a return after its refund completed. | Disable the action. Show that the refund is already complete. |
| `REFUND_AMOUNT_REQUIRED` | 409 | Create a return refund with zero amount. | Show that the refund amount must be more than zero. |
| `REFUND_CONFLICT` | 409 | Refund could not be created due to a payment state conflict. | Show the refund conflict, refresh the return/payment, and do not retry automatically. |
| `REFUND_NOT_FOUND` | 409 | Process a return refund when no refund record exists. | Show the missing refund state and refresh the return. |
| `REFUND_NOT_READY` | 409 | Process a refund before the return is `APPROVED`. | Disable the refund action until the return is approved. |
| `RETURN_NOT_ALLOWED` | 409 | Returns can be requested only after delivery. | Hide the return action and show that returns start after delivery. |
| `RETURN_NOT_CANCELLABLE` | 409 | Cancel a return after inspection started or after it reached a terminal status. | Hide the cancel action and show the current return status. |
| `RETURN_NOT_FOUND` | 404 | Return was not found. | Show the message in the return/refund section, refresh the record, and disable actions that do not fit its status. |
| `RETURN_POLICY_NOT_FOUND` | 404, 409 | Return policy was not found. / No return policy is effective for this category and date. / No return policy was effective on the order date for the item category. | Show that no return policy covers this item or date and hide the return form. |
| `RETURN_QUANTITY_EXCEEDED` | 409 | Return quantity exceeds the remaining returnable quantity. | Limit the quantity field to the remaining returnable quantity. |
| `RETURN_WINDOW_EXPIRED` | 409 | The return window for this item has expired. | Disable the return form and show that the return window is closed. |
| `TEMPLATE_EXISTS` | 409 | A template with this key and channel already exists. | Show the duplicate/already-processing message and refresh the record. Do not start a second request. |
| `TEMPLATE_NOT_FOUND` | 404 | Notification template was not found. | Show a not-found state for this item with a link back to the list. Refresh stale data. |
| `TICKET_CLOSED` | 409 | This ticket is already resolved or closed. / Closed tickets cannot receive messages. | Disable the message box and status action. Show that the ticket is resolved or closed. |
| `TICKET_NOT_FOUND` | 404 | Support ticket was not found. | Show the message in the support ticket panel and refresh the ticket. |
| `WARRANTY_CLAIM_NOT_FOUND` | 404 | Warranty claim was not found. | Show the message in the warranty section and refresh the claim. Disable actions that do not fit its status. |
| `WARRANTY_EXPIRED` | 409 | Warranty entitlement has expired. | Show that the warranty has expired and hide the claim form. |
| `WARRANTY_POLICY_NOT_FOUND` | 404, 409 | Warranty policy was not found. / No warranty policy is effective for this category and date. / No warranty policy was effective on the purchase date. | Show that no warranty policy covers this item or date and hide the claim form. |

#### 3.7.10 Reporting

Shared codes in section 3.7.1 also apply.

| Code | HTTP | When it occurs | UI should show |
| --- | --- | --- | --- |
| `INVALID_EXPORT_FORMAT` | 400 | Request a report export with a format other than `pdf` or `xlsx`. | Show PDF and XLSX as the only export formats. |
| `INVALID_REPORT_TYPE` | 400 | Request a report type outside the supported report list. | Show the supported report types in the report select. |

---

## 4. Endpoint reference — buyer and public

Legend: Auth = No (public), Buyer (needs `ROLE_BUYER`), User (any signed-in user), Admin (needs `ROLE_ADMIN` and a permission).

### 4.1 Identity and account

| Method | Path | Auth | Purpose / request | Response |
| --- | --- | --- | --- | --- |
| POST | `/auth/register` | No | Create buyer/seller account. Body: `RegisterRequest` | `RegisterResponse` |
| POST | `/auth/otp/request` | No | Send OTP. Body: `{ target, channel: EMAIL\|SMS, purpose: REGISTRATION\|LOGIN\|PASSWORD_RESET }` | `OtpRequestResponse` (includes `devCode` in dev) |
| POST | `/auth/otp/verify` | No | Verify OTP and activate. Body: `{ target, purpose, otpCode, deviceInfo? }` | `AuthTokenResponse` |
| POST | `/auth/login` | No | Sign in. Body: `{ identifier, password, deviceInfo? }` | `AuthTokenResponse` |
| POST | `/auth/token/refresh` | No | Rotate tokens. Body: `{ refreshToken }` | `AuthTokenResponse` |
| POST | `/auth/logout` | User | Revoke session. Body: `{ refreshToken?, revokeAllSessions? }` | `204` |
| POST | `/auth/password-reset/request` | No | Send reset OTP. Body: `{ email }` | `OtpRequestResponse` |
| POST | `/auth/password-reset/confirm` | No | Reset password. Body: `{ target, otpCode, newPassword }` | `204` |
| GET | `/auth/.well-known/jwks.json` | No | Public keys (for services, not for UI) | JWKS |
| GET | `/users/me` | User | Current profile | `UserProfileResponse` |
| PUT | `/users/me` | User | Update name/phone. Body: `{ fullName, phone }` | `UserProfileResponse` |

`UserProfileResponse`: `userId, fullName, email, phone, accountStatus, isInternalStaff, roles[], permissions[{code, locationScope}], createdAt`.

### 4.2 Catalog, search, recommendations

| Method | Path | Auth | Query / body | Response |
| --- | --- | --- | --- | --- |
| GET | `/products` | No | `query, category, brand, productType, sort (featured\|newest\|priceAsc\|priceDesc), page=0, size=12` | `PageResponse<ProductResponse>` |
| GET | `/products/{id}` | No | — | `ProductResponse` |
| GET | `/categories` | No | — | `FacetResponse[]` = `[{ name, productCount }]` |
| GET | `/brands` | No | — | `FacetResponse[]` |
| GET | `/search/products` | No | `query, category, brand, model, productType, priceMin, priceMax, discountMin, discountMax, featured, variantSku, sort, page, size` | `PageResponse<SearchProductResponse>` |
| POST | `/search/products` | No | Same fields as JSON `SearchRequest` (also `attributes: {key: value}`) | `PageResponse<SearchProductResponse>` |
| GET | `/products/{id}/variants` | No | — | `VariantResponse[]` |
| GET | `/products/{id}/media` | No | — | `ProductMediaResponse[]` |
| GET | `/products/{id}/attributes` | No | — | `{ attributeName: value }` |
| GET | `/recommendations/homepage?limit=8` | No | — | `SearchProductResponse[]` |
| GET | `/recommendations/products/{id}?limit=8` | No | — | `SearchProductResponse[]` |
| GET | `/recommendations/cart?productIds=a,b&limit=8` | No | — | `SearchProductResponse[]` |

`ProductResponse`: `id, sku, name, brand, category, description, productType, price, currency, imageUrl, specs, status, featured, createdAt, updatedAt`.

Notes for the UI:
- `price` is the backend price. Do not compute discounts on the frontend.
- `productType` values used by the UI: `NEW`, `REFURBISHED`, `USED` (send the exact value you need).
- `specs` is a free text field. The frontend formats `A | B` into `A · B`.
- Stock is not in `ProductResponse`. Use `/inventory/availability` (see 4.3).

### 4.3 Inventory availability

| Method | Path | Auth | Query | Response |
| --- | --- | --- | --- | --- |
| GET | `/inventory/availability/{catalogProductId}` | No | `storeId?` | `AvailabilityResponse` |
| GET | `/inventory/availability?productIds=id1,id2` | No | `productIds` (repeat or comma list), `storeId?` | `AvailabilityResponse[]` |

`AvailabilityResponse`: `catalogProductId, storeId, availableUnits, reservedUnits, totalTrackedUnits, serializedAvailableUnits, serializedReservedUnits, quantityOnHandUnits, quantityReservedUnits, quantityAvailableUnits, inventoryModel, purchasable`.

Use the batch call to attach `stock` / `purchasable` to product lists. The frontend already does this in `attachAvailability()`.

### 4.4 Wishlist (buyer only)

| Method | Path | Auth | Body | Response |
| --- | --- | --- | --- | --- |
| GET | `/wishlist` | Buyer | — | `WishlistItemResponse[]` |
| POST | `/wishlist/items` | Buyer | `{ productId }` | `201` `WishlistItemResponse` |
| DELETE | `/wishlist/items/{productId}` | Buyer | — | `204` |

`WishlistItemResponse`: `productId, sku, name, brand, category, description, productType, price, currency, imageUrl, specs, status, featured, savedAt`.

### 4.5 Cart (buyer only)

| Method | Path | Auth | Body / query | Response |
| --- | --- | --- | --- | --- |
| GET | `/carts` | Buyer | — | `CartResponse` |
| POST | `/carts/items` | Buyer | `{ productId, quantity? }` (quantity defaults to 1) | `201` `CartResponse` |
| PATCH | `/carts/items/{itemId}` | Buyer | `{ quantity }` | `CartResponse` |
| DELETE | `/carts/items/{itemId}` | Buyer | — | `CartResponse` |
| DELETE | `/carts` | Buyer | — | `CartResponse` (empty) |

`CartResponse`: `cartId, items[], itemCount, subtotal, currency, updatedAt`.
`CartItemResponse`: `id, productId, sku, name, brand, imageUrl, productType, unitPrice, currency, quantity, lineTotal`.

`{itemId}` is the cart item `id`, not the product id.

### 4.6 Checkout and pricing

| Method | Path | Auth | Body / query | Response |
| --- | --- | --- | --- | --- |
| GET | `/checkout/preview` | Buyer | `couponCode?, fulfillmentMode=DELIVERY\|PICKUP, storeId?, state?, city?, pincode?` | `CheckoutPreviewResponse` |
| POST | `/checkout/orders` | Buyer | Header `Idempotency-Key?` (optional, recommended); body `CheckoutRequest` | `201` order map |
| POST | `/pricing/shipping/quote` | Buyer or Admin | `{ pincode, city, state, subtotal }` | shipping quote map |
| GET | `/pricing/gst-configuration` | User | — | `GstRegistrationResponse` |

`CheckoutRequest`:
```json
{
  "shippingAddress": { "fullName": "", "phone": "", "line1": "", "line2": "", "city": "", "state": "", "pincode": "" },
  "couponCode": null,
  "fulfillmentMode": "DELIVERY",
  "storeId": null,
  "paymentMethod": "COD",
  "pickupContactName": null,
  "pickupContactPhone": null
}
```
- `fulfillmentMode=DELIVERY` needs a full `shippingAddress`.
- `fulfillmentMode=PICKUP` needs `storeId`.
- `paymentMethod` is optional and is not passed to the order. Choose the payment method in `POST /payments` (section 4.8). Allowed values: `UPI`, `CARD`, `NETBANKING`, `WALLET`, `COD`.

`CheckoutPreviewResponse`: `items, itemCount, subtotal, shippingFee, total, currency, discountAmount, couponDiscountAmount, taxAmount, cgstAmount, sgstAmount, igstAmount, couponCode, fulfillmentMode, shippingZoneName, etaMinDays, etaMaxDays`.

Use the preview numbers as the source of truth for totals. Do not calculate tax or shipping on the frontend.

### 4.7 Orders and fulfillment

| Method | Path | Auth | Query / body | Response |
| --- | --- | --- | --- | --- |
| GET | `/orders` | Buyer | `status?, query?, page=0, size=10` | `PageResponse<OrderSummary>` |
| GET | `/orders/{id}` | Buyer | — | `OrderResponse` |
| POST | `/orders/{id}/cancel` | Buyer | — | `OrderResponse` |
| GET | `/orders/{orderId}/shipments` | Buyer | — | shipments list |
| POST | `/orders/{orderId}/cancel-items` | Buyer | `CancelItemsRequest` | updated order |
| GET | `/orders/{orderId}/invoice` | Buyer | — | invoice data |

`OrderSummary`: `id, orderNumber, userId, status, total, currency, itemCount, createdAt, updatedAt, paymentStatus, refundStatus`.
`OrderResponse`: `id, orderNumber, userId, status, subtotal, shippingFee, total, currency, reservationReference, shippingAddress, items[], timeline[], createdAt, updatedAt, discountAmount, couponDiscountAmount, taxAmount, cgstAmount, sgstAmount, igstAmount, couponCode, fulfillmentMode, storeId, paymentStatus, refundStatus`.

Order status values from the backend: `PENDING_PAYMENT`, `CONFIRMED`, `PACKED`, `SHIPPED`, `DELIVERED`, `CANCELLED`. See section 3.6 for all status values and their meanings. Always read the value from the API.

### 4.8 Payments

| Method | Path | Auth | Body / query | Response |
| --- | --- | --- | --- | --- |
| GET | `/payments` | Buyer | `status?, page=0, size=10` | `PageResponse<PurchasePaymentResponse>` |
| GET | `/payments/{id}` | Buyer | — | `PurchasePaymentResponse` |
| POST | `/payments` | Buyer | Header `Idempotency-Key?`; `{ orderId, method }` | `201` `PurchasePaymentResponse` |
| POST | `/payments/{id}/verify` | Buyer | `{ razorpayOrderId, razorpayPaymentId, razorpaySignature }` | `PurchasePaymentResponse` |
| GET | `/payments/{id}/refunds` | Buyer | — | `RefundResponse[]` |
| GET | `/selling-payments` | Buyer | `requestId?, status?, page=0, size=10` | `PageResponse<SellingPaymentResponse>` |

Payment response fields used by the checkout UI: `id, orderId, amount, status, method, gatewayOrderId, razorpayKeyId`.
Open Swagger for the full field list.

Typical checkout sequence:
1. `POST /checkout/orders` → order (with `id`).
2. `POST /payments` with `{ orderId, method }` → payment (`id`, `status`, `gatewayOrderId`, `razorpayKeyId`, `amount`). Allowed `method` values: `UPI`, `CARD`, `NETBANKING`, `WALLET`, `COD`. Do not send `RAZORPAY`.
3. For online payment: open Razorpay with the returned values, then `POST /payments/{id}/verify` with the values from the Razorpay checkout callback.
4. For `COD`: the response has `status: PENDING_COD`, and the order moves to `CONFIRMED`. Cash is due at delivery. Do not call verify.

The backend verifies the payment on the server. It checks the Razorpay signature, then fetches the payment from Razorpay and checks the order id, amount, currency and captured status. If any check fails, the API returns a `400` or `409` code from section 3.7.7, such as `PAYMENT_AMOUNT_MISMATCH`, `PAYMENT_CURRENCY_MISMATCH`, `PAYMENT_GATEWAY_ORDER_MISMATCH`, `PAYMENT_GATEWAY_MISMATCH` or `PAYMENT_NOT_CAPTURED`. Show `message` and do not mark the order paid. If `PAYMENT_GATEWAY_ERROR` or `PAYMENT_GATEWAY_UNAVAILABLE` occurs, show a Retry button and keep the order details.

The verify call is safe to repeat. If the payment is already `SUCCESS`, a repeat call returns the same `SUCCESS` payment and does not confirm the order again. If the verify call fails and the payment stays `PROCESSING` or `PAID_PENDING_CONFIRMATION`, retry the same call with the same Razorpay values.

The Razorpay webhook (`POST /webhooks/payments/razorpay`) is server-only. It needs a valid `X-Razorpay-Signature` and a webhook event `id`. A repeated event returns `{"status":"DUPLICATE","eventId":"..."}` and does not change payment data.

Never mark a payment as paid in the UI. Wait for the verify response or reload the order.

### 4.9 Stores and repair services

| Method | Path | Auth | Query / body | Response |
| --- | --- | --- | --- | --- |
| GET | `/stores` | No | `city?` | `StoreResponse[]` |
| GET | `/stores/{id}` | No | — | `StoreResponse` |
| GET | `/stores/{id}/slots?date=YYYY-MM-DD` | No | `date` (required) | `SlotResponse[]` |
| POST | `/repairs` | Buyer | `RepairBookingRequest` | `201` `RepairBookingResponse` |
| GET | `/repairs/mine` | Buyer | — | `RepairBookingResponse[]` |
| POST | `/repairs/{id}/estimate` | Buyer | `{ approved: true\|false }` | `RepairBookingResponse` |

`StoreResponse`: `id, code, name, addressLine1, addressLine2, city, state, pincode, phone, email, workingDays, openTime, closeTime, slotDurationMinutes, maxBookingsPerSlot, latitude, longitude, active`.

`RepairBookingRequest`: `{ device, issue, storeId, date (YYYY-MM-DD), slot, notes }`.
`RepairBookingResponse`: `{ id, device, issue, estimate, status, date, slot }`.

### 4.10 Selling requests (Sell Gadget)

| Method | Path | Auth | Body / query | Response |
| --- | --- | --- | --- | --- |
| POST | `/selling-requests` | Buyer | `CreateSellingRequest` | `201` `CustomerDetail` |
| GET | `/selling-requests` | Buyer | `status?, query?, page=0, size=10` | `PageResponse<CustomerSummary>` |
| GET | `/selling-requests/{id}` | Buyer | — | `CustomerDetail` |
| POST | `/selling-requests/{id}/cancel` | Buyer | `{ reason? }` | `CustomerDetail` |
| POST | `/selling-requests/{id}/attachments` | Buyer | multipart `file`, query `attachmentType?` | `201` `AttachmentResponse` |
| GET | `/selling-requests/{id}/attachments/{attachmentId}/download` | Buyer | — | file stream |
| DELETE | `/selling-requests/{id}/attachments/{attachmentId}` | Buyer | — | `204` no content |

`CreateSellingRequest` fields: `deviceCategory, brand, model, variant, storage, purchaseYear, imeiSerial, conditionChecklist (object), accessories (string[]), customerNotes, visitType, preferredStoreId, preferredStart, preferredEnd, addressLine1, addressLine2, city, state, pincode, customerName, customerPhone, customerEmail`.

Use `GET /stores` to fill `preferredStoreId`.

### 4.11 Homepage content and media

These endpoints already exist in the backend. The Homepage UI can use them instead of hard-coded content.

| Method | Path | Auth | Response |
| --- | --- | --- | --- |
| GET | `/homepage` | User | `SectionResponse[]` (active sections and items) |
| GET | `/homepage/banners` | User | `BannerResponse[]` (active) |
| GET | `/homepage/campaigns` | User | `CampaignResponse[]` (active) |
| GET | `/media/{id}/content` | User (public media) | binary file (`inline`) |

`BannerRequest` / `CampaignRequest` / `SectionRequest` / `SectionItemRequest` define the admin write shapes.
Open Swagger for field names before you build the admin editor.

### 4.12 Support, returns, warranty, notifications (buyer)

| Method | Path | Auth | Body / query | Response |
| --- | --- | --- | --- | --- |
| GET | `/support/tickets` | Buyer | `status?, page=0, size=10` | `PageResponse<TicketSummary>` |
| POST | `/support/tickets` | Buyer | `{ subject, category, description }` | `201` `TicketDetail` |
| GET | `/support/tickets/{id}` | Buyer | — | `TicketDetail` |
| POST | `/support/tickets/{id}/messages` | Buyer | `{ message }` | `TicketDetail` |
| POST | `/returns` | Buyer | `CreateReturnRequest` | `201` `ReturnDetail` |
| GET | `/returns` | Buyer | `page=0, size=20` | map (`content`, paging) |
| GET | `/returns/{id}` | Buyer | — | `ReturnDetail` |
| POST | `/returns/{id}/cancel` | Buyer | — | `ReturnDetail` |
| GET | `/return-policies/effective?categoryId=...` | User | `categoryId`, `date?` | `ReturnPolicyResponse` |
| GET | `/warranty/entitlements` | Buyer | — | `EntitlementResponse[]` |
| POST | `/warranty/claims` | Buyer | `{ entitlementId, issueDescription }` | `201` `ClaimDetail` |
| GET | `/warranty/claims` | Buyer | `page=0, size=20` | map (`content`, paging) |
| GET | `/warranty/claims/{id}` | Buyer | — | `ClaimDetail` |
| GET | `/warranty/policies/effective?categoryId=...` | User | `categoryId`, `date?` | `PolicyResponse` |
| GET | `/notifications/preferences` | Buyer or Admin | — | `PreferenceResponse[]` |
| PUT | `/notifications/preferences` | Buyer or Admin | `{ eventCategory, channel, enabled }` | `PreferenceResponse` |

`CreateReturnRequest`: `{ orderId, returnMethod, pickupAddress, reason, items: [{ ... }] }`.
`TicketDetail`: `id, ticketReference, userId, subject, category, description, status, createdAt, updatedAt, resolvedAt, messages[]`.

Note: the backend has **no** buyer endpoint that lists notification messages. Only preferences exist.
The bell icon must show a link to `/notifications`, but it cannot load a list from the backend yet.

---

## 5. Admin endpoint index

All paths below start with `/api/v1` unless shown in full. Every admin call needs `ROLE_ADMIN` at the
gateway (`/api/v1/admin/**`). After the gateway, the service controller also needs at least one of
the listed permission codes. The check is "any one of", not "all of". If the token has none of the
listed codes, the API returns `403`.

The permission codes come from the token `permissions` claim. The seeded `ADMIN` role has every
permission code by default (identity migration `V11`, plus `V5` and `V7`). A user can still get a
403 if an administrator removes a code from the role, or adds a direct user deny.

Sections 5.1 to 5.11 give the permission code for each admin endpoint. Sections 5.12 to 5.22 give the
full request and response field tables, pagination shape, required fields and success status codes
for the same 227 admin endpoints. Section 5.12 first explains the table rules; then each module has
an endpoint matrix and field tables; section 5.22 covers object map bodies and responses.

Short names used in the tables are only a compact way to show the same "any one of" set on each
row. They are not real permission codes. Real codes are in the second column.

| Short name used in the tables | Real permission codes (need any one) |
| --- | --- |
| `IDENTITY_ADMIN` | `IDENTITY_STAFF_CREATE`, `IDENTITY_PERM_MANAGE`, `IDENTITY_USER_STATUS`, `IDENTITY_ROLE_PERM_READ`, `IDENTITY_ROLE_PERM_MANAGE`, `IDENTITY_OUTBOX_READ`, `IDENTITY_OUTBOX_REPLAY` |
| `CATALOG_ADMIN` | `CATALOG_WRITE`, `CATALOG_PUBLISH`, `SEARCH_ADMIN` |
| `INVENTORY_ADMIN` | `INVENTORY_ADJUST`, `INVENTORY_TRANSFER`, `REFURB_INTAKE`, `REFURB_TECH`, `QUALITY_APPROVE` |
| `PRICING_ADMIN` | `PRICING_WRITE`, `PROMO_WRITE` |
| `ORDER_ADMIN` | `ORDER_READ`, `ORDER_CANCEL`, `RETURN_APPROVE` |
| `PAYMENT_ADMIN` | `PAYMENT_READ`, `PAYMENT_REFUND`, `PAYMENT_RECONCILE`, `PAYOUT_EXECUTE` |
| `STORE_OPS_ADMIN` | `STORE_MANAGE`, `WORKFORCE_MANAGE`, `WORKFORCE_SCHEDULE`, `REPAIR_ASSIGN`, `REPAIR_DIAGNOSE`, `REPAIR_QC` |
| `SUPPORT_ADMIN` | `SUPPORT_READ`, `SUPPORT_ESCALATE`, `RETURN_APPROVE` |
| `REPORTING_ADMIN` | `ANALYTICS_SALES_READ`, `ANALYTICS_INVENTORY_READ`, `ANALYTICS_REPAIR_READ`, `ANALYTICS_SUPPORT_READ`, `ANALYTICS_FINANCE_READ`, `REPORT_EXPORT`, `REPORT_READ` |

Note: `/admin/marketplace/**` needs only `ROLE_ADMIN` and no permission code (see its table below).

### 5.1 Identity: users, roles, outbox (M01)

| Method | Path | Required permission |
| --- | --- | --- |
| POST | `/admin/staff-users` | `IDENTITY_STAFF_CREATE` |
| PUT | `/admin/users/{userId}/permissions` | `IDENTITY_PERM_MANAGE` |
| POST | `/admin/users/{userId}/status` | `IDENTITY_USER_STATUS` |
| POST | `/admin/users/{userId}/unlock` | `IDENTITY_USER_STATUS` |
| GET | `/admin/roles/{roleCode}/permissions` | `IDENTITY_ROLE_PERM_READ` |
| PUT | `/admin/roles/{roleCode}/permissions` | `IDENTITY_ROLE_PERM_MANAGE` |
| GET | `/admin/customers` | `IDENTITY_ADMIN` |
| GET | `/admin/outbox-events/failed` | `IDENTITY_OUTBOX_READ` |
| GET | `/admin/outbox-events/{eventId}` | `IDENTITY_OUTBOX_READ` |
| POST | `/admin/outbox-events/{eventId}/replay` | `IDENTITY_OUTBOX_REPLAY` |

**Fixed on 2026-12-21 (checked live):** `GET /admin/outbox-events/failed` returned `200` with a
valid page object. An empty `content` list is normal when no failed events exist.

### 5.2 Catalog and search (M03)

| Method | Path | Required permission |
| --- | --- | --- |
| GET | `/admin/products` | `CATALOG_ADMIN` |
| GET | `/admin/products/stats` | `CATALOG_ADMIN` |
| POST | `/admin/products` | `CATALOG_ADMIN` |
| PUT | `/admin/products/{id}` | `CATALOG_ADMIN` |
| GET | `/admin/attributes` | `CATALOG_ADMIN` |
| POST | `/admin/attributes` | `CATALOG_ADMIN` |
| GET | `/admin/products/{id}/attributes` | `CATALOG_ADMIN` |
| PUT | `/admin/products/{id}/attributes` | `CATALOG_ADMIN` |
| GET | `/admin/products/{id}/variants` | `CATALOG_ADMIN` |
| POST | `/admin/products/{id}/variants` | `CATALOG_ADMIN` |
| PUT | `/admin/products/variants/{variantId}` | `CATALOG_ADMIN` |
| GET | `/admin/products/{id}/media` | `CATALOG_ADMIN` |
| POST | `/admin/products/{id}/media` | `CATALOG_ADMIN` |
| PATCH | `/admin/products/{id}/media/{mediaId}/primary` | `CATALOG_ADMIN` |
| DELETE | `/admin/products/{id}/media/{mediaId}` | `CATALOG_ADMIN` |
| GET | `/admin/recommendation-rules` | `CATALOG_ADMIN` |
| POST | `/admin/recommendation-rules` | `CATALOG_ADMIN` |
| PATCH | `/admin/recommendation-rules/{id}/active` | `CATALOG_ADMIN` |

### 5.3 Inventory (M04)

| Method | Path | Required permission |
| --- | --- | --- |
| GET | `/admin/inventory/devices` | `INVENTORY_ADMIN` |
| GET | `/admin/inventory/devices/{id}` | `INVENTORY_ADMIN` |
| GET | `/admin/inventory/stats` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/supplier-stock` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/devices/{id}/inspection` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/devices/{id}/quality-checks` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/devices/{id}/refurbishment/start` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/devices/{id}/refurbishment/complete` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/devices/{id}/approve` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/devices/{id}/scrap` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/devices/{id}/move` | `INVENTORY_ADMIN` |
| GET | `/admin/inventory/warehouses` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/warehouses` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/warehouses/{id}/store-mapping` | `INVENTORY_ADMIN` |
| GET | `/admin/inventory/stock` | `INVENTORY_ADMIN` |
| GET | `/admin/inventory/stock/low-stock` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/stock/receipts` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/stock/adjustments` | `INVENTORY_ADMIN` |
| POST | `/admin/inventory/stock/transfers` | `INVENTORY_ADMIN` |
| PUT | `/admin/inventory/stock/thresholds` | `INVENTORY_ADMIN` |
| GET | `/admin/inventory/stock/product-configs/{catalogProductId}` | `INVENTORY_ADMIN` |
| PUT | `/admin/inventory/stock/product-configs/{catalogProductId}` | `INVENTORY_ADMIN` |

### 5.4 Pricing and promotions (M05)

| Method | Path | Required permission |
| --- | --- | --- |
| GET | `/admin/pricing/tax-configurations` | `PRICING_ADMIN` |
| POST | `/admin/pricing/tax-configurations` | `PRICING_ADMIN` |
| PATCH | `/admin/pricing/tax-configurations/{id}/active` | `PRICING_ADMIN` |
| GET | `/admin/pricing/gst-configuration` | `PRICING_ADMIN` |
| PUT | `/admin/pricing/gst-configuration` | `PRICING_ADMIN` |
| GET | `/admin/promotions/coupons` | `PRICING_ADMIN` |
| POST | `/admin/promotions/coupons` | `PRICING_ADMIN` |
| PATCH | `/admin/promotions/coupons/{id}/active` | `PRICING_ADMIN` |
| GET | `/admin/promotions/rules` | `PRICING_ADMIN` |
| POST | `/admin/promotions/rules` | `PRICING_ADMIN` |
| PATCH | `/admin/promotions/rules/{id}/active` | `PRICING_ADMIN` |
| GET | `/admin/pricing/shipping-zones` | `PRICING_ADMIN` |
| POST | `/admin/pricing/shipping-zones` | `PRICING_ADMIN` |
| GET | `/admin/pricing/shipping-rates` | `PRICING_ADMIN` |
| POST | `/admin/pricing/shipping-rates` | `PRICING_ADMIN` |

### 5.5 Orders, fulfillment, invoices (M06)

| Method | Path | Required permission |
| --- | --- | --- |
| GET | `/admin/orders` | `ORDER_ADMIN` |
| GET | `/admin/orders/{id}` | `ORDER_ADMIN` |
| POST | `/admin/orders/{id}/status` | `ORDER_ADMIN` |
| GET | `/admin/orders/{orderId}/shipments` | `ORDER_ADMIN` |
| POST | `/admin/orders/{orderId}/shipments` | `ORDER_ADMIN` |
| POST | `/admin/orders/shipments/{shipmentId}/status` | `ORDER_ADMIN` |
| GET | `/admin/orders/{orderId}/cancellations` | `ORDER_ADMIN` |
| POST | `/admin/orders/{orderId}/cancel-items` | `ORDER_ADMIN` |
| POST | `/admin/orders/cancellations/{cancellationId}/refund` | `ORDER_ADMIN` |
| GET | `/admin/orders/{orderId}/invoice` | `ORDER_ADMIN` |
| POST | `/admin/orders/{orderId}/invoice` | `ORDER_ADMIN` |
| GET | `/admin/invoices` | `ORDER_ADMIN` |
| GET | `/admin/invoices/{invoiceId}` | `ORDER_ADMIN` |
| POST | `/admin/invoices/{invoiceId}/cancel` | `ORDER_ADMIN` |
| POST | `/admin/invoices/{invoiceId}/credit-notes` | `ORDER_ADMIN` |
| POST | `/admin/invoices/{invoiceId}/debit-notes` | `ORDER_ADMIN` |
| GET | `/admin/gst/reports/summary` | `ORDER_ADMIN` |

**Fixed on 2026-12-21 (checked live):** `POST /admin/orders/shipments/{shipmentId}/status` works
on valid transitions. The live test moved a shipment from `PENDING` to `READY_FOR_PICKUP` and got
`200`. The order service now writes the current order status to `order_status_history.from_status`
and `to_status`, so the history insert does not fail.

### 5.6 Payments (M07)

| Method | Path | Required permission |
| --- | --- | --- |
| GET | `/admin/payments` | `PAYMENT_ADMIN` |
| POST | `/admin/payments/{paymentId}/refunds` | `PAYMENT_ADMIN` |
| GET | `/admin/payments/refunds` | `PAYMENT_ADMIN` |
| PATCH | `/admin/payments/refunds/{refundId}/status` | `PAYMENT_ADMIN` |
| GET | `/admin/payments/audit` | `PAYMENT_ADMIN` |
| GET | `/admin/payments/reconciliation` | `PAYMENT_ADMIN` |

### 5.7 Stores, selling requests, appointments (M08)

| Method | Path | Required permission |
| --- | --- | --- |
| GET | `/admin/stores` | `STORE_OPS_ADMIN` |
| GET | `/admin/stores/{id}` | `STORE_OPS_ADMIN` |
| POST | `/admin/stores` | `STORE_OPS_ADMIN` |
| PUT | `/admin/stores/{id}` | `STORE_OPS_ADMIN` |
| GET | `/admin/selling-requests` | `STORE_OPS_ADMIN` |
| GET | `/admin/selling-requests/{id}` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/status` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/notes` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/messages` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/schedule` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/inspection/start` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/inspection/complete` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/collect` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/payment/initiate` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/payment/record` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/inventory-intake` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/corrections` | `STORE_OPS_ADMIN` |
| GET | `/admin/selling-requests/{id}/corrections` | `STORE_OPS_ADMIN` |
| GET | `/admin/selling-requests/reports/acquisition` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/attachments` | `STORE_OPS_ADMIN` |
| GET | `/admin/selling-requests/{id}/attachments/{attachmentId}/download` | `STORE_OPS_ADMIN` |
| DELETE | `/admin/selling-requests/{id}/attachments/{attachmentId}` | `STORE_OPS_ADMIN` |
| POST | `/admin/selling-requests/{id}/inspections` | `STORE_OPS_ADMIN` |
| GET | `/admin/selling-requests/{id}/inspections` | `STORE_OPS_ADMIN` |
| GET | `/admin/appointments` | `STORE_OPS_ADMIN` |
| GET | `/admin/appointments/{id}` | `STORE_OPS_ADMIN` |
| PATCH | `/admin/appointments/{id}/reschedule` | `STORE_OPS_ADMIN` |
| PATCH | `/admin/appointments/{id}/status` | `STORE_OPS_ADMIN` |

### 5.8 Marketplace quick actions (M08)

These call the same admin role only. They have no permission code check in the controller.

| Method | Path | Required permission |
| --- | --- | --- |
| GET | `/admin/marketplace` | None (needs `ROLE_ADMIN` only) |
| POST | `/admin/marketplace/repairs/{id}` | None (needs `ROLE_ADMIN` only) |
| POST | `/admin/marketplace/stores/{id}` | None (needs `ROLE_ADMIN` only) |
| POST | `/admin/marketplace/offers/{id}` | None (needs `ROLE_ADMIN` only) |

### 5.9 Homepage, media, inspection checklists, shipping, procurement (M08)

| Method | Path | Required permission |
| --- | --- | --- |
| POST | `/admin/media` | `STORE_OPS_ADMIN` |
| GET | `/admin/media` | `STORE_OPS_ADMIN` |
| GET | `/admin/media/{id}` | `STORE_OPS_ADMIN` |
| PUT | `/admin/media/{id}` | `STORE_OPS_ADMIN` |
| PATCH | `/admin/media/{id}/active` | `STORE_OPS_ADMIN` |
| DELETE | `/admin/media/{id}` | `STORE_OPS_ADMIN` |
| GET | `/admin/homepage/banners` | `STORE_OPS_ADMIN` |
| POST | `/admin/homepage/banners` | `STORE_OPS_ADMIN` |
| PUT | `/admin/homepage/banners/{id}` | `STORE_OPS_ADMIN` |
| PATCH | `/admin/homepage/banners/{id}/active` | `STORE_OPS_ADMIN` |
| GET | `/admin/homepage/campaigns` | `STORE_OPS_ADMIN` |
| POST | `/admin/homepage/campaigns` | `STORE_OPS_ADMIN` |
| PUT | `/admin/homepage/campaigns/{id}` | `STORE_OPS_ADMIN` |
| PATCH | `/admin/homepage/campaigns/{id}/active` | `STORE_OPS_ADMIN` |
| GET | `/admin/homepage/sections` | `STORE_OPS_ADMIN` |
| POST | `/admin/homepage/sections` | `STORE_OPS_ADMIN` |
| PUT | `/admin/homepage/sections/{id}` | `STORE_OPS_ADMIN` |
| PATCH | `/admin/homepage/sections/{id}/active` | `STORE_OPS_ADMIN` |
| POST | `/admin/homepage/sections/{id}/items` | `STORE_OPS_ADMIN` |
| DELETE | `/admin/homepage/sections/{sectionId}/items/{itemId}` | `STORE_OPS_ADMIN` |
| PATCH | `/admin/homepage/sections/{sectionId}/items/{itemId}/active` | `STORE_OPS_ADMIN` |
| GET | `/admin/inspection-checklists` | `STORE_OPS_ADMIN` |
| POST | `/admin/inspection-checklists` | `STORE_OPS_ADMIN` |
| GET | `/admin/inspection-checklists/{id}` | `STORE_OPS_ADMIN` |
| GET | `/admin/inspection-checklists/active` | `STORE_OPS_ADMIN` |
| PATCH | `/admin/inspection-checklists/{id}/active` | `STORE_OPS_ADMIN` |
| GET | `/admin/shipping/couriers` | `STORE_OPS_ADMIN` |
| POST | `/admin/shipping/couriers` | `STORE_OPS_ADMIN` |
| GET | `/admin/shipping/couriers/{id}` | `STORE_OPS_ADMIN` |
| PUT | `/admin/shipping/couriers/{id}` | `STORE_OPS_ADMIN` |
| PATCH | `/admin/shipping/couriers/{id}/active` | `STORE_OPS_ADMIN` |
| GET | `/admin/shipping/couriers/{id}/regions` | `STORE_OPS_ADMIN` |
| POST | `/admin/shipping/couriers/{id}/regions` | `STORE_OPS_ADMIN` |
| GET | `/admin/shipping/courier-regions` | `STORE_OPS_ADMIN` |
| PATCH | `/admin/shipping/courier-regions/{regionId}/active` | `STORE_OPS_ADMIN` |
| POST | `/admin/shipping/couriers/select` | `STORE_OPS_ADMIN` |
| POST | `/admin/shipping/tracking` | `STORE_OPS_ADMIN` |
| GET | `/admin/shipping/tracking` | `STORE_OPS_ADMIN` |
| GET | `/admin/suppliers` | `STORE_OPS_ADMIN` |
| POST | `/admin/suppliers` | `STORE_OPS_ADMIN` |
| GET | `/admin/suppliers/{id}` | `STORE_OPS_ADMIN` |
| PUT | `/admin/suppliers/{id}` | `STORE_OPS_ADMIN` |
| PATCH | `/admin/suppliers/{id}/active` | `STORE_OPS_ADMIN` |
| GET | `/admin/suppliers/{id}/history` | `STORE_OPS_ADMIN` |
| GET | `/admin/purchase-orders` | `STORE_OPS_ADMIN` |
| POST | `/admin/purchase-orders` | `STORE_OPS_ADMIN` |
| GET | `/admin/purchase-orders/{id}` | `STORE_OPS_ADMIN` |
| POST | `/admin/purchase-orders/{id}/approve` | `STORE_OPS_ADMIN` |
| POST | `/admin/purchase-orders/{id}/cancel` | `STORE_OPS_ADMIN` |
| POST | `/admin/purchase-orders/{id}/receipts` | `STORE_OPS_ADMIN` |
| GET | `/admin/purchase-orders/{id}/receipts` | `STORE_OPS_ADMIN` |
| GET | `/admin/purchase-order-receipts/{receiptId}` | `STORE_OPS_ADMIN` |
| GET | `/admin/supplier-payments` | `STORE_OPS_ADMIN` |
| POST | `/admin/supplier-payments` | `STORE_OPS_ADMIN` |
| POST | `/admin/supplier-payments/{id}/reconcile` | `STORE_OPS_ADMIN` |
| GET | `/admin/procurement/reports` | `STORE_OPS_ADMIN` |

### 5.10 Support, returns, warranty, notifications (M09)

| Method | Path | Required permission |
| --- | --- | --- |
| GET | `/admin/support/tickets` | `SUPPORT_ADMIN` |
| GET | `/admin/support/tickets/{id}` | `SUPPORT_ADMIN` |
| PATCH | `/admin/support/tickets/{id}/status` | `SUPPORT_ADMIN` |
| POST | `/admin/support/tickets/{id}/messages` | `SUPPORT_ADMIN` |
| GET | `/admin/return-policies` | `SUPPORT_ADMIN` |
| POST | `/admin/return-policies` | `SUPPORT_ADMIN` |
| POST | `/admin/return-policies/{id}/active` | `SUPPORT_ADMIN` |
| GET | `/admin/returns` | `SUPPORT_ADMIN` |
| GET | `/admin/returns/{id}` | `SUPPORT_ADMIN` |
| POST | `/admin/returns/{id}/pickup` | `SUPPORT_ADMIN` |
| POST | `/admin/returns/{id}/received` | `SUPPORT_ADMIN` |
| POST | `/admin/returns/{id}/inspections` | `SUPPORT_ADMIN` |
| POST | `/admin/returns/{id}/decision` | `SUPPORT_ADMIN` |
| POST | `/admin/returns/{id}/refund` | `SUPPORT_ADMIN` |
| GET | `/admin/warranty/policies` | `SUPPORT_ADMIN` |
| POST | `/admin/warranty/policies` | `SUPPORT_ADMIN` |
| POST | `/admin/warranty/policies/{id}/active` | `SUPPORT_ADMIN` |
| GET | `/admin/warranty/claims` | `SUPPORT_ADMIN` |
| GET | `/admin/warranty/claims/{id}` | `SUPPORT_ADMIN` |
| POST | `/admin/warranty/claims/{id}/appointments` | `SUPPORT_ADMIN` |
| POST | `/admin/warranty/claims/{id}/inspection` | `SUPPORT_ADMIN` |
| POST | `/admin/warranty/claims/{id}/resolution` | `SUPPORT_ADMIN` |
| POST | `/admin/warranty/claims/{id}/additional-charge` | `SUPPORT_ADMIN` |
| POST | `/admin/warranty/claims/{id}/refund` | `SUPPORT_ADMIN` |
| POST | `/admin/warranty/claims/{id}/cost` | `SUPPORT_ADMIN` |
| POST | `/admin/warranty/claims/{id}/close` | `SUPPORT_ADMIN` |
| GET | `/admin/warranty/reports` | `SUPPORT_ADMIN` |
| GET | `/admin/notifications/templates` | `SUPPORT_ADMIN` |
| POST | `/admin/notifications/templates` | `SUPPORT_ADMIN` |
| GET | `/admin/notifications/templates/{id}` | `SUPPORT_ADMIN` |
| PUT | `/admin/notifications/templates/{id}` | `SUPPORT_ADMIN` |
| PATCH | `/admin/notifications/templates/{id}/active` | `SUPPORT_ADMIN` |
| GET | `/admin/notifications/templates/{id}/versions` | `SUPPORT_ADMIN` |
| GET | `/admin/notifications/templates/{id}/audit` | `SUPPORT_ADMIN` |
| GET | `/admin/notifications/recipients` | `SUPPORT_ADMIN` |
| PUT | `/admin/notifications/recipients` | `SUPPORT_ADMIN` |
| GET | `/admin/notification-delivery-logs` | `SUPPORT_ADMIN` |
| GET | `/admin/notification-delivery-logs/{id}` | `SUPPORT_ADMIN` |
| POST | `/admin/notification-delivery-logs/{id}/retry` | `SUPPORT_ADMIN` |

**Return-policy routes (fixed 2026-12-21, checked live):** `/admin/return-policies/**` is routed
by the gateway. `GET /admin/return-policies` through `http://localhost:8080` returned `200` in the
live test.

**Fixed on 2026-12-21 (checked live):** `POST /admin/returns/{id}/refund` now runs its updates in
one transaction and does not return `500`. On a successful refund request, the call returns `200`
and the return moves to `REFUND_PROCESSING` with `refund.status` = `PROCESSING` (or `COMPLETED` if
the payment service reports completion). If the order has no successful payment, the call returns
`404 PAYMENT_NOT_FOUND` and the return stays unchanged.

### 5.11 Reporting (M10)

| Method | Path | Required permission |
| --- | --- | --- |
| GET | `/admin/analytics/overview` | `REPORTING_ADMIN` |
| GET | `/admin/analytics/customers` | `REPORTING_ADMIN` |
| GET | `/admin/analytics/catalog` | `REPORTING_ADMIN` |
| GET | `/admin/analytics/inventory` | `REPORTING_ADMIN` |
| GET | `/admin/analytics/orders` | `REPORTING_ADMIN` |
| GET | `/admin/analytics/payments` | `REPORTING_ADMIN` |
| GET | `/admin/analytics/acquisitions` | `REPORTING_ADMIN` |
| GET | `/admin/analytics/support` | `REPORTING_ADMIN` |
| GET | `/admin/analytics/notifications` | `REPORTING_ADMIN` |
| GET | `/admin/reports/overview` | `REPORTING_ADMIN` |
| GET | `/admin/reports/{reportType}` | `REPORTING_ADMIN` |
| GET | `/admin/reports/snapshots/history` | `REPORTING_ADMIN` |
| GET | `/admin/reports/{reportType}/export` | `REPORTING_ADMIN` |

### 5.12 Admin request and response rules

All paths in the tables after this section start with `/api/v1`. Unless a row says `Multipart` or
`File bytes`, the request and response use `application/json`.

**Status codes.** The `Status` column shows the success status of each endpoint:

- `200`: default JSON response. All admin endpoints use `200` unless the row says otherwise.
- `201 created`: the controller sets `HttpStatus.CREATED`. This applies to the `POST` create actions
  shown as `201 created` in the matrices (products, attributes, variants, media records, staff users,
  warehouses, stock receipts and transfers, selling request attachments/inspections/corrections/intake,
  stores, courier providers and regions, tracking events, checklists, banners, campaigns, sections and
  items, suppliers, purchase orders, receipts, supplier payments, shipments, invoices, credit/debit notes,
  refunds, pricing entries, notification templates and policies).
- `204 no content`: response has no body. These are `DELETE /admin/products/{id}/media/{mediaId}`,
  `DELETE /admin/media/{id}` and `POST /admin/users/{userId}/unlock`.
- `200 file`: binary response with `Content-Disposition: attachment`. These are
  `GET /admin/selling-requests/reports/acquisition` (`format=pdf` or `xlsx`),
  `GET /admin/selling-requests/{id}/attachments/{attachmentId}/download` (stored file type) and
  `GET /admin/reports/{reportType}/export` (`format=pdf` or `xlsx`).
- Error codes are `400` validation or business rule, `401` missing or expired token, `403` missing
  permission, `404` not found, `409` duplicate or state conflict (see section 3.1 for the error body).

**Query parameters.** A name with `?` is optional. A name shown with `=value` is optional and that value
is the server default. A name with no `?` and no `=` is required. Path parameters in `{braces}` are
always required. Multipart endpoints:

- `POST /admin/media`: required part `file`; optional query `title`, `altText`, `category`,
  `visibility` (default `PUBLIC`).
- `POST /admin/selling-requests/{id}/attachments`: required part `file`; optional query `attachmentType`.

**Pagination.** Endpoints that show `Page of X` return the standard page object in section 3.2:
`content` (array of `X`), `page` (starts at `0`), `size`, `totalElements`, `totalPages`, `first`, `last`.
`GET /admin/customers` returns the same seven keys with `CustomerSummary` items. Object map responses
for `/admin/media`, `/admin/purchase-orders`, `/admin/invoices`, `/admin/returns` and
`/admin/warranty/claims` also return this page shape (section 5.22). `GET /admin/outbox-events/failed`
is the only endpoint that returns a Spring Data `Page`:

| Field | Type | Notes |
| --- | --- | --- |
| `content` | `Array<OutboxEventSummaryResponse>` | items |
| `pageable` | `Object` | `pageNumber`, `pageSize`, `sort`, `offset`, `paged`, `unpaged` |
| `totalElements` | `long` | total items |
| `totalPages` | `int` | total pages |
| `last` | `boolean` | is last page |
| `size` | `int` | page size (default `20`) |
| `number` | `int` | current page (starts at `0`) |
| `sort` | `Object` | `sorted`, `unsorted`, `empty` |
| `numberOfElements` | `int` | items in this page |
| `first` | `boolean` | is first page |
| `empty` | `boolean` | no items |

It accepts Spring pageable query parameters `page`, `size` and `sort` in addition to the filters in its
row.

**Required fields and types in the tables.**

- Request tables: `Yes` means a Bean Validation annotation (`@NotNull`, `@NotBlank`, `@NotEmpty`, plus
  limits such as `@Size`, `@Email`, `@DecimalMin`) rejects a missing or invalid value. `No` means the
  DTO has annotations on other fields, but not on this field. `No*` means the whole DTO has no Bean
  Validation annotations: the service checks the body in code and returns `400` with an error code
  such as `VALIDATION_FAILED`, `INVALID_*` or `ATTRIBUTE_NOT_FOUND` when values are missing or wrong.
  Do not treat `No*` as "optional". Each table also lists the exact field types, nested DTO names and
  any nested validation rule.
- Response tables: `Always present` means the field is part of the response record or class and is
  serialized (its value can be `null` when the backend has no value). Array items use the named item
  type table.
- `Object map` and `List of maps` responses are expanded in section 5.22.
- `Long`, `Integer`, `BigDecimal` and other number types are JSON numbers. `UUID` is a string.
  `Instant`, `OffsetDateTime` and date fields are ISO-8601 strings.

### 5.13 Identity (M01) — request and response field tables

| Method | Path | Request | Response | Status |
| --- | --- | --- | --- | --- |
| POST | `/admin/users/{userId}/unlock` | None | No content | 204 no content |
| POST | `/admin/staff-users` | Body: `CreateStaffUserRequest` | `UserProfileResponse` | 201 created |
| PUT | `/admin/users/{userId}/permissions` | Body: `UpdateUserPermissionsRequest` | `UserProfileResponse` | 200 |
| POST | `/admin/users/{userId}/status` | Body: `UpdateUserStatusRequest` | `UserProfileResponse` | 200 |
| GET | `/admin/roles/{roleCode}/permissions` | None | `RolePermissionsResponse` | 200 |
| PUT | `/admin/roles/{roleCode}/permissions` | Body: `UpdateRolePermissionsRequest` | `RolePermissionsResponse` | 200 |
| GET | `/admin/customers` | Query: `query?`, `status?`, `page=0`, `size=20` | `CustomerPage` | 200 |
| GET | `/admin/outbox-events/failed` | Query: `eventType?`, `topic?`, `aggregateId?`, `failedFrom?`, `failedTo?`, `page=0`, `size=20`, `sort?` | Spring `Page` of `OutboxEventSummaryResponse` (see 5.12) | 200 |
| GET | `/admin/outbox-events/{eventId}` | None | `OutboxEventDetailResponse` | 200 |
| POST | `/admin/outbox-events/{eventId}/replay` | Body: `OutboxReplayRequest` (optional) | `OutboxReplayResponse` | 200 |

**Request bodies — Identity (M01)**

**CreateStaffUserRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `fullName` | `String` | Yes | Full name is required; length 2-150 |
| `email` | `String` | Yes | Email is required; email format |
| `phone` | `String` | No | pattern constraint |
| `temporaryPassword` | `String` | Yes | Initial password is required; length 8-128 |
| `permissions` | `List<PermissionGrantItem>` | No | nested fields validated |

**OutboxReplayRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `reason` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**UpdateRolePermissionsRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `permissions` | `List<@NotBlank(message = "Permission code must not be blank") String>` | Yes | Permission list is required |

**UpdateUserPermissionsRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `roles` | `List<PublicRole>` | Yes | At least one public role must be retained |
| `permissions` | `List<CreateStaffUserRequest.PermissionGrantItem>` | No | nested fields validated |

**UpdateUserStatusRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `targetStatus` | `AccountStatus` | Yes | Target account status is required |
| `reason` | `String` | Yes | Audit reason is required; length max 500 |

**Responses — Identity (M01)**

**CustomerPage**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `content` | `List<CustomerSummary>` | Yes | items of `CustomerSummary` |
| `page` | `int` | Yes |  |
| `size` | `int` | Yes |  |
| `totalElements` | `long` | Yes |  |
| `totalPages` | `int` | Yes |  |
| `first` | `boolean` | Yes |  |
| `last` | `boolean` | Yes |  |

**CustomerSummary**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `userId` | `UUID` | Yes | |
| `fullName` | `String` | Yes | |
| `email` | `String` | Yes | |
| `phone` | `String` | Yes | |
| `accountStatus` | `String` | Yes | |
| `internalStaff` | `boolean` | Yes | |
| `createdAt` | `Instant` | Yes | |

**OutboxEventDetailResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `eventId` | `UUID` | Yes | — |
| `aggregateId` | `String` | Yes | — |
| `eventType` | `String` | Yes | — |
| `topic` | `String` | Yes | — |
| `payload` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `retryCount` | `int` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `failedAt` | `Instant` | Yes | — |
| `publishedAt` | `Instant` | Yes | — |
| `nextRetryAt` | `Instant` | Yes | — |
| `lastError` | `String` | Yes | — |

**OutboxEventSummaryResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `eventId` | `UUID` | Yes | — |
| `aggregateId` | `String` | Yes | — |
| `eventType` | `String` | Yes | — |
| `topic` | `String` | Yes | — |
| `retryCount` | `int` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `failedAt` | `Instant` | Yes | — |
| `lastError` | `String` | Yes | — |

**OutboxReplayResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `eventId` | `UUID` | Yes | — |
| `previousStatus` | `String` | Yes | — |
| `newStatus` | `String` | Yes | — |
| `outcome` | `String` | Yes | — |
| `replayedAt` | `Instant` | Yes | — |

**RolePermissionsResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `role` | `PublicRole` | Yes | — |
| `permissions` | `List<String>` | Yes | — |

**UserProfileResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `userId` | `UUID` | Yes | — |
| `fullName` | `String` | Yes | — |
| `email` | `String` | Yes | — |
| `phone` | `String` | Yes | — |
| `accountStatus` | `AccountStatus` | Yes | — |
| `isInternalStaff` | `boolean` | Yes | — |
| `roles` | `List<String>` | Yes | — |
| `permissions` | `List<PermissionGrantResponse>` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

### 5.14 Catalog and search (M03) — request and response field tables

| Method | Path | Request | Response | Status |
| --- | --- | --- | --- | --- |
| GET | `/admin/products` | Query: `query?`, `category?`, `brand?`, `productType?`, `status?`, `sort?=newest`, `page=0`, `size=20` | Page of `ProductResponse` (see 5.12) | 200 |
| GET | `/admin/products/stats` | None | Object map (see 5.22) | 200 |
| POST | `/admin/products` | Body: `ProductRequest` | `ProductResponse` | 201 created |
| PUT | `/admin/products/{id}` | Body: `ProductRequest` | `ProductResponse` | 200 |
| GET | `/admin/attributes` | None | List of `AttributeResponse` | 200 |
| POST | `/admin/attributes` | Body: `AttributeRequest` | `AttributeResponse` | 201 created |
| PUT | `/admin/products/{id}/attributes` | Body: Object map | Object map (see 5.22) | 200 |
| GET | `/admin/products/{id}/attributes` | None | Object map (see 5.22) | 200 |
| POST | `/admin/products/{id}/variants` | Body: `VariantRequest` | `VariantResponse` | 201 created |
| GET | `/admin/products/{id}/variants` | None | List of `VariantResponse` | 200 |
| PUT | `/admin/products/variants/{variantId}` | Body: `VariantRequest` | `VariantResponse` | 200 |
| POST | `/admin/products/{id}/media` | Body: `ProductMediaRequest` | `ProductMediaResponse` | 201 created |
| GET | `/admin/products/{id}/media` | None | List of `ProductMediaResponse` | 200 |
| PATCH | `/admin/products/{id}/media/{mediaId}/primary` | None | `ProductMediaResponse` | 200 |
| DELETE | `/admin/products/{id}/media/{mediaId}` | None | No content | 204 no content |
| GET | `/admin/recommendation-rules` | None | List of `RecommendationRuleResponse` | 200 |
| POST | `/admin/recommendation-rules` | Body: `RecommendationRuleRequest` | `RecommendationRuleResponse` | 201 created |
| PATCH | `/admin/recommendation-rules/{id}/active` | Body: Object map | `RecommendationRuleResponse` | 200 |

**Request bodies — Catalog and search (M03)**

**AttributeRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `name` | `String` | No* | — |
| `slug` | `String` | No* | — |
| `dataType` | `String` | No* | — |
| `unit` | `String` | No* | — |
| `filterable` | `Boolean` | No* | — |
| `displayOrder` | `Integer` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**ProductMediaRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `variantId` | `UUID` | No* | — |
| `url` | `String` | No* | — |
| `mediaType` | `String` | No* | — |
| `altText` | `String` | No* | — |
| `displayOrder` | `Integer` | No* | — |
| `primaryMedia` | `Boolean` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**ProductRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `sku` | `String` | Yes | SKU is required; length max 64 |
| `name` | `String` | Yes | Name is required; length max 200 |
| `brand` | `String` | Yes | Brand is required; length max 100 |
| `category` | `String` | Yes | Category is required; length max 100 |
| `description` | `String` | Yes | Description is required |
| `productType` | `String` | Yes | Product type is required |
| `price` | `BigDecimal` | Yes | Price is required; minimum 0.0 |
| `currency` | `String` | No | length max 3 |
| `imageUrl` | `String` | No | — |
| `specs` | `String` | No | — |
| `status` | `String` | No | — |
| `featured` | `Boolean` | No | — |

**RecommendationRuleRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `name` | `String` | No* | — |
| `ruleType` | `String` | No* | — |
| `priority` | `Integer` | No* | — |
| `parameters` | `Map` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**VariantRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `sku` | `String` | No* | — |
| `name` | `String` | No* | — |
| `priceOverride` | `BigDecimal` | No* | — |
| `attributes` | `Map` | No* | — |
| `imageUrl` | `String` | No* | — |
| `status` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**Responses — Catalog and search (M03)**

**AttributeResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `name` | `String` | Yes | — |
| `slug` | `String` | Yes | — |
| `dataType` | `String` | Yes | — |
| `unit` | `String` | Yes | — |
| `filterable` | `boolean` | Yes | — |
| `displayOrder` | `int` | Yes | — |
| `active` | `boolean` | Yes | — |

**ProductMediaResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `productId` | `UUID` | Yes | — |
| `variantId` | `UUID` | Yes | — |
| `url` | `String` | Yes | — |
| `mediaType` | `String` | Yes | — |
| `altText` | `String` | Yes | — |
| `displayOrder` | `int` | Yes | — |
| `primary` | `boolean` | Yes | — |

**ProductResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `sku` | `String` | Yes | — |
| `name` | `String` | Yes | — |
| `brand` | `String` | Yes | — |
| `category` | `String` | Yes | — |
| `description` | `String` | Yes | — |
| `productType` | `String` | Yes | — |
| `price` | `BigDecimal` | Yes | — |
| `currency` | `String` | Yes | — |
| `imageUrl` | `String` | Yes | — |
| `specs` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `featured` | `boolean` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**RecommendationRuleResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `name` | `String` | Yes | — |
| `ruleType` | `String` | Yes | — |
| `priority` | `int` | Yes | — |
| `active` | `boolean` | Yes | — |
| `parameters` | `Map` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**VariantResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `productId` | `UUID` | Yes | — |
| `sku` | `String` | Yes | — |
| `name` | `String` | Yes | — |
| `priceOverride` | `BigDecimal` | Yes | — |
| `attributes` | `Map` | Yes | — |
| `imageUrl` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

### 5.15 Inventory (M04) — request and response field tables

| Method | Path | Request | Response | Status |
| --- | --- | --- | --- | --- |
| GET | `/admin/inventory/devices` | Query: `status?`, `sourceType?`, `conditionGrade?`, `warehouseId?`, `catalogProductId?`, `query?`, `page=0`, `size=20` | Page of `DeviceSummary` (see 5.12) | 200 |
| GET | `/admin/inventory/devices/{id}` | None | `DeviceDetail` | 200 |
| GET | `/admin/inventory/stats` | None | `InventoryStatsResponse` | 200 |
| POST | `/admin/inventory/supplier-stock` | Body: `SupplierStockRequest` | `SupplierReceiptResponse` | 201 created |
| POST | `/admin/inventory/devices/{id}/inspection` | Body: `InspectionRequest` | `DeviceDetail` | 200 |
| POST | `/admin/inventory/devices/{id}/quality-checks` | Body: `QualityCheckRequest` | `DeviceDetail` | 200 |
| POST | `/admin/inventory/devices/{id}/refurbishment/start` | Body: `RefurbishmentStartRequest` | `DeviceDetail` | 200 |
| POST | `/admin/inventory/devices/{id}/refurbishment/complete` | Body: `RefurbishmentCompleteRequest` (optional) | `DeviceDetail` | 200 |
| POST | `/admin/inventory/devices/{id}/approve` | Body: `ApproveRequest` (optional) | `DeviceDetail` | 200 |
| POST | `/admin/inventory/devices/{id}/scrap` | Body: `ScrapRequest` | `DeviceDetail` | 200 |
| POST | `/admin/inventory/devices/{id}/move` | Body: `MoveRequest` | `DeviceDetail` | 200 |
| GET | `/admin/inventory/warehouses` | None | List of `WarehouseResponse` | 200 |
| POST | `/admin/inventory/warehouses` | Body: `WarehouseRequest` | `WarehouseResponse` | 201 created |
| POST | `/admin/inventory/warehouses/{id}/store-mapping` | Body: `StoreMappingRequest` | `WarehouseResponse` | 200 |
| GET | `/admin/inventory/stock` | Query: `catalogProductId?`, `warehouseId?`, `storeId?` | List of `StockItemResponse` | 200 |
| GET | `/admin/inventory/stock/low-stock` | Query: `storeId?` | List of `StockItemResponse` | 200 |
| POST | `/admin/inventory/stock/receipts` | Body: `QuantityReceiptRequest` | `QuantityReceiptResponse` | 201 created |
| POST | `/admin/inventory/stock/adjustments` | Body: `StockAdjustmentRequest` | `StockItemResponse` | 200 |
| POST | `/admin/inventory/stock/transfers` | Body: `StockTransferRequest` | `StockTransferResponse` | 201 created |
| PUT | `/admin/inventory/stock/thresholds` | Body: `ThresholdRequest` | `StockItemResponse` | 200 |
| GET | `/admin/inventory/stock/product-configs/{catalogProductId}` | None | `ProductConfigResponse` | 200 |
| PUT | `/admin/inventory/stock/product-configs/{catalogProductId}` | Body: `ProductConfigRequest` | `ProductConfigResponse` | 200 |

**Request bodies — Inventory (M04)**

**ApproveRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `catalogProductId` | `UUID` | No* | — |
| `sku` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**InspectionRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `inspectionResult` | `String` | Yes | Inspection result is required |
| `inspectionFindings` | `String` | No | — |
| `conditionGrade` | `String` | No | — |
| `requiresRefurbishment` | `Boolean` | No | — |

**MoveRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `warehouseId` | `UUID` | Yes | Target warehouse is required |
| `note` | `String` | No | — |

**ProductConfigRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `inventoryModel` | `String` | No* | — |
| `lowStockThreshold` | `Integer` | No* | minimum 0 |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**QualityCheckRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `checkType` | `String` | Yes | Check type is required |
| `result` | `String` | Yes | Quality check result is required |
| `notes` | `String` | No | — |

**QuantityReceiptRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `supplierName` | `String` | No | — |
| `invoiceReference` | `String` | No | — |
| `warehouseId` | `UUID` | No | — |
| `catalogProductId` | `UUID` | Yes | A catalog product is required for a quantity stock receipt |
| `variantKey` | `String` | No | — |
| `sku` | `String` | No | — |
| `quantity` | `Integer` | Yes | Received quantity is required; minimum 1 |
| `unitCost` | `BigDecimal` | No | — |
| `currency` | `String` | No | — |
| `notes` | `String` | No | — |

**RefurbishmentCompleteRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `notes` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**RefurbishmentStartRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `taskType` | `String` | Yes | Refurbishment task type is required |
| `assignedTo` | `UUID` | No | — |
| `notes` | `String` | No | — |

**ScrapRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `reason` | `String` | Yes | A scrap reason is required |

**StockAdjustmentRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `catalogProductId` | `UUID` | Yes | Catalog product is required |
| `variantKey` | `String` | No | — |
| `warehouseId` | `UUID` | Yes | Warehouse is required |
| `quantityDelta` | `Integer` | Yes | Adjustment quantity is required |
| `unitCost` | `BigDecimal` | No | — |
| `reason` | `String` | No | — |
| `referenceType` | `String` | No | — |
| `referenceId` | `UUID` | No | — |

**StockTransferRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `catalogProductId` | `UUID` | Yes | Catalog product is required |
| `variantKey` | `String` | No | — |
| `fromWarehouseId` | `UUID` | Yes | Source location is required |
| `toWarehouseId` | `UUID` | Yes | Destination location is required |
| `quantity` | `Integer` | Yes | Transfer quantity is required; minimum 1 |
| `note` | `String` | No | — |

**StoreMappingRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `storeId` | `UUID` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**SupplierStockRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `supplierName` | `String` | Yes | Supplier name is required; length max 160 |
| `invoiceReference` | `String` | No | — |
| `warehouseId` | `UUID` | No | — |
| `notes` | `String` | No | — |
| `items` | `List<@Valid SupplierStockItem>` | Yes | At least one supplier stock item is required |

**ThresholdRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `catalogProductId` | `UUID` | Yes | Catalog product is required |
| `variantKey` | `String` | No | — |
| `warehouseId` | `UUID` | Yes | Warehouse is required |
| `lowStockThreshold` | `Integer` | Yes | Low-stock threshold is required; minimum 0 |

**WarehouseRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `code` | `String` | Yes | Warehouse code is required; length max 32 |
| `name` | `String` | Yes | Warehouse name is required; length max 120 |
| `address` | `String` | No | — |
| `locationType` | `String` | No | — |
| `storeId` | `UUID` | No | — |

**Responses — Inventory (M04)**

**DeviceDetail**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `device` | `DeviceResponse` | Yes | — |
| `qualityChecks` | `List<QualityCheckResponse>` | Yes | — |
| `refurbishmentTasks` | `List<RefurbishmentTaskResponse>` | Yes | — |
| `movements` | `List<MovementResponse>` | Yes | — |

**DeviceSummary**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `unitCode` | `String` | Yes | — |
| `sourceType` | `String` | Yes | — |
| `deviceCategory` | `String` | Yes | — |
| `brand` | `String` | Yes | — |
| `model` | `String` | Yes | — |
| `variant` | `String` | Yes | — |
| `imei` | `String` | Yes | — |
| `serialNumber` | `String` | Yes | — |
| `conditionGrade` | `String` | Yes | — |
| `qualityStatus` | `String` | Yes | — |
| `refurbishmentStatus` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `catalogProductId` | `UUID` | Yes | — |
| `sku` | `String` | Yes | — |
| `warehouse` | `WarehouseRef` | Yes | — |
| `acquisitionCost` | `BigDecimal` | Yes | — |
| `currency` | `String` | Yes | — |
| `sellingRequestId` | `UUID` | Yes | — |
| `sellingRequestReference` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**InventoryStatsResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `totalDevices` | `long` | Yes | — |
| `availableDevices` | `long` | Yes | — |
| `intakePendingDevices` | `long` | Yes | — |
| `inRefurbishmentDevices` | `long` | Yes | — |
| `qualityApprovalDevices` | `long` | Yes | — |
| `reservedDevices` | `long` | Yes | — |
| `soldDevices` | `long` | Yes | — |
| `scrappedDevices` | `long` | Yes | — |
| `supplierStockDevices` | `long` | Yes | — |
| `acquiredDevices` | `long` | Yes | — |
| `availableInventoryCostValue` | `BigDecimal` | Yes | — |
| `acquiredInventoryCostValue` | `BigDecimal` | Yes | — |
| `quantityStockOnHand` | `long` | Yes | — |
| `quantityStockReserved` | `long` | Yes | — |
| `quantityStockAvailable` | `long` | Yes | — |
| `lowStockItemCount` | `long` | Yes | — |
| `statusCounts` | `Map<String, Long>` | Yes | — |

**ProductConfigResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `catalogProductId` | `UUID` | Yes | — |
| `inventoryModel` | `String` | Yes | — |
| `lowStockThreshold` | `int` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**QuantityReceiptResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `stockItemId` | `UUID` | Yes | — |
| `receiptId` | `UUID` | Yes | — |
| `receiptReference` | `String` | Yes | — |
| `warehouseId` | `UUID` | Yes | — |
| `quantity` | `int` | Yes | — |
| `onHandAfter` | `int` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

**StockItemResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `catalogProductId` | `UUID` | Yes | — |
| `variantKey` | `String` | Yes | — |
| `warehouseId` | `UUID` | Yes | — |
| `warehouseCode` | `String` | Yes | — |
| `sku` | `String` | Yes | — |
| `onHandQuantity` | `int` | Yes | — |
| `reservedQuantity` | `int` | Yes | — |
| `availableQuantity` | `int` | Yes | — |
| `lowStockThreshold` | `int` | Yes | — |
| `effectiveLowStockThreshold` | `int` | Yes | — |
| `lastUnitCost` | `BigDecimal` | Yes | — |
| `currency` | `String` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**StockTransferResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `transferId` | `UUID` | Yes | — |
| `transferReference` | `String` | Yes | — |
| `catalogProductId` | `UUID` | Yes | — |
| `variantKey` | `String` | Yes | — |
| `fromWarehouseId` | `UUID` | Yes | — |
| `toWarehouseId` | `UUID` | Yes | — |
| `quantity` | `int` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

**SupplierReceiptResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `receiptReference` | `String` | Yes | — |
| `supplierName` | `String` | Yes | — |
| `invoiceReference` | `String` | Yes | — |
| `warehouseId` | `UUID` | Yes | — |
| `totalUnits` | `int` | Yes | — |
| `deviceIds` | `List<UUID>` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

**WarehouseResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `code` | `String` | Yes | — |
| `name` | `String` | Yes | — |
| `address` | `String` | Yes | — |
| `active` | `boolean` | Yes | — |
| `locationType` | `String` | Yes | — |
| `storeId` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

### 5.16 Pricing and promotions (M05) — request and response field tables

| Method | Path | Request | Response | Status |
| --- | --- | --- | --- | --- |
| GET | `/admin/pricing/tax-configurations` | None | List of `TaxConfigurationResponse` | 200 |
| POST | `/admin/pricing/tax-configurations` | Body: `TaxConfigurationRequest` | `TaxConfigurationResponse` | 201 created |
| PATCH | `/admin/pricing/tax-configurations/{id}/active` | Body: Object map | `TaxConfigurationResponse` | 200 |
| GET | `/admin/pricing/gst-configuration` | None | `GstRegistrationResponse` | 200 |
| PUT | `/admin/pricing/gst-configuration` | Body: `GstRegistrationRequest` | `GstRegistrationResponse` | 200 |
| GET | `/admin/promotions/coupons` | None | List of `CouponResponse` | 200 |
| POST | `/admin/promotions/coupons` | Body: `CouponRequest` | `CouponResponse` | 201 created |
| PATCH | `/admin/promotions/coupons/{id}/active` | Body: Object map | `CouponResponse` | 200 |
| GET | `/admin/promotions/rules` | None | List of `PromotionResponse` | 200 |
| POST | `/admin/promotions/rules` | Body: `PromotionRequest` | `PromotionResponse` | 201 created |
| PATCH | `/admin/promotions/rules/{id}/active` | Body: Object map | `PromotionResponse` | 200 |
| GET | `/admin/pricing/shipping-zones` | None | List of `ShippingZoneResponse` | 200 |
| POST | `/admin/pricing/shipping-zones` | Body: `ShippingZoneRequest` | `ShippingZoneResponse` | 201 created |
| GET | `/admin/pricing/shipping-rates` | Query: `zoneId?` | List of `ShippingRateResponse` | 200 |
| POST | `/admin/pricing/shipping-rates` | Body: `ShippingRateRequest` | `ShippingRateResponse` | 201 created |

**Request bodies — Pricing and promotions (M05)**

**CouponRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `code` | `String` | No* | — |
| `description` | `String` | No* | — |
| `discountType` | `String` | No* | — |
| `discountValue` | `BigDecimal` | No* | — |
| `minOrderAmount` | `BigDecimal` | No* | — |
| `maxDiscountAmount` | `BigDecimal` | No* | — |
| `applicableProductId` | `UUID` | No* | — |
| `applicableCategoryId` | `UUID` | No* | — |
| `startsAt` | `String` | No* | — |
| `endsAt` | `String` | No* | — |
| `usageLimit` | `Integer` | No* | — |
| `perUserLimit` | `Integer` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**GstRegistrationRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `legalBusinessName` | `String` | No* | — |
| `businessAddress` | `String` | No* | — |
| `gstin` | `String` | No* | — |
| `state` | `String` | No* | — |
| `stateCode` | `String` | No* | — |
| `invoiceSeriesPrefix` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**PromotionRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `name` | `String` | No* | — |
| `applicableProductId` | `UUID` | No* | — |
| `applicableCategoryId` | `UUID` | No* | — |
| `discountType` | `String` | No* | — |
| `discountValue` | `BigDecimal` | No* | — |
| `minQuantity` | `Integer` | No* | — |
| `maxDiscountAmount` | `BigDecimal` | No* | — |
| `startsAt` | `String` | No* | — |
| `endsAt` | `String` | No* | — |
| `priority` | `Integer` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**ShippingRateRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `zoneId` | `UUID` | No* | — |
| `rateType` | `String` | No* | — |
| `courierProvider` | `String` | No* | — |
| `baseRate` | `BigDecimal` | No* | — |
| `freeShippingThreshold` | `BigDecimal` | No* | — |
| `subsidyType` | `String` | No* | — |
| `subsidyValue` | `BigDecimal` | No* | — |
| `etaMinDays` | `Integer` | No* | — |
| `etaMaxDays` | `Integer` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**ShippingZoneRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `name` | `String` | No* | — |
| `country` | `String` | No* | — |
| `state` | `String` | No* | — |
| `city` | `String` | No* | — |
| `pincodePrefix` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**TaxConfigurationRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `categoryId` | `UUID` | No* | — |
| `productId` | `UUID` | No* | — |
| `hsnSac` | `String` | No* | — |
| `gstRate` | `BigDecimal` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**Responses — Pricing and promotions (M05)**

**CouponResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `code` | `String` | Yes | — |
| `description` | `String` | Yes | — |
| `discountType` | `String` | Yes | — |
| `discountValue` | `BigDecimal` | Yes | — |
| `minOrderAmount` | `BigDecimal` | Yes | — |
| `maxDiscountAmount` | `BigDecimal` | Yes | — |
| `applicableProductId` | `UUID` | Yes | — |
| `applicableCategoryId` | `UUID` | Yes | — |
| `startsAt` | `Instant` | Yes | — |
| `endsAt` | `Instant` | Yes | — |
| `usageLimit` | `Integer` | Yes | — |
| `perUserLimit` | `int` | Yes | — |
| `active` | `boolean` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**GstRegistrationResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `legalBusinessName` | `String` | Yes | — |
| `businessAddress` | `String` | Yes | — |
| `gstin` | `String` | Yes | — |
| `state` | `String` | Yes | — |
| `stateCode` | `String` | Yes | — |
| `invoiceSeriesPrefix` | `String` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**PromotionResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `name` | `String` | Yes | — |
| `applicableProductId` | `UUID` | Yes | — |
| `applicableCategoryId` | `UUID` | Yes | — |
| `discountType` | `String` | Yes | — |
| `discountValue` | `BigDecimal` | Yes | — |
| `minQuantity` | `int` | Yes | — |
| `maxDiscountAmount` | `BigDecimal` | Yes | — |
| `startsAt` | `Instant` | Yes | — |
| `endsAt` | `Instant` | Yes | — |
| `priority` | `int` | Yes | — |
| `active` | `boolean` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**ShippingRateResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `zoneId` | `UUID` | Yes | — |
| `rateType` | `String` | Yes | — |
| `courierProvider` | `String` | Yes | — |
| `baseRate` | `BigDecimal` | Yes | — |
| `freeShippingThreshold` | `BigDecimal` | Yes | — |
| `subsidyType` | `String` | Yes | — |
| `subsidyValue` | `BigDecimal` | Yes | — |
| `etaMinDays` | `int` | Yes | — |
| `etaMaxDays` | `int` | Yes | — |
| `active` | `boolean` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**ShippingZoneResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `name` | `String` | Yes | — |
| `country` | `String` | Yes | — |
| `state` | `String` | Yes | — |
| `city` | `String` | Yes | — |
| `pincodePrefix` | `String` | Yes | — |
| `active` | `boolean` | Yes | — |

**TaxConfigurationResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `categoryId` | `UUID` | Yes | — |
| `productId` | `UUID` | Yes | — |
| `hsnSac` | `String` | Yes | — |
| `gstRate` | `BigDecimal` | Yes | — |
| `active` | `boolean` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

### 5.17 Orders, fulfillment, invoices (M06) — request and response field tables

| Method | Path | Request | Response | Status |
| --- | --- | --- | --- | --- |
| GET | `/admin/orders` | Query: `status?`, `query?`, `page=0`, `size=20` | Page of `OrderSummary` (see 5.12) | 200 |
| GET | `/admin/orders/{id}` | None | `OrderResponse` | 200 |
| POST | `/admin/orders/{id}/status` | Body: `UpdateStatusRequest` | `OrderResponse` | 200 |
| GET | `/admin/orders/{orderId}/shipments` | None | List of `ShipmentResponse` | 200 |
| POST | `/admin/orders/{orderId}/shipments` | Body: `CreateShipmentRequest` | `ShipmentResponse` | 201 created |
| POST | `/admin/orders/shipments/{shipmentId}/status` | Body: `UpdateShipmentRequest` | `ShipmentResponse` | 200 |
| GET | `/admin/orders/{orderId}/cancellations` | None | List of `CancellationResponse` | 200 |
| POST | `/admin/orders/{orderId}/cancel-items` | Body: `CancelItemsRequest` | `CancellationResponse` | 200 |
| POST | `/admin/orders/cancellations/{cancellationId}/refund` | None | `CancellationResponse` | 200 |
| POST | `/admin/orders/{orderId}/invoice` | None | `InvoiceResponse` | 201 created |
| GET | `/admin/orders/{orderId}/invoice` | None | `InvoiceResponse` | 200 |
| GET | `/admin/invoices` | Query: `status?`, `page=0`, `size=20` | Object map (see 5.22) | 200 |
| GET | `/admin/invoices/{invoiceId}` | None | `InvoiceResponse` | 200 |
| POST | `/admin/invoices/{invoiceId}/cancel` | Body: Object map | `InvoiceResponse` | 200 |
| POST | `/admin/invoices/{invoiceId}/credit-notes` | Body: `NoteRequest` | Object map (see 5.22) | 201 created |
| POST | `/admin/invoices/{invoiceId}/debit-notes` | Body: `NoteRequest` | Object map (see 5.22) | 201 created |
| GET | `/admin/gst/reports/summary` | Query: `from?`, `to?` | Object map (see 5.22) | 200 |

**Request bodies — Orders, fulfillment, invoices (M06)**

**CancelItemsRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `reason` | `String` | No* | — |
| `items` | `List<FulfillmentItemRequest>` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**CreateShipmentRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `storeId` | `UUID` | No* | — |
| `fulfillmentType` | `String` | No* | — |
| `courierProvider` | `String` | No* | — |
| `trackingNumber` | `String` | No* | — |
| `shippingFee` | `BigDecimal` | No* | — |
| `subsidyAmount` | `BigDecimal` | No* | — |
| `items` | `List<FulfillmentItemRequest>` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**NoteRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `amount` | `BigDecimal` | No* | — |
| `cgstAmount` | `BigDecimal` | No* | — |
| `sgstAmount` | `BigDecimal` | No* | — |
| `igstAmount` | `BigDecimal` | No* | — |
| `reason` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**UpdateShipmentRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `status` | `String` | No* | — |
| `courierProvider` | `String` | No* | — |
| `trackingNumber` | `String` | No* | — |
| `trackingUrl` | `String` | No* | — |
| `manualTrackingNote` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**UpdateStatusRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `targetStatus` | `String` | No* | — |
| `note` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**Responses — Orders, fulfillment, invoices (M06)**

**CancellationResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `cancellationReference` | `String` | Yes | — |
| `orderId` | `UUID` | Yes | — |
| `cancellationType` | `String` | Yes | — |
| `reason` | `String` | Yes | — |
| `refundAmount` | `BigDecimal` | Yes | — |
| `status` | `String` | Yes | — |
| `createdBy` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `items` | `List<Map>` | Yes | — |

**InvoiceResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `invoiceNumber` | `String` | Yes | — |
| `orderId` | `UUID` | Yes | — |
| `orderNumber` | `String` | Yes | — |
| `userId` | `UUID` | Yes | — |
| `invoiceDate` | `LocalDate` | Yes | — |
| `status` | `String` | Yes | — |
| `legalBusinessName` | `String` | Yes | — |
| `businessAddress` | `String` | Yes | — |
| `gstin` | `String` | Yes | — |
| `sellerState` | `String` | Yes | — |
| `buyerName` | `String` | Yes | — |
| `buyerPhone` | `String` | Yes | — |
| `deliveryLine1` | `String` | Yes | — |
| `deliveryLine2` | `String` | Yes | — |
| `deliveryCity` | `String` | Yes | — |
| `deliveryState` | `String` | Yes | — |
| `deliveryPincode` | `String` | Yes | — |
| `subtotal` | `BigDecimal` | Yes | — |
| `discountAmount` | `BigDecimal` | Yes | — |
| `taxableValue` | `BigDecimal` | Yes | — |
| `cgstAmount` | `BigDecimal` | Yes | — |
| `sgstAmount` | `BigDecimal` | Yes | — |
| `igstAmount` | `BigDecimal` | Yes | — |
| `shippingFee` | `BigDecimal` | Yes | — |
| `finalPayable` | `BigDecimal` | Yes | — |
| `currency` | `String` | Yes | — |
| `issuedBy` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `cancelledAt` | `Instant` | Yes | — |
| `cancellationReason` | `String` | Yes | — |
| `items` | `List<Map>` | Yes | — |

**OrderResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `orderNumber` | `String` | Yes | — |
| `userId` | `UUID` | Yes | — |
| `status` | `String` | Yes | — |
| `subtotal` | `BigDecimal` | Yes | — |
| `shippingFee` | `BigDecimal` | Yes | — |
| `total` | `BigDecimal` | Yes | — |
| `currency` | `String` | Yes | — |
| `reservationReference` | `String` | Yes | — |
| `shippingAddress` | `ShippingAddress` | Yes | — |
| `items` | `List<OrderItemResponse>` | Yes | — |
| `timeline` | `List<OrderHistoryResponse>` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `discountAmount` | `BigDecimal` | Yes | — |
| `couponDiscountAmount` | `BigDecimal` | Yes | — |
| `taxAmount` | `BigDecimal` | Yes | — |
| `cgstAmount` | `BigDecimal` | Yes | — |
| `sgstAmount` | `BigDecimal` | Yes | — |
| `igstAmount` | `BigDecimal` | Yes | — |
| `couponCode` | `String` | Yes | — |
| `fulfillmentMode` | `String` | Yes | — |
| `storeId` | `UUID` | Yes | — |
| `paymentStatus` | `String` | Yes | — |
| `refundStatus` | `String` | Yes | — |

**OrderSummary**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `orderNumber` | `String` | Yes | — |
| `userId` | `UUID` | Yes | — |
| `status` | `String` | Yes | — |
| `total` | `BigDecimal` | Yes | — |
| `currency` | `String` | Yes | — |
| `itemCount` | `int` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `paymentStatus` | `String` | Yes | — |
| `refundStatus` | `String` | Yes | — |

**ShipmentResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `shipmentReference` | `String` | Yes | — |
| `orderId` | `UUID` | Yes | — |
| `storeId` | `UUID` | Yes | — |
| `fulfillmentType` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `courierProvider` | `String` | Yes | — |
| `trackingNumber` | `String` | Yes | — |
| `shippingFee` | `BigDecimal` | Yes | — |
| `subsidyAmount` | `BigDecimal` | Yes | — |
| `trackingUrl` | `String` | Yes | — |
| `manualTrackingNote` | `String` | Yes | — |
| `shippedAt` | `Instant` | Yes | — |
| `deliveredAt` | `Instant` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `items` | `List<Map>` | Yes | — |

### 5.18 Payments (M07) — request and response field tables

| Method | Path | Request | Response | Status |
| --- | --- | --- | --- | --- |
| GET | `/admin/payments` | Query: `type?`, `status?`, `query?`, `page=0`, `size=20` | Page of `AdminPaymentRow` (see 5.12) | 200 |
| POST | `/admin/payments/{paymentId}/refunds` | Body: `CreateRefundRequest`; Header: `Idempotency-Key` (optional) | `RefundResponse` | 201 created |
| GET | `/admin/payments/refunds` | Query: `status?`, `paymentId?`, `page=0`, `size=20` | Page of `RefundResponse` (see 5.12) | 200 |
| PATCH | `/admin/payments/refunds/{refundId}/status` | Body: `UpdateRefundStatusRequest` | `RefundResponse` | 200 |
| GET | `/admin/payments/audit` | Query: `paymentId?`, `page=0`, `size=50` | List of `PaymentAuditResponse` | 200 |
| GET | `/admin/payments/reconciliation` | Query: `from?`, `to?` | Object map (see 5.22) | 200 |

**Request bodies — Payments (M07)**

**CreateRefundRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `amount` | `BigDecimal` | No* | — |
| `reason` | `String` | No* | — |
| `idempotencyKey` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**UpdateRefundStatusRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `status` | `String` | No* | — |
| `failureReason` | `String` | No* | — |
| `note` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**Responses — Payments (M07)**

**AdminPaymentRow**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `type` | `String` | Yes | — |
| `paymentReference` | `String` | Yes | — |
| `userId` | `UUID` | Yes | — |
| `relatedId` | `UUID` | Yes | — |
| `relatedReference` | `String` | Yes | — |
| `amount` | `BigDecimal` | Yes | — |
| `currency` | `String` | Yes | — |
| `method` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `providerReference` | `String` | Yes | — |
| `failureReason` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `completedAt` | `Instant` | Yes | — |

**PaymentAuditResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `paymentId` | `UUID` | Yes | — |
| `refundId` | `UUID` | Yes | — |
| `action` | `String` | Yes | — |
| `actorId` | `UUID` | Yes | — |
| `details` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

**RefundResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `refundReference` | `String` | Yes | — |
| `paymentId` | `UUID` | Yes | — |
| `orderId` | `UUID` | Yes | — |
| `userId` | `UUID` | Yes | — |
| `amount` | `BigDecimal` | Yes | — |
| `currency` | `String` | Yes | — |
| `reason` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `gatewayRefundId` | `String` | Yes | — |
| `failureReason` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `completedAt` | `Instant` | Yes | — |

### 5.19 Operations (M08) — request and response field tables

| Method | Path | Request | Response | Status |
| --- | --- | --- | --- | --- |
| GET | `/admin/appointments` | Query: `status?`, `storeId?`, `query?`, `page=0`, `size=20` | Page of `AppointmentSummary` (see 5.12) | 200 |
| GET | `/admin/appointments/{id}` | None | `AppointmentResponse` | 200 |
| PATCH | `/admin/appointments/{id}/reschedule` | Body: `RescheduleBody` | `AppointmentResponse` | 200 |
| PATCH | `/admin/appointments/{id}/status` | Body: `UpdateStatusRequest` | `AppointmentResponse` | 200 |
| GET | `/admin/marketplace` | None | Object map (see 5.22) | 200 |
| POST | `/admin/marketplace/repairs/{id}` | Body: Object map (optional) | `RepairBookingResponse` | 200 |
| POST | `/admin/marketplace/stores/{id}` | Body: Object map (optional) | Object map (see 5.22) | 200 |
| POST | `/admin/marketplace/offers/{id}` | Body: Object map (optional) | Object map (see 5.22) | 200 |
| GET | `/admin/selling-requests` | Query: `status?`, `visitType?`, `query?`, `page=0`, `size=20` | Page of `AdminSummary` (see 5.12) | 200 |
| GET | `/admin/selling-requests/{id}` | None | `AdminDetail` | 200 |
| POST | `/admin/selling-requests/{id}/status` | Body: `StatusUpdateRequest` | `AdminDetail` | 200 |
| POST | `/admin/selling-requests/{id}/notes` | Body: `NotesRequest` | `AdminDetail` | 200 |
| POST | `/admin/selling-requests/{id}/messages` | Body: `MessageRequest` | `AdminDetail` | 200 |
| POST | `/admin/selling-requests/{id}/schedule` | Body: `ScheduleRequest` | `AdminDetail` | 200 |
| POST | `/admin/selling-requests/{id}/inspection/start` | Body: `StartInspectionRequest` (optional) | `AdminDetail` | 200 |
| POST | `/admin/selling-requests/{id}/inspection/complete` | Body: `CompleteInspectionRequest` | `AdminDetail` | 200 |
| POST | `/admin/selling-requests/{id}/collect` | Body: `CollectRequest` (optional) | `AdminDetail` | 200 |
| POST | `/admin/selling-requests/{id}/payment/initiate` | None | `AdminDetail` | 200 |
| POST | `/admin/selling-requests/{id}/payment/record` | Body: `RecordPaymentRequest` | `AdminDetail` | 200 |
| POST | `/admin/selling-requests/{id}/inventory-intake` | None | `AdminDetail` | 201 created |
| POST | `/admin/selling-requests/{id}/corrections` | Body: Object map | Object map (see 5.22) | 201 created |
| GET | `/admin/selling-requests/{id}/corrections` | None | List of maps (see 5.22) | 200 |
| GET | `/admin/selling-requests/reports/acquisition` | Query: `status?`, `format=pdf` | File bytes (PDF/XLSX) | 200 file |
| POST | `/admin/selling-requests/{id}/attachments` | Query: `attachmentType?`; Multipart: `file` (required) | `AttachmentResponse` | 201 created |
| GET | `/admin/selling-requests/{id}/attachments/{attachmentId}/download` | None | File stream | 200 file |
| DELETE | `/admin/selling-requests/{id}/attachments/{attachmentId}` | None | No content | 204 |
| GET | `/admin/stores` | None | List of `StoreResponse` | 200 |
| GET | `/admin/stores/{id}` | None | `StoreResponse` | 200 |
| POST | `/admin/stores` | Body: `StoreRequest` | `StoreResponse` | 201 created |
| PUT | `/admin/stores/{id}` | Body: `StoreRequest` | `StoreResponse` | 200 |
| GET | `/admin/shipping/couriers` | None | List of `CourierProviderResponse` | 200 |
| POST | `/admin/shipping/couriers` | Body: `CourierProviderRequest` | `CourierProviderResponse` | 201 created |
| GET | `/admin/shipping/couriers/{id}` | None | `CourierProviderResponse` | 200 |
| PUT | `/admin/shipping/couriers/{id}` | Body: `CourierProviderRequest` | `CourierProviderResponse` | 200 |
| PATCH | `/admin/shipping/couriers/{id}/active` | Body: Object map | `CourierProviderResponse` | 200 |
| GET | `/admin/shipping/couriers/{id}/regions` | None | List of `CourierRegionResponse` | 200 |
| POST | `/admin/shipping/couriers/{id}/regions` | Body: `CourierRegionRequest` | `CourierRegionResponse` | 201 created |
| GET | `/admin/shipping/courier-regions` | None | List of `CourierRegionResponse` | 200 |
| PATCH | `/admin/shipping/courier-regions/{regionId}/active` | Body: Object map | `CourierRegionResponse` | 200 |
| POST | `/admin/shipping/couriers/select` | Body: `CourierSelectionRequest` | `CourierSelectionResponse` | 200 |
| POST | `/admin/shipping/tracking` | Body: `TrackingUpdateRequest` | `TrackingEventResponse` | 201 created |
| GET | `/admin/shipping/tracking` | Query: `shipmentId` | List of `TrackingEventResponse` | 200 |
| GET | `/admin/inspection-checklists` | Query: `categoryId?` | List of `ChecklistResponse` | 200 |
| POST | `/admin/inspection-checklists` | Body: `ChecklistRequest` | `ChecklistResponse` | 201 created |
| GET | `/admin/inspection-checklists/{id}` | None | `ChecklistResponse` | 200 |
| PATCH | `/admin/inspection-checklists/{id}/active` | Body: Object map | `ChecklistResponse` | 200 |
| GET | `/admin/inspection-checklists/active` | Query: `categoryId` | `ChecklistResponse` | 200 |
| POST | `/admin/selling-requests/{id}/inspections` | Body: `InspectionSubmission` | `InspectionResponse` | 201 created |
| GET | `/admin/selling-requests/{id}/inspections` | None | List of `InspectionResponse` | 200 |
| POST | `/admin/media` | Query: `title?`, `altText?`, `category?`, `visibility?=PUBLIC`; Multipart: `file` | `MediaResponse` | 201 created |
| GET | `/admin/media` | Query: `query?`, `visibility?`, `category?`, `page=0`, `size=20` | Object map (see 5.22) | 200 |
| GET | `/admin/media/{id}` | None | `MediaResponse` | 200 |
| PUT | `/admin/media/{id}` | Body: `MediaMetadataRequest` | `MediaResponse` | 200 |
| PATCH | `/admin/media/{id}/active` | Body: Object map | `MediaResponse` | 200 |
| DELETE | `/admin/media/{id}` | None | No content | 204 no content |
| GET | `/admin/homepage/banners` | None | List of `BannerResponse` | 200 |
| POST | `/admin/homepage/banners` | Body: `BannerRequest` | `BannerResponse` | 201 created |
| PUT | `/admin/homepage/banners/{id}` | Body: `BannerRequest` | `BannerResponse` | 200 |
| PATCH | `/admin/homepage/banners/{id}/active` | Body: Object map | `BannerResponse` | 200 |
| GET | `/admin/homepage/campaigns` | None | List of `CampaignResponse` | 200 |
| POST | `/admin/homepage/campaigns` | Body: `CampaignRequest` | `CampaignResponse` | 201 created |
| PUT | `/admin/homepage/campaigns/{id}` | Body: `CampaignRequest` | `CampaignResponse` | 200 |
| PATCH | `/admin/homepage/campaigns/{id}/active` | Body: Object map | `CampaignResponse` | 200 |
| GET | `/admin/homepage/sections` | None | List of `SectionResponse` | 200 |
| POST | `/admin/homepage/sections` | Body: `SectionRequest` | `SectionResponse` | 201 created |
| PUT | `/admin/homepage/sections/{id}` | Body: `SectionRequest` | `SectionResponse` | 200 |
| PATCH | `/admin/homepage/sections/{id}/active` | Body: Object map | `SectionResponse` | 200 |
| POST | `/admin/homepage/sections/{id}/items` | Body: `SectionItemRequest` | `SectionResponse` | 201 created |
| DELETE | `/admin/homepage/sections/{sectionId}/items/{itemId}` | None | `SectionResponse` | 200 |
| PATCH | `/admin/homepage/sections/{sectionId}/items/{itemId}/active` | Body: Object map | `SectionResponse` | 200 |
| GET | `/admin/suppliers` | Query: `query?` | List of `SupplierResponse` | 200 |
| POST | `/admin/suppliers` | Body: `SupplierRequest` | `SupplierResponse` | 201 created |
| GET | `/admin/suppliers/{id}` | None | `SupplierResponse` | 200 |
| PUT | `/admin/suppliers/{id}` | Body: `SupplierRequest` | `SupplierResponse` | 200 |
| PATCH | `/admin/suppliers/{id}/active` | Body: Object map | `SupplierResponse` | 200 |
| GET | `/admin/suppliers/{id}/history` | None | Object map (see 5.22) | 200 |
| GET | `/admin/purchase-orders` | Query: `supplierId?`, `status?`, `poId?`, `page=0`, `size=20` | Object map (see 5.22) | 200 |
| POST | `/admin/purchase-orders` | Body: `PurchaseOrderRequest` | `PurchaseOrderResponse` | 201 created |
| GET | `/admin/purchase-orders/{id}` | None | `PurchaseOrderResponse` | 200 |
| POST | `/admin/purchase-orders/{id}/approve` | None | `PurchaseOrderResponse` | 200 |
| POST | `/admin/purchase-orders/{id}/cancel` | None | `PurchaseOrderResponse` | 200 |
| POST | `/admin/purchase-orders/{id}/receipts` | Body: `ReceiveRequest` | `ReceiptResponse` | 201 created |
| GET | `/admin/purchase-orders/{id}/receipts` | None | List of `ReceiptResponse` | 200 |
| GET | `/admin/purchase-order-receipts/{receiptId}` | None | `ReceiptResponse` | 200 |
| GET | `/admin/supplier-payments` | Query: `supplierId?`, `purchaseOrderId?`, `status?` | List of `SupplierPaymentResponse` | 200 |
| POST | `/admin/supplier-payments` | Body: `SupplierPaymentRequest` | `SupplierPaymentResponse` | 201 created |
| POST | `/admin/supplier-payments/{id}/reconcile` | Body: Object map (optional) | `SupplierPaymentResponse` | 200 |
| GET | `/admin/procurement/reports` | Query: `from?`, `to?`, `supplierId?` | Object map (see 5.22) | 200 |

**Request bodies — Operations (M08)**

**BannerRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `title` | `String` | No* | — |
| `imageMediaId` | `UUID` | No* | — |
| `targetUrl` | `String` | No* | — |
| `startsAt` | `String` | No* | — |
| `endsAt` | `String` | No* | — |
| `displayOrder` | `Integer` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**CampaignRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `name` | `String` | No* | — |
| `description` | `String` | No* | — |
| `startsAt` | `String` | No* | — |
| `endsAt` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**ChecklistRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `categoryId` | `UUID` | No* | — |
| `name` | `String` | No* | — |
| `items` | `List<ChecklistItemRequest>` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**CollectRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `receiptReference` | `String` | No* | — |
| `notes` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**CompleteInspectionRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `result` | `String` | No* | — |
| `findings` | `String` | No* | — |
| `tests` | `Map` | No* | — |
| `photos` | `List<String>` | No* | — |
| `customerVisibleMessage` | `String` | No* | — |
| `internalNotes` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**CourierProviderRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `code` | `String` | No* | — |
| `name` | `String` | No* | — |
| `trackingUrlTemplate` | `String` | No* | — |
| `apiBaseUrl` | `String` | No* | — |
| `apiKeyConfigRef` | `String` | No* | — |
| `manualSelectionAllowed` | `Boolean` | No* | — |
| `automaticSelection` | `Boolean` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**CourierRegionRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `state` | `String` | No* | — |
| `city` | `String` | No* | — |
| `pincodePrefix` | `String` | No* | — |
| `baseCost` | `BigDecimal` | No* | — |
| `etaMinDays` | `Integer` | No* | — |
| `etaMaxDays` | `Integer` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**CourierSelectionRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `state` | `String` | No* | — |
| `city` | `String` | No* | — |
| `pincode` | `String` | No* | — |
| `preferredProviderCode` | `String` | No* | — |
| `overrideProviderCode` | `String` | No* | — |
| `includeManual` | `Boolean` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**InspectionSubmission**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `checklistId` | `UUID` | No* | — |
| `outcome` | `String` | No* | — |
| `findings` | `String` | No* | — |
| `responses` | `Map` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**MediaMetadataRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `title` | `String` | No* | — |
| `altText` | `String` | No* | — |
| `category` | `String` | No* | — |
| `metadata` | `Map` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**MessageRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `message` | `String` | No* | — |
| `visibility` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**NotesRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `internalNotes` | `String` | No* | — |
| `customerVisibleMessage` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**PurchaseOrderRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `supplierId` | `UUID` | No* | — |
| `currency` | `String` | No* | — |
| `shippingAmount` | `BigDecimal` | No* | — |
| `expectedDelivery` | `String` | No* | — |
| `warehouseId` | `UUID` | No* | — |
| `notes` | `String` | No* | — |
| `items` | `List<ItemRequest>` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**ReceiveRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `idempotencyKey` | `String` | No* | — |
| `notes` | `String` | No* | — |
| `items` | `List<ReceiptItem>` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**RecordPaymentRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `outcome` | `String` | No* | — |
| `method` | `String` | No* | — |
| `reference` | `String` | No* | — |
| `failureReason` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**RescheduleBody**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `scheduledStart` | `Instant` | No* | — |
| `scheduledEnd` | `Instant` | No* | — |
| `storeId` | `UUID` | No* | — |
| `notes` | `String` | No* | — |
| `reason` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**ScheduleRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `scheduledStart` | `Instant` | No* | — |
| `scheduledEnd` | `Instant` | No* | — |
| `storeId` | `UUID` | No* | — |
| `notes` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**SectionItemRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `productId` | `UUID` | No* | — |
| `categoryId` | `UUID` | No* | — |
| `bannerId` | `UUID` | No* | — |
| `campaignId` | `UUID` | No* | — |
| `mediaId` | `UUID` | No* | — |
| `displayOrder` | `Integer` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**SectionRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `sectionKey` | `String` | No* | — |
| `title` | `String` | No* | — |
| `sectionType` | `String` | No* | — |
| `displayOrder` | `Integer` | No* | — |
| `startsAt` | `String` | No* | — |
| `endsAt` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**StartInspectionRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `notes` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**StatusUpdateRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `status` | `String` | No* | — |
| `note` | `String` | No* | — |
| `customerVisibleMessage` | `String` | No* | — |
| `internalNote` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**StoreRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `code` | `String` | No* | — |
| `name` | `String` | No* | — |
| `addressLine1` | `String` | No* | — |
| `addressLine2` | `String` | No* | — |
| `city` | `String` | No* | — |
| `state` | `String` | No* | — |
| `pincode` | `String` | No* | — |
| `phone` | `String` | No* | — |
| `email` | `String` | No* | — |
| `workingDays` | `String` | No* | — |
| `openTime` | `LocalTime` | No* | — |
| `closeTime` | `LocalTime` | No* | — |
| `slotDurationMinutes` | `Integer` | No* | — |
| `maxBookingsPerSlot` | `Integer` | No* | — |
| `latitude` | `BigDecimal` | No* | — |
| `longitude` | `BigDecimal` | No* | — |
| `active` | `Boolean` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**SupplierPaymentRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `supplierId` | `UUID` | No* | — |
| `purchaseOrderId` | `UUID` | No* | — |
| `amount` | `BigDecimal` | No* | — |
| `currency` | `String` | No* | — |
| `method` | `String` | No* | — |
| `providerReference` | `String` | No* | — |
| `paidAt` | `Instant` | No* | — |
| `notes` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**SupplierRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `supplierCode` | `String` | No* | — |
| `name` | `String` | No* | — |
| `contactPerson` | `String` | No* | — |
| `email` | `String` | No* | — |
| `phone` | `String` | No* | — |
| `address` | `String` | No* | — |
| `gstin` | `String` | No* | — |
| `paymentTerms` | `String` | No* | — |
| `notes` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**TrackingUpdateRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `shipmentId` | `UUID` | No* | — |
| `courierCode` | `String` | No* | — |
| `trackingNumber` | `String` | No* | — |
| `status` | `String` | No* | — |
| `location` | `String` | No* | — |
| `remarks` | `String` | No* | — |
| `eventTime` | `OffsetDateTime` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**UpdateStatusRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `status` | `String` | No* | — |
| `reason` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**Responses — Operations (M08)**

**AdminDetail**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `requestReference` | `String` | Yes | — |
| `customerId` | `UUID` | Yes | — |
| `status` | `String` | Yes | — |
| `deviceCategory` | `String` | Yes | — |
| `brand` | `String` | Yes | — |
| `model` | `String` | Yes | — |
| `variant` | `String` | Yes | — |
| `storage` | `String` | Yes | — |
| `purchaseYear` | `Integer` | Yes | — |
| `imeiSerial` | `String` | Yes | — |
| `conditionChecklist` | `Map` | Yes | — |
| `accessories` | `List<String>` | Yes | — |
| `customerNotes` | `String` | Yes | — |
| `visitType` | `String` | Yes | — |
| `preferredStoreId` | `UUID` | Yes | — |
| `preferredStart` | `Instant` | Yes | — |
| `preferredEnd` | `Instant` | Yes | — |
| `addressLine1` | `String` | Yes | — |
| `addressLine2` | `String` | Yes | — |
| `city` | `String` | Yes | — |
| `state` | `String` | Yes | — |
| `pincode` | `String` | Yes | — |
| `customerName` | `String` | Yes | — |
| `customerPhone` | `String` | Yes | — |
| `customerEmail` | `String` | Yes | — |
| `customerVisibleMessage` | `String` | Yes | — |
| `internalNotes` | `String` | Yes | — |
| `offerAmount` | `BigDecimal` | Yes | — |
| `offerCurrency` | `String` | Yes | — |
| `offerNotes` | `String` | Yes | — |
| `offerMadeAt` | `Instant` | Yes | — |
| `offerMadeBy` | `UUID` | Yes | — |
| `customerDecision` | `String` | Yes | — |
| `customerDecisionAt` | `Instant` | Yes | — |
| `customerDecisionNote` | `String` | Yes | — |
| `offerVersion` | `int` | Yes | — |
| `inspectionStartedAt` | `Instant` | Yes | — |
| `inspectionCompletedAt` | `Instant` | Yes | — |
| `inspectedBy` | `UUID` | Yes | — |
| `inspectionResult` | `String` | Yes | — |
| `inspectionFindings` | `String` | Yes | — |
| `inspectionTests` | `Map` | Yes | — |
| `inspectionPhotos` | `List<String>` | Yes | — |
| `collectedBy` | `UUID` | Yes | — |
| `collectedAt` | `Instant` | Yes | — |
| `collectionReceipt` | `String` | Yes | — |
| `rejectionReason` | `String` | Yes | — |
| `cancellationReason` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `allowedTransitions` | `List<String>` | Yes | — |
| `genericTransitions` | `List<String>` | Yes | — |
| `timeline` | `List<AdminTimelineEntry>` | Yes | — |
| `messages` | `List<MessageResponse>` | Yes | — |
| `attachments` | `List<AttachmentResponse>` | Yes | — |
| `audit` | `List<AuditEntry>` | Yes | — |
| `appointment` | `AppointmentResponse` | Yes | — |

**AdminSummary**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `requestReference` | `String` | Yes | — |
| `customerId` | `UUID` | Yes | — |
| `customerName` | `String` | Yes | — |
| `customerPhone` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `deviceCategory` | `String` | Yes | — |
| `brand` | `String` | Yes | — |
| `model` | `String` | Yes | — |
| `visitType` | `String` | Yes | — |
| `preferredStart` | `Instant` | Yes | — |
| `offerAmount` | `BigDecimal` | Yes | — |
| `offerCurrency` | `String` | Yes | — |
| `customerDecision` | `String` | Yes | — |
| `attachmentCount` | `int` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**AppointmentResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `sellingRequestId` | `UUID` | Yes | — |
| `sellingRequestReference` | `String` | Yes | — |
| `customerId` | `UUID` | Yes | — |
| `customerName` | `String` | Yes | — |
| `customerPhone` | `String` | Yes | — |
| `storeId` | `UUID` | Yes | — |
| `storeName` | `String` | Yes | — |
| `storeCity` | `String` | Yes | — |
| `storeAddress` | `String` | Yes | — |
| `storePhone` | `String` | Yes | — |
| `visitType` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `scheduledStart` | `Instant` | Yes | — |
| `scheduledEnd` | `Instant` | Yes | — |
| `addressLine1` | `String` | Yes | — |
| `addressLine2` | `String` | Yes | — |
| `city` | `String` | Yes | — |
| `state` | `String` | Yes | — |
| `pincode` | `String` | Yes | — |
| `notes` | `String` | Yes | — |
| `rescheduleCount` | `int` | Yes | — |
| `cancellationReason` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `history` | `List<HistoryResponse>` | Yes | — |

**AppointmentSummary**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `sellingRequestId` | `UUID` | Yes | — |
| `sellingRequestReference` | `String` | Yes | — |
| `customerId` | `UUID` | Yes | — |
| `customerName` | `String` | Yes | — |
| `customerPhone` | `String` | Yes | — |
| `visitType` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `storeId` | `UUID` | Yes | — |
| `storeName` | `String` | Yes | — |
| `storeCity` | `String` | Yes | — |
| `scheduledStart` | `Instant` | Yes | — |
| `scheduledEnd` | `Instant` | Yes | — |
| `city` | `String` | Yes | — |
| `pincode` | `String` | Yes | — |
| `rescheduleCount` | `int` | Yes | — |

**AttachmentResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `attachmentType` | `String` | Yes | — |
| `originalFilename` | `String` | Yes | — |
| `contentType` | `String` | Yes | — |
| `sizeBytes` | `long` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `downloadUrl` | `String` | Yes | — |

**BannerResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `title` | `String` | Yes | — |
| `imageMediaId` | `UUID` | Yes | — |
| `imageUrl` | `String` | Yes | — |
| `targetUrl` | `String` | Yes | — |
| `startsAt` | `Instant` | Yes | — |
| `endsAt` | `Instant` | Yes | — |
| `displayOrder` | `int` | Yes | — |
| `active` | `boolean` | Yes | — |
| `createdBy` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**CampaignResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `name` | `String` | Yes | — |
| `description` | `String` | Yes | — |
| `startsAt` | `Instant` | Yes | — |
| `endsAt` | `Instant` | Yes | — |
| `active` | `boolean` | Yes | — |
| `createdBy` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**ChecklistResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `categoryId` | `UUID` | Yes | — |
| `version` | `int` | Yes | — |
| `name` | `String` | Yes | — |
| `active` | `boolean` | Yes | — |
| `createdBy` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `items` | `List<ChecklistItemResponse>` | Yes | — |

**CourierProviderResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `code` | `String` | Yes | — |
| `name` | `String` | Yes | — |
| `trackingUrlTemplate` | `String` | Yes | — |
| `apiBaseUrl` | `String` | Yes | — |
| `apiKeyConfigRef` | `String` | Yes | — |
| `manualSelectionAllowed` | `boolean` | Yes | — |
| `automaticSelection` | `boolean` | Yes | — |
| `active` | `boolean` | Yes | — |
| `createdBy` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**CourierRegionResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `courierId` | `UUID` | Yes | — |
| `state` | `String` | Yes | — |
| `city` | `String` | Yes | — |
| `pincodePrefix` | `String` | Yes | — |
| `baseCost` | `BigDecimal` | Yes | — |
| `etaMinDays` | `int` | Yes | — |
| `etaMaxDays` | `int` | Yes | — |
| `active` | `boolean` | Yes | — |

**CourierSelectionResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `provider` | `CourierProviderResponse` | Yes | — |
| `region` | `CourierRegionResponse` | Yes | — |
| `cost` | `BigDecimal` | Yes | — |
| `etaMinDays` | `Integer` | Yes | — |
| `etaMaxDays` | `Integer` | Yes | — |
| `rule` | `String` | Yes | — |
| `evaluatedProviderCodes` | `List<String>` | Yes | — |

**InspectionResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `sellingRequestId` | `UUID` | Yes | — |
| `checklistId` | `UUID` | Yes | — |
| `checklistVersion` | `int` | Yes | — |
| `outcome` | `String` | Yes | — |
| `findings` | `String` | Yes | — |
| `responses` | `Map` | Yes | — |
| `inspectorId` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

**MediaResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `storageKey` | `String` | Yes | — |
| `originalFilename` | `String` | Yes | — |
| `contentType` | `String` | Yes | — |
| `sizeBytes` | `long` | Yes | — |
| `title` | `String` | Yes | — |
| `altText` | `String` | Yes | — |
| `category` | `String` | Yes | — |
| `visibility` | `String` | Yes | — |
| `metadata` | `String` | Yes | — |
| `active` | `boolean` | Yes | — |
| `uploadedBy` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `referenceCount` | `int` | Yes | — |
| `contentUrl` | `String` | Yes | — |

**PurchaseOrderResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `poNumber` | `String` | Yes | — |
| `supplierId` | `UUID` | Yes | — |
| `status` | `String` | Yes | — |
| `currency` | `String` | Yes | — |
| `subtotal` | `BigDecimal` | Yes | — |
| `taxAmount` | `BigDecimal` | Yes | — |
| `shippingAmount` | `BigDecimal` | Yes | — |
| `totalAmount` | `BigDecimal` | Yes | — |
| `expectedDelivery` | `LocalDate` | Yes | — |
| `warehouseId` | `UUID` | Yes | — |
| `notes` | `String` | Yes | — |
| `createdBy` | `UUID` | Yes | — |
| `approvedBy` | `UUID` | Yes | — |
| `approvedAt` | `Instant` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `items` | `List<PurchaseOrderItemResponse>` | Yes | — |

**ReceiptResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `receiptReference` | `String` | Yes | — |
| `purchaseOrderId` | `UUID` | Yes | — |
| `idempotencyKey` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `failureReason` | `String` | Yes | — |
| `receivedBy` | `UUID` | Yes | — |
| `receivedAt` | `Instant` | Yes | — |
| `notes` | `String` | Yes | — |
| `items` | `List<Map>` | Yes | — |

**RepairBookingResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `device` | `String` | Yes | — |
| `issue` | `String` | Yes | — |
| `estimate` | `BigDecimal` | Yes | — |
| `status` | `String` | Yes | — |
| `date` | `LocalDate` | Yes | — |
| `slot` | `String` | Yes | — |

**SectionResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `sectionKey` | `String` | Yes | — |
| `title` | `String` | Yes | — |
| `sectionType` | `String` | Yes | — |
| `displayOrder` | `int` | Yes | — |
| `startsAt` | `Instant` | Yes | — |
| `endsAt` | `Instant` | Yes | — |
| `active` | `boolean` | Yes | — |
| `createdBy` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `items` | `List<SectionItemResponse>` | Yes | — |

**StoreResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `code` | `String` | Yes | — |
| `name` | `String` | Yes | — |
| `addressLine1` | `String` | Yes | — |
| `addressLine2` | `String` | Yes | — |
| `city` | `String` | Yes | — |
| `state` | `String` | Yes | — |
| `pincode` | `String` | Yes | — |
| `phone` | `String` | Yes | — |
| `email` | `String` | Yes | — |
| `workingDays` | `String` | Yes | — |
| `openTime` | `LocalTime` | Yes | — |
| `closeTime` | `LocalTime` | Yes | — |
| `slotDurationMinutes` | `int` | Yes | — |
| `maxBookingsPerSlot` | `int` | Yes | — |
| `latitude` | `BigDecimal` | Yes | — |
| `longitude` | `BigDecimal` | Yes | — |
| `active` | `boolean` | Yes | — |

**SupplierPaymentResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `paymentReference` | `String` | Yes | — |
| `supplierId` | `UUID` | Yes | — |
| `purchaseOrderId` | `UUID` | Yes | — |
| `amount` | `BigDecimal` | Yes | — |
| `currency` | `String` | Yes | — |
| `method` | `String` | Yes | — |
| `providerReference` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `paidAt` | `Instant` | Yes | — |
| `reconciledBy` | `UUID` | Yes | — |
| `reconciledAt` | `Instant` | Yes | — |
| `notes` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

**SupplierResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `supplierCode` | `String` | Yes | — |
| `name` | `String` | Yes | — |
| `contactPerson` | `String` | Yes | — |
| `email` | `String` | Yes | — |
| `phone` | `String` | Yes | — |
| `address` | `String` | Yes | — |
| `gstin` | `String` | Yes | — |
| `paymentTerms` | `String` | Yes | — |
| `active` | `boolean` | Yes | — |
| `notes` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**TrackingEventResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `shipmentId` | `UUID` | Yes | — |
| `courierCode` | `String` | Yes | — |
| `trackingNumber` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `location` | `String` | Yes | — |
| `remarks` | `String` | Yes | — |
| `source` | `String` | Yes | — |
| `eventTime` | `Instant` | Yes | — |
| `recordedBy` | `UUID` | Yes | — |
| `trackingUrl` | `String` | Yes | — |

### 5.20 Support, returns, warranty, notifications (M09) — request and response field tables

| Method | Path | Request | Response | Status |
| --- | --- | --- | --- | --- |
| GET | `/admin/support/tickets` | Query: `status?`, `query?`, `page=0`, `size=20` | Page of `TicketSummary` (see 5.12) | 200 |
| GET | `/admin/support/tickets/{id}` | None | `TicketDetail` | 200 |
| PATCH | `/admin/support/tickets/{id}/status` | Body: `UpdateStatusRequest` | `TicketDetail` | 200 |
| POST | `/admin/support/tickets/{id}/messages` | Body: `AddMessageRequest` | `TicketDetail` | 200 |
| GET | `/admin/notifications/templates` | None | List of `TemplateResponse` | 200 |
| POST | `/admin/notifications/templates` | Body: `TemplateRequest` | `TemplateResponse` | 201 created |
| GET | `/admin/notifications/templates/{id}` | None | `TemplateResponse` | 200 |
| PUT | `/admin/notifications/templates/{id}` | Body: `TemplateRequest` | `TemplateResponse` | 200 |
| PATCH | `/admin/notifications/templates/{id}/active` | Body: Object map | `TemplateResponse` | 200 |
| GET | `/admin/notifications/templates/{id}/versions` | None | List of maps (see 5.22) | 200 |
| GET | `/admin/notifications/templates/{id}/audit` | None | List of maps (see 5.22) | 200 |
| PUT | `/admin/notifications/recipients` | Body: `AdminRecipientRequest` | `AdminRecipientResponse` | 200 |
| GET | `/admin/notifications/recipients` | None | List of `AdminRecipientResponse` | 200 |
| GET | `/admin/notification-delivery-logs` | Query: `status?`, `channel?`, `category?`, `userId?`, `page=0`, `size=20` | Page of `DeliveryResponse` (see 5.12) | 200 |
| GET | `/admin/notification-delivery-logs/{id}` | None | `DeliveryResponse` | 200 |
| POST | `/admin/notification-delivery-logs/{id}/retry` | None | `DeliveryResponse` | 200 |
| GET | `/admin/return-policies` | Query: `categoryId?` | List of `ReturnPolicyResponse` | 200 |
| POST | `/admin/return-policies` | Body: `ReturnPolicyRequest` | `ReturnPolicyResponse` | 201 created |
| POST | `/admin/return-policies/{id}/active` | Body: Object map | `ReturnPolicyResponse` | 200 |
| GET | `/admin/returns` | Query: `status?`, `orderId?`, `page=0`, `size=20` | Object map (see 5.22) | 200 |
| GET | `/admin/returns/{id}` | None | `ReturnDetail` | 200 |
| POST | `/admin/returns/{id}/pickup` | Body: `SchedulePickupRequest` | `ReturnDetail` | 200 |
| POST | `/admin/returns/{id}/received` | Body: Object map (optional) | `ReturnDetail` | 200 |
| POST | `/admin/returns/{id}/inspections` | Body: `InspectionRequest` | `ReturnDetail` | 200 |
| POST | `/admin/returns/{id}/decision` | Body: `DecisionRequest` | `ReturnDetail` | 200 |
| POST | `/admin/returns/{id}/refund` | None | `ReturnDetail` | 200 |
| GET | `/admin/warranty/policies` | Query: `categoryId?` | List of `PolicyResponse` | 200 |
| POST | `/admin/warranty/policies` | Body: `PolicyRequest` | `PolicyResponse` | 201 created |
| POST | `/admin/warranty/policies/{id}/active` | Body: Object map | `PolicyResponse` | 200 |
| GET | `/admin/warranty/claims` | Query: `status?`, `page=0`, `size=20` | Object map (see 5.22) | 200 |
| GET | `/admin/warranty/claims/{id}` | None | `ClaimDetail` | 200 |
| POST | `/admin/warranty/claims/{id}/appointments` | Body: `AppointmentRequest` | `ClaimDetail` | 200 |
| POST | `/admin/warranty/claims/{id}/inspection` | Body: `InspectionRequest` | `ClaimDetail` | 200 |
| POST | `/admin/warranty/claims/{id}/resolution` | Body: `ResolutionRequest` | `ClaimDetail` | 200 |
| POST | `/admin/warranty/claims/{id}/additional-charge` | Body: Object map | `ClaimDetail` | 200 |
| POST | `/admin/warranty/claims/{id}/refund` | None | `ClaimDetail` | 200 |
| POST | `/admin/warranty/claims/{id}/cost` | Body: `CostRequest` | `ClaimDetail` | 200 |
| POST | `/admin/warranty/claims/{id}/close` | None | `ClaimDetail` | 200 |
| GET | `/admin/warranty/reports` | Query: `from?`, `to?` | Object map (see 5.22) | 200 |

**Request bodies — Support, returns, warranty, notifications (M09)**

**AddMessageRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `message` | `String` | No* | — |
| `internal` | `Boolean` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**AdminRecipientRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `eventCategory` | `String` | No* | — |
| `email` | `String` | No* | — |
| `mobile` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**AppointmentRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `mode` | `String` | No* | — |
| `scheduledAt` | `OffsetDateTime` | No* | — |
| `storeId` | `UUID` | No* | — |
| `pickupAddress` | `String` | No* | — |
| `notes` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**CostRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `costAmount` | `BigDecimal` | No* | — |
| `costNotes` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**DecisionRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `decision` | `String` | No* | — |
| `note` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**InspectionRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `outcome` | `String` | No* | — |
| `notes` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**PolicyRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `categoryId` | `UUID` | No* | — |
| `effectiveFrom` | `String` | No* | — |
| `effectiveTo` | `String` | No* | — |
| `warrantyMonths` | `Integer` | No* | — |
| `policyText` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**ResolutionRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `resolution` | `String` | No* | — |
| `resolutionNotes` | `String` | No* | — |
| `additionalChargeRequired` | `Boolean` | No* | — |
| `additionalChargeAmount` | `BigDecimal` | No* | — |
| `refundAmount` | `BigDecimal` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**ReturnPolicyRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `categoryId` | `UUID` | No* | — |
| `effectiveFrom` | `String` | No* | — |
| `effectiveTo` | `String` | No* | — |
| `returnWindowDays` | `Integer` | No* | — |
| `fullRefundAllowed` | `Boolean` | No* | — |
| `partialRefundAllowed` | `Boolean` | No* | — |
| `restockingFeePercent` | `BigDecimal` | No* | — |
| `policyText` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**SchedulePickupRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `pickupScheduledAt` | `OffsetDateTime` | No* | — |
| `pickupAddress` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**TemplateRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `templateKey` | `String` | No* | — |
| `name` | `String` | No* | — |
| `channel` | `String` | No* | — |
| `eventCategory` | `String` | No* | — |
| `subjectTemplate` | `String` | No* | — |
| `bodyTemplate` | `String` | No* | — |
| `critical` | `Boolean` | No* | — |
| `active` | `Boolean` | No* | — |
| `changeNote` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**UpdateStatusRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `status` | `String` | No* | — |
| `note` | `String` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**Responses — Support, returns, warranty, notifications (M09)**

**AdminRecipientResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `adminId` | `UUID` | Yes | — |
| `eventCategory` | `String` | Yes | — |
| `email` | `String` | Yes | — |
| `mobile` | `String` | Yes | — |
| `active` | `boolean` | Yes | — |

**ClaimDetail**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `claimReference` | `String` | Yes | — |
| `entitlementId` | `UUID` | Yes | — |
| `userId` | `UUID` | Yes | — |
| `issueDescription` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `resolution` | `String` | Yes | — |
| `resolutionNotes` | `String` | Yes | — |
| `inspectionOutcome` | `String` | Yes | — |
| `inspectionNotes` | `String` | Yes | — |
| `additionalChargeRequired` | `boolean` | Yes | — |
| `additionalChargeAmount` | `BigDecimal` | Yes | — |
| `additionalChargeStatus` | `String` | Yes | — |
| `refundAmount` | `BigDecimal` | Yes | — |
| `costAmount` | `BigDecimal` | Yes | — |
| `costNotes` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `closedAt` | `Instant` | Yes | — |
| `events` | `List<Map>` | Yes | — |
| `appointments` | `List<Map>` | Yes | — |

**DeliveryResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `deliveryReference` | `String` | Yes | — |
| `templateKey` | `String` | Yes | — |
| `eventCategory` | `String` | Yes | — |
| `notificationType` | `String` | Yes | — |
| `critical` | `boolean` | Yes | — |
| `userId` | `UUID` | Yes | — |
| `recipientAddress` | `String` | Yes | — |
| `channel` | `String` | Yes | — |
| `subject` | `String` | Yes | — |
| `body` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `attemptCount` | `int` | Yes | — |
| `maxRetries` | `int` | Yes | — |
| `retryIntervalSeconds` | `int` | Yes | — |
| `nextRetryAt` | `Instant` | Yes | — |
| `lastFailureReason` | `String` | Yes | — |
| `escalationLevel` | `int` | Yes | — |
| `escalatedAt` | `Instant` | Yes | — |
| `dedupeKey` | `String` | Yes | — |
| `relatedEntityType` | `String` | Yes | — |
| `relatedEntityId` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `sentAt` | `Instant` | Yes | — |

**PolicyResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `categoryId` | `UUID` | Yes | — |
| `version` | `int` | Yes | — |
| `effectiveFrom` | `LocalDate` | Yes | — |
| `effectiveTo` | `LocalDate` | Yes | — |
| `warrantyMonths` | `int` | Yes | — |
| `policyText` | `String` | Yes | — |
| `active` | `boolean` | Yes | — |
| `createdBy` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

**ReturnDetail**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `returnReference` | `String` | Yes | — |
| `orderId` | `UUID` | Yes | — |
| `orderNumber` | `String` | Yes | — |
| `userId` | `UUID` | Yes | — |
| `status` | `String` | Yes | — |
| `returnMethod` | `String` | Yes | — |
| `pickupAddress` | `String` | Yes | — |
| `pickupScheduledAt` | `Instant` | Yes | — |
| `reason` | `String` | Yes | — |
| `policyId` | `UUID` | Yes | — |
| `policyVersion` | `Integer` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `items` | `List<ReturnItemResponse>` | Yes | — |
| `inspections` | `List<InspectionResponse>` | Yes | — |
| `refund` | `Map` | Yes | — |

**ReturnPolicyResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `categoryId` | `UUID` | Yes | — |
| `version` | `int` | Yes | — |
| `effectiveFrom` | `LocalDate` | Yes | — |
| `effectiveTo` | `LocalDate` | Yes | — |
| `returnWindowDays` | `int` | Yes | — |
| `fullRefundAllowed` | `boolean` | Yes | — |
| `partialRefundAllowed` | `boolean` | Yes | — |
| `restockingFeePercent` | `BigDecimal` | Yes | — |
| `policyText` | `String` | Yes | — |
| `active` | `boolean` | Yes | — |
| `createdBy` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

**TemplateResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `templateKey` | `String` | Yes | — |
| `name` | `String` | Yes | — |
| `channel` | `String` | Yes | — |
| `eventCategory` | `String` | Yes | — |
| `subjectTemplate` | `String` | Yes | — |
| `bodyTemplate` | `String` | Yes | — |
| `critical` | `boolean` | Yes | — |
| `active` | `boolean` | Yes | — |
| `currentVersion` | `int` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**TicketDetail**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `ticketReference` | `String` | Yes | — |
| `userId` | `UUID` | Yes | — |
| `subject` | `String` | Yes | — |
| `category` | `String` | Yes | — |
| `description` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `resolvedAt` | `Instant` | Yes | — |
| `messages` | `List<MessageResponse>` | Yes | — |

**TicketSummary**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `ticketReference` | `String` | Yes | — |
| `userId` | `UUID` | Yes | — |
| `subject` | `String` | Yes | — |
| `category` | `String` | Yes | — |
| `description` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |
| `resolvedAt` | `Instant` | Yes | — |

### 5.21 Reporting (M10) — request and response field tables

| Method | Path | Request | Response | Status |
| --- | --- | --- | --- | --- |
| GET | `/admin/analytics/overview` | None | `Overview` | 200 |
| GET | `/admin/analytics/customers` | None | `Section` | 200 |
| GET | `/admin/analytics/catalog` | None | `Section` | 200 |
| GET | `/admin/analytics/inventory` | None | `Section` | 200 |
| GET | `/admin/analytics/orders` | None | `Section` | 200 |
| GET | `/admin/analytics/payments` | None | `Section` | 200 |
| GET | `/admin/analytics/acquisitions` | None | `Section` | 200 |
| GET | `/admin/analytics/support` | None | `Section` | 200 |
| GET | `/admin/analytics/notifications` | None | `Section` | 200 |
| GET | `/admin/reports/overview` | None | `Overview` | 200 |
| GET | `/admin/reports/{reportType}` | Query: `from?`, `to?`, `categoryId?`, `storeId?`, `persist=false` | Object map (see 5.22) | 200 |
| GET | `/admin/reports/snapshots/history` | Query: `reportType?`, `page=0`, `size=20` | List of maps (see 5.22) | 200 |
| GET | `/admin/reports/{reportType}/export` | Query: `format`, `from?`, `to?`, `categoryId?`, `storeId?` | File bytes (PDF/XLSX) | 200 file |

**Responses — Reporting (M10)**

**Overview**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `generatedAt` | `Instant` | Yes | — |
| `degraded` | `boolean` | Yes | — |
| `sections` | `Map<String, Section>` | Yes | — |

**Section**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `service` | `String` | Yes | — |
| `section` | `String` | Yes | — |
| `available` | `boolean` | Yes | — |
| `data` | `Map` | Yes | — |
| `httpStatus` | `Integer` | Yes | — |
| `error` | `String` | Yes | — |

### 5.22 Nested DTOs, object map bodies and map responses

Some admin endpoints do not use a named DTO for the body or response. Their exact shapes are below.

#### Nested DTO field tables

These DTOs are nested inside the request and response field tables in sections 5.13 to 5.21. They are grouped here so each type has one field table.

**AdminTimelineEntry**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `fromStatus` | `String` | Yes | — |
| `toStatus` | `String` | Yes | — |
| `description` | `String` | Yes | — |
| `internalNote` | `String` | Yes | — |
| `actorId` | `UUID` | Yes | — |
| `actorRole` | `String` | Yes | — |
| `occurredAt` | `Instant` | Yes | — |

**AuditEntry**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `action` | `String` | Yes | — |
| `actorId` | `UUID` | Yes | — |
| `actorRole` | `String` | Yes | — |
| `details` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

**ChecklistItemRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `itemKey` | `String` | No* | — |
| `label` | `String` | No* | — |
| `description` | `String` | No* | — |
| `responseType` | `String` | No* | — |
| `options` | `List<String>` | No* | — |
| `required` | `Boolean` | No* | — |
| `displayOrder` | `Integer` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**ChecklistItemResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `itemKey` | `String` | Yes | — |
| `label` | `String` | Yes | — |
| `description` | `String` | Yes | — |
| `responseType` | `String` | Yes | — |
| `options` | `List<String>` | Yes | — |
| `required` | `boolean` | Yes | — |
| `displayOrder` | `int` | Yes | — |

**DeviceResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `unitCode` | `String` | Yes | — |
| `sourceType` | `String` | Yes | — |
| `supplierReceiptId` | `UUID` | Yes | — |
| `sellingRequestId` | `UUID` | Yes | — |
| `sellingRequestReference` | `String` | Yes | — |
| `customerId` | `UUID` | Yes | — |
| `customerName` | `String` | Yes | — |
| `customerPhone` | `String` | Yes | — |
| `customerCity` | `String` | Yes | — |
| `customerState` | `String` | Yes | — |
| `catalogProductId` | `UUID` | Yes | — |
| `sku` | `String` | Yes | — |
| `deviceCategory` | `String` | Yes | — |
| `brand` | `String` | Yes | — |
| `model` | `String` | Yes | — |
| `variant` | `String` | Yes | — |
| `storage` | `String` | Yes | — |
| `purchaseYear` | `Integer` | Yes | — |
| `imei` | `String` | Yes | — |
| `serialNumber` | `String` | Yes | — |
| `acquisitionCost` | `BigDecimal` | Yes | — |
| `currency` | `String` | Yes | — |
| `conditionGrade` | `String` | Yes | — |
| `inspectionResult` | `String` | Yes | — |
| `inspectionFindings` | `String` | Yes | — |
| `inspectionTests` | `Object` | Yes | — |
| `conditionChecklist` | `Object` | Yes | — |
| `qualityStatus` | `String` | Yes | — |
| `refurbishmentStatus` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `warehouse` | `WarehouseRef` | Yes | — |
| `notes` | `String` | Yes | — |
| `createdBy` | `UUID` | Yes | — |
| `updatedBy` | `UUID` | Yes | — |
| `createdAt` | `Instant` | Yes | — |
| `updatedAt` | `Instant` | Yes | — |

**FulfillmentItemRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `orderItemId` | `UUID` | No* | — |
| `quantity` | `Integer` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**HistoryResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `event` | `String` | Yes | — |
| `previousStart` | `Instant` | Yes | — |
| `newStart` | `Instant` | Yes | — |
| `previousStoreId` | `UUID` | Yes | — |
| `newStoreId` | `UUID` | Yes | — |
| `reason` | `String` | Yes | — |
| `actorId` | `UUID` | Yes | — |
| `actorRole` | `String` | Yes | — |
| `occurredAt` | `Instant` | Yes | — |

**ItemRequest**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `productId` | `UUID` | No* | — |
| `sku` | `String` | No* | — |
| `description` | `String` | No* | — |
| `deviceCategory` | `String` | No* | — |
| `brand` | `String` | No* | — |
| `model` | `String` | No* | — |
| `conditionGrade` | `String` | No* | — |
| `serialNumbers` | `List<String>` | No* | — |
| `imeiNumbers` | `List<String>` | No* | — |
| `quantityOrdered` | `Integer` | No* | — |
| `unitCost` | `BigDecimal` | No* | — |
| `taxRate` | `BigDecimal` | No* | — |

_No Bean Validation annotations on this DTO. The service still checks required values in code and can return `400`._

**MessageResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `authorId` | `UUID` | Yes | — |
| `authorRole` | `String` | Yes | — |
| `visibility` | `String` | Yes | — |
| `message` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

**MovementResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `movementType` | `String` | Yes | — |
| `fromStatus` | `String` | Yes | — |
| `toStatus` | `String` | Yes | — |
| `fromWarehouseId` | `UUID` | Yes | — |
| `toWarehouseId` | `UUID` | Yes | — |
| `referenceType` | `String` | Yes | — |
| `referenceId` | `UUID` | Yes | — |
| `details` | `String` | Yes | — |
| `actorId` | `UUID` | Yes | — |
| `actorRole` | `String` | Yes | — |
| `createdAt` | `Instant` | Yes | — |

**OrderHistoryResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `fromStatus` | `String` | Yes | — |
| `toStatus` | `String` | Yes | — |
| `actorId` | `UUID` | Yes | — |
| `actorRole` | `String` | Yes | — |
| `note` | `String` | Yes | — |
| `occurredAt` | `Instant` | Yes | — |

**OrderItemResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `productId` | `UUID` | Yes | — |
| `sku` | `String` | Yes | — |
| `name` | `String` | Yes | — |
| `imageUrl` | `String` | Yes | — |
| `productType` | `String` | Yes | — |
| `unitPrice` | `BigDecimal` | Yes | — |
| `quantity` | `int` | Yes | — |
| `lineTotal` | `BigDecimal` | Yes | — |
| `category` | `String` | Yes | — |

**PermissionGrantItem**

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `permissionCode` | `String` | Yes | Permission code is required |
| `locationScope` | `UUID` | No | — |

**PermissionGrantResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `code` | `String` | Yes | — |
| `locationScope` | `UUID` | Yes | — |

**PurchaseOrderItemResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `productId` | `UUID` | Yes | — |
| `sku` | `String` | Yes | — |
| `description` | `String` | Yes | — |
| `deviceCategory` | `String` | Yes | — |
| `brand` | `String` | Yes | — |
| `model` | `String` | Yes | — |
| `conditionGrade` | `String` | Yes | — |
| `quantityOrdered` | `int` | Yes | — |
| `quantityReceived` | `int` | Yes | — |
| `unitCost` | `BigDecimal` | Yes | — |
| `taxRate` | `BigDecimal` | Yes | — |
| `lineTotal` | `BigDecimal` | Yes | — |

**QualityCheckResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `checkType` | `String` | Yes | — |
| `result` | `String` | Yes | — |
| `notes` | `String` | Yes | — |
| `checkedBy` | `UUID` | Yes | — |
| `checkedAt` | `Instant` | Yes | — |

**ReceiptItem**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `purchaseOrderItemId` | `UUID` | Yes | — |
| `quantityReceived` | `Integer` | Yes | — |

**RefurbishmentTaskResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `taskType` | `String` | Yes | — |
| `status` | `String` | Yes | — |
| `assignedTo` | `UUID` | Yes | — |
| `notes` | `String` | Yes | — |
| `startedAt` | `Instant` | Yes | — |
| `completedAt` | `Instant` | Yes | — |
| `completedBy` | `UUID` | Yes | — |

**ReturnItemResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `orderItemId` | `UUID` | Yes | — |
| `productId` | `UUID` | Yes | — |
| `categoryId` | `UUID` | Yes | — |
| `quantity` | `int` | Yes | — |
| `orderQuantity` | `int` | Yes | — |
| `lineTotal` | `BigDecimal` | Yes | — |
| `policyId` | `UUID` | Yes | — |
| `policyVersion` | `int` | Yes | — |
| `inspectionResult` | `String` | Yes | — |
| `inspectionNote` | `String` | Yes | — |
| `refundAmount` | `BigDecimal` | Yes | — |

**SectionItemResponse**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `productId` | `UUID` | Yes | — |
| `categoryId` | `UUID` | Yes | — |
| `bannerId` | `UUID` | Yes | — |
| `campaignId` | `UUID` | Yes | — |
| `mediaId` | `UUID` | Yes | — |
| `displayOrder` | `int` | Yes | — |
| `active` | `boolean` | Yes | — |

**ShippingAddress** (response object inside `OrderResponse`)

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `fullName` | `String` | Yes | — |
| `phone` | `String` | Yes | — |
| `line1` | `String` | Yes | — |
| `line2` | `String` | Yes | — |
| `city` | `String` | Yes | — |
| `state` | `String` | Yes | — |
| `pincode` | `String` | Yes | — |

**WarehouseRef**

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | — |
| `code` | `String` | Yes | — |
| `name` | `String` | Yes | — |

#### Request object maps and multipart fields

| Endpoint | Body shape | Required | Notes |
| --- | --- | --- | --- |
| Every `/active` endpoint in the matrices (all `PATCH .../active`, plus `POST /admin/return-policies/{id}/active` and `POST /admin/warranty/policies/{id}/active`) | `{"active": true\|false}` | `active`: Yes (boolean) | Server reads `Boolean.TRUE.equals(body.get("active"))`. A missing key is treated as `false`. `PATCH /admin/notifications/templates/{id}/active` also accepts optional `note` (string). |
| `PUT /admin/products/{id}/attributes` | `{ "<attribute>": <value>, ... }` | body: Yes | Keys are attribute `slug` or `name` (case-insensitive). Unknown key returns `400 ATTRIBUTE_NOT_FOUND`; inactive attribute returns `409 ATTRIBUTE_INACTIVE`. `NUMBER` attributes need a numeric value, else `400 INVALID_ATTRIBUTE_VALUE`. Blank/null values clear the stored value. Response is the saved map below. |
| `POST /admin/marketplace/repairs/{id}` | `{"action": "<repair status>"}` or `{"status": "<repair status>"}` | one of them: Yes | Value must be a valid next status for the repair workflow. Response is `RepairBookingResponse`. |
| `POST /admin/marketplace/stores/{id}` | `{"action": "APPROVED"\|"REJECTED"\|"INACTIVE"}` or the same value in `status` | one of them: Yes | `APPROVED` sets active; `REJECTED` and `INACTIVE` set inactive. Any other value returns `400 STORE_INVALID_ACTION`. |
| `POST /admin/marketplace/offers/{id}` | `{"action": "ACTIVE"\|"INACTIVE"}` or the same value in `status` | one of them: Yes | Any other value returns `400 OFFER_INVALID_ACTION`. Response is the offer object below. |
| `POST /admin/selling-requests/{id}/corrections` | `{"fieldName": "...", "correctedValue": "...", "reason": "..."}` | all three: Yes (non-blank strings) | Missing values return `400 VALIDATION_FAILED`. |
| `POST /admin/invoices/{invoiceId}/cancel` | `{"reason": "..."}` | `reason`: Yes (non-blank string) | Missing reason returns `400 VALIDATION_FAILED`. Invoice must be `ISSUED` (else `409`). |
| `POST /admin/returns/{id}/received` | `{"note": "..."}` or no body | No | Optional note only; return must be `REQUESTED` or `PICKUP_SCHEDULED`. |
| `POST /admin/warranty/claims/{id}/additional-charge` | `{"status": "PENDING"\|"PAID"\|"WAIVED"}` | `status`: Yes | Other value returns `400 INVALID_CHARGE_STATUS`; claim must have an additional charge (else `409 ADDITIONAL_CHARGE_NOT_REQUIRED`). |
| `POST /admin/supplier-payments/{id}/reconcile` | `{"reconciled": true\|false}` or no body | No | Missing or `true` sets status `RECONCILED`; `false` sets `RECORDED`. Failed payment returns `409 PAYMENT_FAILED`. |

#### Response object maps

**Standard page object returned as a map.** These endpoints return this object:
`GET /admin/media` (`content` items are `MediaResponse`), `GET /admin/purchase-orders`
(`PurchaseOrderResponse`), `GET /admin/invoices` (`InvoiceResponse`), `GET /admin/returns`
(`ReturnSummary`) and `GET /admin/warranty/claims` (`ClaimSummary`).

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `content` | `Array<item>` | Yes | item type is listed per endpoint above |
| `page` | `int` | Yes | starts at `0` |
| `size` | `int` | Yes | default `20` |
| `totalElements` | `long` | Yes | |
| `totalPages` | `int` | Yes | |
| `first` | `boolean` | Yes | |
| `last` | `boolean` | Yes | |

**ReturnSummary** (items of `GET /admin/returns`)

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | |
| `returnReference` | `String` | Yes | |
| `orderId` | `UUID` | Yes | |
| `orderNumber` | `String` | Yes | |
| `userId` | `UUID` | Yes | |
| `status` | `String` | Yes | see section 3.6 |
| `returnMethod` | `String` | Yes | |
| `reason` | `String` | Yes | |
| `createdAt` | `Instant` | Yes | |
| `updatedAt` | `Instant` | Yes | |

**ClaimSummary** (items of `GET /admin/warranty/claims`)

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | |
| `claimReference` | `String` | Yes | |
| `entitlementId` | `UUID` | Yes | |
| `userId` | `UUID` | Yes | |
| `issueDescription` | `String` | Yes | |
| `status` | `String` | Yes | see section 3.6 |
| `resolution` | `String` | Yes | can be `null` |
| `refundAmount` | `BigDecimal` | Yes | |
| `costAmount` | `BigDecimal` | Yes | |
| `createdAt` | `Instant` | Yes | |
| `updatedAt` | `Instant` | Yes | |

**Other object map responses**

| Endpoint | Keys and types |
| --- | --- |
| `GET /admin/products/stats` | `totalProducts` (number), `activeProducts` (number), `newProducts` (number), `refurbishedProducts` (number). |
| `PUT /admin/products/{id}/attributes`, `GET /admin/products/{id}/attributes` | Object keyed by attribute `slug`; value is `String` or number (numeric attributes return a JSON number). `PUT` returns the saved map. |
| `POST /admin/selling-requests/{id}/corrections` | `id` (`UUID`), `sellingRequestId` (`UUID`), `fieldName` (`String`), `correctedValue` (`String`), `reason` (`String`), `recordedBy` (`UUID`). No `createdAt` in this response. |
| `GET /admin/selling-requests/{id}/corrections` | Array of maps with the same keys as above plus `createdAt` (`Instant`). |
| `GET /admin/marketplace` | `repairs` (array of `RepairBookingResponse`), `stores` (array of store rows below), `offers` (array of offer objects below). All three keys are always present. |
| Store row (inside `GET /admin/marketplace` and returned by `POST /admin/marketplace/stores/{id}`) | `id` (`UUID`), `name` (`String`), `address` (`String`, address parts joined by `, `), `city` (`String`), `email` (`String`), `phone` (`String`), `status` (`String`: `APPROVED` when active, else `INACTIVE`). |
| Offer object (inside `GET /admin/marketplace` and returned by `POST /admin/marketplace/offers/{id}`) | `id` (`UUID`), `title` (`String`), `description` (`String`), `mode` (`PERCENT` or `FLAT`), `amount` (number), `min` (number, `0` when unset), `cap` (number, `0` when unset), `startsAt` (`String` date `YYYY-MM-DD` or `null`), `endsAt` (same), `featured` (`boolean`, always `false`), `status` (`ACTIVE` or `INACTIVE`), `type` (`COUPON` or `PROMOTION`), `code` (`String`; coupon code, or `""` for promotion). |
| `GET /admin/suppliers/{id}/history` | `supplier` (`SupplierResponse`), `purchaseOrders` (page map with `PurchaseOrderResponse` content, first page, size up to 100), `payments` (array of `SupplierPaymentResponse`). |
| `GET /admin/procurement/reports` | `from` (`String` or `null`), `to` (`String` or `null`), `supplierId` (`UUID` or `null`), `purchaseOrderCount` (number), `totalOrderedValue` (number), `payments` (object: `paymentCount` number, `paidAmount` number, `reconciledAmount` number). |
| `POST /admin/invoices/{invoiceId}/credit-notes` | `id` (`UUID`), `creditNoteNumber` (`String`), `invoiceId` (`UUID`), `amount` (number), `status` (`String`, `ISSUED`). |
| `POST /admin/invoices/{invoiceId}/debit-notes` | `id` (`UUID`), `debitNoteNumber` (`String`), `invoiceId` (`UUID`), `amount` (number), `status` (`String`, `ISSUED`). |
| `GET /admin/gst/reports/summary` | `invoiceCount` (number), `taxableValue`, `cgstCollected`, `sgstCollected`, `igstCollected`, `invoicedTotal` (numbers), `creditNotes` (object: `creditNoteTotal`, `creditCgst`, `creditSgst`, `creditIgst`), `netCgst`, `netSgst`, `netIgst` (numbers). |
| `GET /admin/payments/reconciliation` | `from` (`String` or `null`), `to` (`String` or `null`), `byMethodAndStatus` (array of objects: `method`, `status`, `paymentCount`, `amount`), `collectedAmount`, `refundAmount`, `netCollectedAmount` (numbers), `gatewayReferenceMismatchCount` (number). |
| `GET /admin/notifications/templates/{id}/versions` | Array of objects: `version` (`int`), `subjectTemplate` (`String`), `bodyTemplate` (`String`), `changeNote` (`String`), `createdBy` (`UUID`), `createdAt` (`Instant`). |
| `GET /admin/notifications/templates/{id}/audit` | Array of objects: `action` (`String`), `version` (`int`), `actorId` (`UUID`), `details` (`String`), `createdAt` (`Instant`). |
| `GET /admin/warranty/reports` | `totalClaims` (number), `warrantyCostTotal`, `additionalChargesRecovered`, `warrantyRefundTotal` (numbers), `byResolution` (array of objects: `resolution`, `claimCount`, `costAmount`, `refundAmount`). |

**Reports: `GET /admin/reports/{reportType}`** (`from`, `to`, `categoryId`, `storeId`, `persist`
query parameters; `reportType` in path is required)

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `reportType` | `String` | Yes | lower-case type |
| `filters` | `Object` | Yes | `{from, to, categoryId, storeId}` (values can be `null`) |
| `generatedAt` | `Instant` | Yes | |
| `notes` | `Object` | Yes | `{}` or `{filtering: "..."}` |
| `support` | `Object` | Yes | live support stats from support service |
| `snapshotId` | `UUID` | No | present only when `persist=true`; also stores the snapshot |
| `sales` | `Object` | Conditional | `sales`, `financial`, `profit-loss`: `{orderStats, paymentStats}` |
| `gst` | `Object` | Conditional | `sales`, `financial`, `profit-loss`, `gst`: GST summary object |
| `refunds` | `number` or `Object` | Conditional | `sales`, `financial`, `profit-loss`: number; `refunds`: `{refundedAmount, gstCreditNotes}` |
| `shipping` | `Object` | Conditional | `sales`, `financial`, `profit-loss`: `{shippingCostSource}` |
| `acquisitions` | `Object` | Conditional | `acquisitions`: selling-request stats |
| `procurement` | `Object` | Conditional | `procurement`, `supplier-payments`: procurement stats |
| `orders` | `Object` | Conditional | `shipping` and other types not listed here |
| `warranty` | `Object` | Conditional | `warranty`: warranty report object |
| `acquisitionCosts` | `Object` | Conditional | `profit-loss` only |
| `warrantyCosts` | `Object` | Conditional | `profit-loss` only |

Supported `reportType` values: `sales`, `financial`, `profit-loss`, `acquisitions`, `procurement`,
`supplier-payments`, `refunds`, `shipping`, `warranty`, `gst`. Any other value returns
`400 INVALID_REPORT_TYPE`.

**Report snapshots: `GET /admin/reports/snapshots/history`** (list of maps; no total count field)

| Field | Type | Always present | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | Yes | snapshot id |
| `reportType` | `String` | Yes | lower-case type |
| `filters` | `String` | Yes | stored JSON text of the filters object |
| `generatedAt` | `Instant` | Yes | |

---

## 6. Frontend integration checklist

1. Use one HTTP client (`REVOCART-FRONTEND/src/services/apiClient.js`). It sets JSON headers, adds the
   Bearer token, retries once after a refresh, and reads the error `message`.
2. Map responses with the existing mappers in `commerceService.js` / `marketplaceService.js`.
   They convert backend field names (`fullName`, `userId`, `unitPrice`, `quantity`) to UI names.
3. Use `attachAvailability` after product lists. Do not show `Add To Cart` when `purchasable` is false.
4. Treat the backend as the source of truth for price, stock, discount, tax, and shipping.
5. On a `404` or network error for a non-critical section (recommendations, homepage content),
   hide that section and keep the page working.
6. Log the `correlationId` from error responses. The support team can use it to trace a request.
7. Use `Idempotency-Key` on checkout and payment creation.

---

## 7. Endpoints the current frontend calls that the backend does not have

These calls exist in `marketplaceService.js` / `commerceService.js`, but no matching controller exists.
They return `404`. Keep them wrapped in `try/catch` and hide the related UI until the backend adds them.

| Frontend call | Missing backend support |
| --- | --- |
| `GET /listings/mine`, `POST /listings`, `POST /listings/{id}/offers`, `GET /listings/offers/mine`, `POST /listings/offers/{id}` | No listings/offers controller |
| `GET /reviews`, `GET/POST/PUT /products/{id}/reviews`, `GET /products/{id}/reviews/eligibility`, `PUT /admin/reviews/{id}` | No reviews controller |
| `POST /kyc/session` | No KYC controller |
| `POST /sellers/applications` | No seller application controller |
| `GET /notifications` (message list) | Only notification preferences exist |
| `GET /admin/marketplace` (summary), `GET /admin/promotions` (plain offers), `GET /admin/promotions/{id}/restore`, `DELETE /admin/promotions/{id}` | Different admin shapes; see Pricing and Operations controllers |

The selling flow that **is** supported is `POST /selling-requests` (section 4.10) plus the public
`/repair` and `/stores` endpoints. Use those for "Sell Gadget" and "Repair Services".

---

## 8. Quick request examples

```bash
# Sign in
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"identifier":"buyer2@test.local","password":"BuyerPass-123!"}'

# List products (public)
curl "http://localhost:8080/api/v1/products?page=0&size=12&sort=featured"

# Cart with token
curl http://localhost:8080/api/v1/carts \
  -H "Authorization: Bearer <accessToken>"

# Add to cart
curl -X POST http://localhost:8080/api/v1/carts/items \
  -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" \
  -d '{"productId":"<uuid>","quantity":1}'

# Checkout preview
curl "http://localhost:8080/api/v1/checkout/preview?fulfillmentMode=DELIVERY&state=Karnataka&city=Bengaluru&pincode=560001" \
  -H "Authorization: Bearer <accessToken>"
```

For every endpoint, the full field list and live try-it console are at
`http://localhost:8080/swagger-ui.html`.

For full step-by-step flows, see section 9.

---

## 9. Step-by-step workflow examples

These examples show the real endpoint order for six frontend flows. All paths start with
`http://localhost:8080/api/v1` unless shown in full. Send `Authorization: Bearer <accessToken>` on
every protected call. Admin calls also need `ROLE_ADMIN` and the permission named in each step.
Read errors with the rules in section 3.1 and section 3.7. All IDs, dates, and tokens are
placeholders.

### 9.1 Checkout (buyer)

Goal: turn the cart into an order. The order starts in `PENDING_PAYMENT`. Do not show payment success
here. Payment starts in section 9.2.

1. **Add an item to the cart.** Use a signed-in `ROLE_BUYER` token. Keep `items[].id` from the
   response. This is the cart `itemId`, not the product id.

   ```bash
   curl -X POST http://localhost:8080/api/v1/carts/items \
     -H "Authorization: Bearer <accessToken>" \
     -H "Content-Type: application/json" \
     -d '{"productId":"<productId>","quantity":1}'
   ```

   Response: `201` `CartResponse`. Check `items`, `itemCount`, and `subtotal`.

2. **Change the cart (optional).** Use `PATCH /carts/items/<itemId>` with `{"quantity": 2}`, or
   `DELETE /carts/items/<itemId>` to remove one line. `DELETE /carts` clears the cart. Each call
   returns `CartResponse`.

3. **Get the price preview.** Send the fulfillment mode and address fields. Add `couponCode` when
   the buyer applied a coupon. For `PICKUP`, send `storeId` and skip the address fields.

   ```bash
   curl "http://localhost:8080/api/v1/checkout/preview?fulfillmentMode=DELIVERY&state=Karnataka&city=Bengaluru&pincode=560001&couponCode=SAVE10" \
     -H "Authorization: Bearer <accessToken>"
   ```

   Response: `CheckoutPreviewResponse`. Use its `shippingFee`, `discountAmount`, `couponDiscountAmount`,
   `taxAmount`, and `total` for the UI. Do not calculate tax or shipping in the browser. An empty
   cart returns `400 CART_EMPTY`. A bad coupon or address returns the codes in section 3.7.5.

4. **Place the order.** Send one new `Idempotency-Key` UUID for this checkout. Use the same key only
   to retry the exact same checkout. For `DELIVERY`, send the full shipping address and omit the
   address for `PICKUP`.

   ```bash
   curl -X POST http://localhost:8080/api/v1/checkout/orders \
     -H "Authorization: Bearer <accessToken>" \
     -H "Content-Type: application/json" \
     -H "Idempotency-Key: 3f1c2c3e-4c4d-4e5f-9a10-1234567890ab" \
     -d '{
       "shippingAddress": {
         "fullName": "Asha Rao",
         "phone": "9876543210",
         "line1": "12 MG Road",
         "line2": "Near Metro",
         "city": "Bengaluru",
         "state": "Karnataka",
         "pincode": "560001"
       },
       "couponCode": "SAVE10",
       "fulfillmentMode": "DELIVERY",
       "storeId": null,
       "pickupContactName": null,
       "pickupContactPhone": null
     }'
   ```

   For `PICKUP`, use this body shape instead:

   ```json
   {
     "fulfillmentMode": "PICKUP",
     "storeId": "<storeId>",
     "pickupContactName": "Asha Rao",
     "pickupContactPhone": "9876543210",
     "couponCode": null
   }
   ```

   `paymentMethod` is not used by checkout to create the order. Choose the method in section 9.2.

   Response: `201` order object. Save `id` as `orderId`. Check `orderNumber` and `status`
   (`PENDING_PAYMENT`). The backend reserves stock, applies the coupon, and clears the cart on
   success.

**Retry and error rules**

- Same `Idempotency-Key` after a completed checkout returns the same order. A second checkout with
  the same key while one is still running returns `409 CHECKOUT_IN_PROGRESS`. A failed checkout can
  be retried with the same key.
- Stock or coupon changes return `409` (for example `INSUFFICIENT_STOCK`, `PRODUCT_UNAVAILABLE`, or
  `COUPON_*`). Show the message, reload preview and cart, and let the buyer try again.
- `400 VALIDATION_FAILED` returns a message for a missing field, such as a missing address or store.
- Do not call `POST /checkout/orders` again with a new key after a timeout until you reload the cart
  or order list. A `CHECKOUT_IN_PROGRESS` response means the first request is still running.

### 9.2 Payment verification (buyer)

Goal: confirm payment for the order from section 9.1. Load the order first and check that its status
is `PENDING_PAYMENT`.

1. **Load the order.** Use the buyer token.

   ```bash
   curl http://localhost:8080/api/v1/orders/<orderId> \
     -H "Authorization: Bearer <accessToken>"
   ```

   Check `status` is `PENDING_PAYMENT`. Read `total` and `currency` for display. If the order is not
   payable, show `ORDER_NOT_PAYABLE` or the current order state.

2. **Create the payment.** Send `Idempotency-Key` and one allowed method: `UPI`, `CARD`,
   `NETBANKING`, `WALLET`, or `COD`. Do not send `RAZORPAY`; the payment service rejects it with
   `400 INVALID_PAYMENT_METHOD`.

   ```bash
   curl -X POST http://localhost:8080/api/v1/payments \
     -H "Authorization: Bearer <accessToken>" \
     -H "Content-Type: application/json" \
     -H "Idempotency-Key: 7a2b3c4d-5e6f-4a7b-8c9d-1234567890ab" \
     -d '{"orderId":"<orderId>","method":"UPI"}'
   ```

   Response: `201` `PurchasePaymentResponse`. Save `id` as `paymentId`. For an online method,
   `status` is `PROCESSING`. Use `gatewayOrderId`, `razorpayKeyId`, `amount`, and `currency` for
   Razorpay Checkout. For `COD`, `status` is `PENDING_COD` and the order moves to `CONFIRMED`; skip
   to step 5. If online gateway credentials are not configured locally, an online method returns
   `503 PAYMENT_GATEWAY_NOT_CONFIGURED`; `COD` still works.

3. **Open Razorpay Checkout (online methods only).** Pass `gatewayOrderId` as `order_id` and
   `razorpayKeyId` as `key`. On success, Razorpay returns `razorpay_order_id`,
   `razorpay_payment_id`, and `razorpay_signature` to the frontend handler.

4. **Verify the payment on the backend.** Send the three values from the Razorpay handler. Map them
   to these exact field names:

   ```bash
   curl -X POST http://localhost:8080/api/v1/payments/<paymentId>/verify \
     -H "Authorization: Bearer <accessToken>" \
     -H "Content-Type: application/json" \
     -d '{
       "razorpayOrderId": "<gatewayOrderId>",
       "razorpayPaymentId": "<razorpayPaymentId>",
       "razorpaySignature": "<razorpaySignature>"
     }'
   ```

   Response: `PurchasePaymentResponse` with `status` `SUCCESS` when the order confirmation succeeds.
   The backend checks the signature, sets `PAID_PENDING_CONFIRMATION`, confirms the order, and then
   sets the payment to `SUCCESS`. The order status becomes `CONFIRMED`.

   Show payment success only after this response says `SUCCESS`, or after reload shows
   `SUCCESS`/`CONFIRMED`. Never mark the order paid in the browser.

5. **Reload to confirm the final state.** Call `GET /orders/<orderId>` and
   `GET /payments/<paymentId>`. The order shows `CONFIRMED` and the payment shows `SUCCESS` for
   online payment, or `PENDING_COD` for cash on delivery.

**Retry and error rules**

- Same payment `Idempotency-Key` with the same order returns the existing payment unless it is
  `FAILED`. A different order with the same key returns `409 IDEMPOTENCY_KEY_REUSED`.
- A `FAILED` payment can be retried with the same key (the backend creates a new payment row) or
  with a new key. Load the order first. If the order is `CANCELLED` or no longer
  `PENDING_PAYMENT`, show that state.
- If `POST /payments/<paymentId>/verify` fails with `502 ORDER_CONFIRMATION_FAILED`, the payment can
  stay in `PAID_PENDING_CONFIRMATION`. Retry verify with the same values, or reload the payment and
  order. Do not create a new payment; it returns `409 ORDER_ALREADY_PAID`.
- If the browser closes after Razorpay returns, do not call verify from a webhook. Poll
  `GET /payments/<paymentId>` and `GET /orders/<orderId>`. The payment webhook can confirm the
  payment without the browser.
- `400 PAYMENT_SIGNATURE_INVALID` or `400 PAYMENT_ORDER_MISMATCH` means the values do not belong to
  this payment. Do not show success. Reload and ask support to check.
- `409 NOT_ONLINE_PAYMENT` means the payment method is `COD`. Do not call verify for COD.
- `409 PAYMENT_FAILED` means this payment already failed. Start a new payment only after you reload
  the order and it is still `PENDING_PAYMENT`.
- Gateway or service failures (`502`, `503`, `PAYMENT_GATEWAY_*`) show a retry message; keep the
  order details.

### 9.3 Returns (buyer and admin)

Goal: buyer requests a return for a delivered order; admin schedules pickup, records inspection,
makes a decision, and sends the refund. Read section 3.6 for all return status values.

**Part A — buyer**

1. **Find the delivered order item.** Call `GET /orders/<orderId>` with the buyer token. Returns
   start only when `status` is `DELIVERED`. Each item has `id` (the `orderItemId`) and `quantity`.
   You can check the policy with any signed-in user token:

   ```bash
   curl "http://localhost:8080/api/v1/return-policies/effective?categoryId=<categoryId>&date=2026-12-21" \
     -H "Authorization: Bearer <accessToken>"
   ```

   Response: `ReturnPolicyResponse` with `returnWindowDays`, `fullRefundAllowed`,
   `partialRefundAllowed`, and `restockingFeePercent`. The backend checks the return window from
   the order creation date.

   **Gateway note:** the local gateway has no route for `/return-policies/**`, so the call through
   port `8080` returns `404 GATEWAY_NOT_FOUND`. For local testing, the same path works on
   `http://localhost:8089`.

2. **Create the return request.** Send `returnMethod` as `HOME_PICKUP` or `STORE_HANDOVER`. For
   `HOME_PICKUP`, `pickupAddress` is required. `reason` and at least one item are required. Each
   item needs `orderItemId` and `quantity`.

   ```bash
   curl -X POST http://localhost:8080/api/v1/returns \
     -H "Authorization: Bearer <accessToken>" \
     -H "Content-Type: application/json" \
     -d '{
       "orderId": "<orderId>",
       "returnMethod": "HOME_PICKUP",
       "pickupAddress": "12 MG Road, Bengaluru, Karnataka 560001",
       "reason": "Screen has dead pixels",
       "items": [
         { "orderItemId": "<orderItemId>", "quantity": 1 }
       ]
     }'
   ```

   Optional item fields: `productId`, `categoryId`. Include `categoryId` when you know it. Response:
   `201 ReturnDetail` with `id`, `returnReference`, `status` `REQUESTED`, and
   `items[].refundAmount`. Save `id` as `returnId`.

   Common stops: `409 RETURN_NOT_ALLOWED` (order is not `DELIVERED`), `409 RETURN_WINDOW_EXPIRED`,
   `409 RETURN_POLICY_NOT_FOUND`, `400 INVALID_RETURN_METHOD`, `400 INVALID_RETURN_QUANTITY`,
   `409 RETURN_QUANTITY_EXCEEDED`, `409 PARTIAL_RETURN_NOT_ALLOWED`,
   `409 FULL_RETURN_NOT_ALLOWED`, or `404 ORDER_ITEM_NOT_FOUND`.

3. **Track the return.** Call `GET /returns/<returnId>` for one return, or
   `GET /returns?page=0&size=20` for the buyer list. Show `status`, `items`,
   `inspections`, and `refund`.

4. **Cancel the return (optional).** Call `POST /returns/<returnId>/cancel` with no body. This works
   only in `REQUESTED`, `PICKUP_SCHEDULED`, or `INSPECTION_PENDING`. The status becomes
   `CANCELLED`. Other statuses return `409 RETURN_NOT_CANCELLABLE`.

**Part B — admin**

Admin return calls need `ROLE_ADMIN` and at least one of `SUPPORT_READ`, `SUPPORT_ESCALATE`, or
`RETURN_APPROVE`.

5. **Open the queue and the return.** Use
   `GET /admin/returns?status=REQUESTED&page=0&size=20` and
   `GET /admin/returns/<returnId>`.

6. **Schedule pickup (for `HOME_PICKUP` only).** Send `pickupScheduledAt` as ISO-8601 with an offset.
   `pickupAddress` is optional; omit it to keep the buyer address.

   ```bash
   curl -X POST http://localhost:8080/api/v1/admin/returns/<returnId>/pickup \
     -H "Authorization: Bearer <adminAccessToken>" \
     -H "Content-Type: application/json" \
     -d '{
       "pickupScheduledAt": "2026-12-23T10:00:00+05:30",
       "pickupAddress": "12 MG Road, Bengaluru, Karnataka 560001"
     }'
   ```

   Response: `ReturnDetail` with `status` `PICKUP_SCHEDULED`. For `STORE_HANDOVER`, skip this step.

7. **Mark the item received.** Call `POST /admin/returns/<returnId>/received` with an optional note.
   The status becomes `INSPECTION_PENDING`.

   ```bash
   curl -X POST http://localhost:8080/api/v1/admin/returns/<returnId>/received \
     -H "Authorization: Bearer <adminAccessToken>" \
     -H "Content-Type: application/json" \
     -d '{"note":"Device received at store"}'
   ```

8. **Record the physical inspection.** Send `outcome` as `PASSED`, `FAILED`, or
   `NEEDS_FURTHER_REVIEW`. `notes` is optional.

   ```bash
   curl -X POST http://localhost:8080/api/v1/admin/returns/<returnId>/inspections \
     -H "Authorization: Bearer <adminAccessToken>" \
     -H "Content-Type: application/json" \
     -d '{"outcome":"PASSED","notes":"Dead pixels confirmed"}'
   ```

   Response status becomes `INSPECTION_PASSED`, `INSPECTION_FAILED`, or `NEEDS_FURTHER_REVIEW`.
   `NEEDS_FURTHER_REVIEW` allows another inspection.

9. **Make the decision.** Send `decision` as `APPROVE` or `REJECT`. `note` is optional.

   ```bash
   curl -X POST http://localhost:8080/api/v1/admin/returns/<returnId>/decision \
     -H "Authorization: Bearer <adminAccessToken>" \
     -H "Content-Type: application/json" \
     -d '{"decision":"APPROVE","note":"Refund approved after inspection"}'
   ```

   `APPROVE` works only from `INSPECTION_PASSED`. It sets the status to `APPROVED` and creates a
   pending refund record from the sum of `items[].refundAmount`. `REJECT` sets `REJECTED`.
   Other statuses return `409 INVALID_RETURN_TRANSITION`; approving before a passed inspection
   returns `409 INSPECTION_REQUIRED`.

10. **Process the refund.** Call `POST /admin/returns/<returnId>/refund` with no body. The backend
    calls the payment service and saves the refund result.

    ```bash
    curl -X POST http://localhost:8080/api/v1/admin/returns/<returnId>/refund \
      -H "Authorization: Bearer <adminAccessToken>"
    ```

    Read `status` and `refund` from `ReturnDetail`:

    - `COMPLETED`: payment refund completed. The return is finished.
    - `REFUND_PROCESSING`: refund request sent, payment result is still processing. Poll
      `GET /admin/returns/<returnId>`. The refund action accepts `APPROVED` and `REFUND_PROCESSING`.
    - `refund.status` can be `PENDING`, `PROCESSING`, `COMPLETED`, or `FAILED`.

    Errors: `409 REFUND_NOT_READY` (not approved), `409 REFUND_NOT_FOUND`, `502 REFUND_SERVICE_ERROR`,
    or `503 PAYMENT_SERVICE_UNAVAILABLE`.

    **Fixed on 2026-12-21 (checked live):** `POST /admin/returns/<returnId>/refund` now returns
    `200` and moves the return to `REFUND_PROCESSING` with `refund.status` = `PROCESSING` (or
    `COMPLETED` when the payment service reports completion). If the order has no successful
    payment (for example a COD payment still in `PENDING_COD`), the call returns
    `404 PAYMENT_NOT_FOUND` and the return stays `APPROVED` with `refund.status` = `PENDING`.

11. **Buyer reloads the return.** Call `GET /returns/<returnId>` to show the latest status,
    inspections, and refund state.

### 9.4 Warranty claims (buyer and admin)

Goal: buyer submits a claim for a warranty entitlement; admin schedules an appointment, records
inspection, sets resolution, and processes a refund when the resolution is `REFUND`. Read section
3.6 for all claim status values.

**Part A — buyer**

1. **List entitlements.** Call `GET /warranty/entitlements` with the buyer token. Each item has
   `id`, `orderId`, `orderItemId`, `purchaseDate`, and `expiresAt`. Pick an entitlement whose
   `expiresAt` date is today or later. If the list is empty, the buyer cannot file a claim.

2. **Submit the claim.** Both fields are required.

   ```bash
   curl -X POST http://localhost:8080/api/v1/warranty/claims \
     -H "Authorization: Bearer <accessToken>" \
     -H "Content-Type: application/json" \
     -d '{
       "entitlementId": "<entitlementId>",
       "issueDescription": "Phone does not charge after normal use"
     }'
   ```

   Response: `201 ClaimDetail` with `id`, `claimReference`, and `status` `SUBMITTED`. Save `id` as
   `claimId`.

   Errors: `404 ENTITLEMENT_NOT_FOUND` (unknown or not owned by this buyer),
   `409 WARRANTY_EXPIRED`, `409 OPEN_WARRANTY_CLAIM_EXISTS` (one open claim per entitlement), or
   `400 VALIDATION_FAILED`.

3. **Track the claim.** Call `GET /warranty/claims/<claimId>`, or
   `GET /warranty/claims?page=0&size=20` for the buyer list. Show `status`, `resolution`,
   `inspectionOutcome`, `appointments`, and `events`.

**Part B — admin**

Admin warranty calls need `ROLE_ADMIN` and at least one of `SUPPORT_READ`, `SUPPORT_ESCALATE`, or
`RETURN_APPROVE`.

4. **Open the claim.** Use `GET /admin/warranty/claims?status=SUBMITTED&page=0&size=20` and
   `GET /admin/warranty/claims/<claimId>`.

5. **Schedule the appointment.** `mode` and `scheduledAt` are required. Send `scheduledAt` as
   ISO-8601 with an offset. `HOME_COURIER_PICKUP` and `INSPECTION` need `pickupAddress`.
   `STORE_HANDOVER` needs `storeId`.

   ```bash
   curl -X POST http://localhost:8080/api/v1/admin/warranty/claims/<claimId>/appointments \
     -H "Authorization: Bearer <adminAccessToken>" \
     -H "Content-Type: application/json" \
     -d '{
       "mode": "HOME_COURIER_PICKUP",
       "scheduledAt": "2026-12-23T11:00:00+05:30",
       "storeId": null,
       "pickupAddress": "12 MG Road, Bengaluru, Karnataka 560001",
       "notes": "Call before pickup"
     }'
   ```

   Response: `ClaimDetail` with status `INSPECTION_SCHEDULED`. The appointment is added to
   `appointments` with status `SCHEDULED`.

6. **Record the inspection.** Send `outcome` as `PASSED`, `FAILED`, or `NEEDS_FURTHER_REVIEW`.
   `notes` is optional.

   ```bash
   curl -X POST http://localhost:8080/api/v1/admin/warranty/claims/<claimId>/inspection \
     -H "Authorization: Bearer <adminAccessToken>" \
     -H "Content-Type: application/json" \
     -d '{"outcome":"PASSED","notes":"Charging port fault confirmed"}'
   ```

   Response status becomes `INSPECTED`. This step accepts claims in `SUBMITTED`, `UNDER_REVIEW`,
   `INSPECTION_SCHEDULED`, or `INSPECTED`, and marks the latest scheduled appointment as
   `COMPLETED`. Other statuses return `409 INVALID_CLAIM_TRANSITION`.

7. **Set the resolution.** This works only when the claim status is `INSPECTED`. Send one
   `resolution`: `REPAIR`, `REPLACEMENT`, `REFUND`, or `REJECTION`.

   ```bash
   curl -X POST http://localhost:8080/api/v1/admin/warranty/claims/<claimId>/resolution \
     -H "Authorization: Bearer <adminAccessToken>" \
     -H "Content-Type: application/json" \
     -d '{
       "resolution": "REFUND",
       "resolutionNotes": "Approved refund for charging fault",
       "additionalChargeRequired": false,
       "additionalChargeAmount": 0,
       "refundAmount": 1200.00
     }'
   ```

   Resolution to status:

   - `REPAIR` -> `REPAIR_IN_PROGRESS`
   - `REPLACEMENT` -> `REPLACED`
   - `REFUND` -> `APPROVED` (waiting for refund)
   - `REJECTION` -> `REJECTED`

   For `REPAIR`, `REPLACEMENT`, and `REFUND`, do not send an additional charge; a positive amount or
   `additionalChargeRequired: true` returns `400 ADDITIONAL_CHARGE_NOT_ALLOWED`. Additional charge
   fields apply only to `REJECTION`. Errors: `409 INSPECTION_REQUIRED`,
   `400 INVALID_RESOLUTION`.

8. **Process the refund (for `REFUND` only).** Call with no body. This works only when
   `resolution` is `REFUND`, status is `APPROVED`, and `refundAmount` is greater than zero.

   ```bash
   curl -X POST http://localhost:8080/api/v1/admin/warranty/claims/<claimId>/refund \
     -H "Authorization: Bearer <adminAccessToken>"
   ```

   Response: `ClaimDetail`. When the payment service reports `COMPLETED`, the claim status becomes
   `REFUNDED`. If the payment refund is still processing, the claim stays `APPROVED`; reload with
   `GET /admin/warranty/claims/<claimId>`. Errors: `409 REFUND_NOT_READY`,
   `409 REFUND_AMOUNT_REQUIRED`, or `404 PAYMENT_NOT_FOUND` when the order has no refundable
   online payment (for example, a COD order).

9. **Optional admin follow-up steps.**

   - **Additional charge status (rejected claims only):** only for a `REJECTED` claim with
     `additionalChargeRequired: true`. Send `{"status": "PAID"}` to
     `POST /admin/warranty/claims/<claimId>/additional-charge`. Allowed values: `PENDING`, `PAID`,
     `WAIVED`. Errors: `400 INVALID_CHARGE_STATUS`, `409 ADDITIONAL_CHARGE_NOT_REQUIRED`,
     `409 ADDITIONAL_CHARGE_NOT_ALLOWED`.
   - **Record cost:** send `{"costAmount": 250.00, "costNotes": "Courier and handling"}` to
     `POST /admin/warranty/claims/<claimId>/cost`. `costAmount` cannot be negative.
   - **Close the claim:** call `POST /admin/warranty/claims/<claimId>/close` with no body. Allowed
     when status is `REPAIR_IN_PROGRESS`, `REPLACED`, `REFUNDED`, or `REJECTED`; the status becomes
     `CLOSED`. Other statuses return `409 CLAIM_NOT_CLOSABLE`.

10. **Buyer reloads the claim.** Call `GET /warranty/claims/<claimId>` to show the latest status,
    inspection result, resolution, and refund status.

### 9.5 Selling request intake (buyer and admin)

Goal: buyer submits a Sell Gadget request with photos and tracks it; admin moves the new request
into review. Read section 3.6 for all selling request status values.

**Part A — buyer**

1. **Find a store (for `STORE_VISIT` only).** Call public `GET /stores` or
   `GET /stores?city=Bengaluru`. Save the store `id` for `preferredStoreId`.

2. **Create the request.** Send all required fields. `visitType` is `STORE_VISIT` or `HOME_VISIT`.
   `preferredStart` must be a future ISO-8601 instant. `preferredEnd` is optional; the backend
   defaults to one hour after `preferredStart`. A store visit needs `preferredStoreId`; a home visit
   needs `addressLine1`, `city`, `state`, and `pincode`.

   ```bash
   curl -X POST http://localhost:8080/api/v1/selling-requests \
     -H "Authorization: Bearer <accessToken>" \
     -H "Content-Type: application/json" \
     -d '{
       "deviceCategory": "SMARTPHONE",
       "brand": "Samsung",
       "model": "Galaxy S22",
       "variant": "128GB",
       "storage": "128 GB",
       "purchaseYear": 2024,
       "imeiSerial": "356789012345678",
       "conditionChecklist": {
         "screen": "Good",
         "battery": "Good",
         "body": "Minor scratches"
       },
       "accessories": ["Charger", "Box"],
       "customerNotes": "No repair history",
       "visitType": "STORE_VISIT",
       "preferredStoreId": "<storeId>",
       "preferredStart": "2026-12-23T10:00:00+05:30",
       "preferredEnd": "2026-12-23T11:00:00+05:30",
       "customerName": "Asha Rao",
       "customerPhone": "9876543210",
       "customerEmail": "asha@example.com"
     }'
   ```

   For `HOME_VISIT`, replace `preferredStoreId` with `addressLine1`, `addressLine2`, `city`,
   `state`, and `pincode`.

   Response: `201 CustomerDetail`. Save `id` as `requestId`. Check `requestReference`, `status`
   (`SUBMITTED`), `customerVisibleMessage`, and `canCancel`. The response includes `timeline`,
   `messages`, `attachments`, and `appointment`.

   Field checks: `customerPhone` must be 8 to 20 characters; `customerEmail` must be a valid email
   if present; `purchaseYear` must be between 1990 and next year; `preferredStart` cannot be in the
   past (5-minute allowance). Errors: `400 VALIDATION_FAILED`, `400 INVALID_VISIT_TYPE`,
   `400 VISIT_TIME_IN_PAST`, `400 INVALID_PURCHASE_YEAR`, `400 INVALID_EMAIL`, `400 INVALID_PHONE`.

3. **Upload product photos.** Send multipart form data with one file part named `file`. The
   `attachmentType` query value is optional and defaults to `IMAGE`; only `IMAGE` is accepted.
   Allowed content types are JPEG, PNG, and WebP; the maximum size is 10 MB per file.

   ```bash
   curl -X POST "http://localhost:8080/api/v1/selling-requests/<requestId>/attachments?attachmentType=IMAGE" \
     -H "Authorization: Bearer <accessToken>" \
     -F "file=@photo-front.jpg"
   ```

   Response: `201 AttachmentResponse` with `id`, `attachmentType`, `originalFilename`, `sizeBytes`,
   and `downloadUrl`. Upload early. After the request no longer accepts buyer files, the call
   returns `409 ATTACHMENT_NOT_ALLOWED`. Other errors: `400 FILE_REQUIRED`, `413 FILE_TOO_LARGE`,
   `400 UNSUPPORTED_FILE_TYPE`, `400 INVALID_ATTACHMENT_TYPE`.

   To view a photo, call `GET /selling-requests/<requestId>/attachments/<attachmentId>/download`
   with the buyer token; it returns the file stream.

   To remove a photo, call `DELETE /selling-requests/<requestId>/attachments/<attachmentId>`
   with the buyer token. It returns `204` when the attachment and stored file are deleted.
   Delete is allowed while the request still accepts buyer files; it returns `409 ATTACHMENT_NOT_ALLOWED`
   after that point, `404 ATTACHMENT_NOT_FOUND` for an unknown attachment, and `403` for another buyer.

4. **Track the request.** Call `GET /selling-requests/<requestId>` for one request or
   `GET /selling-requests?page=0&size=10` for the buyer list. Show `status`, `customerVisibleMessage`,
   `timeline`, and `attachments`. Do not let the buyer change the request status directly.

5. **Cancel the request (optional).** Call `POST /selling-requests/<requestId>/cancel` with an
   optional reason. This works only while `canCancel` is true (status `SUBMITTED`, `UNDER_REVIEW`,
   `CONTACT_PENDING`, `CONTACTED`, `VISIT_SCHEDULED`, `INSPECTION_IN_PROGRESS`, or
   `INSPECTION_COMPLETED`).

   ```bash
   curl -X POST http://localhost:8080/api/v1/selling-requests/<requestId>/cancel \
     -H "Authorization: Bearer <accessToken>" \
     -H "Content-Type: application/json" \
     -d '{"reason":"Changed my mind"}'
   ```

   Response: `CustomerDetail` with status `CUSTOMER_CANCELLED`. Other statuses return
   `409 INVALID_STATUS_TRANSITION`.

**Part B — admin intake**

Admin selling request calls need `ROLE_ADMIN` at the gateway and at least one of `STORE_MANAGE`,
`WORKFORCE_MANAGE`, `WORKFORCE_SCHEDULE`, `REPAIR_ASSIGN`, `REPAIR_DIAGNOSE`, or `REPAIR_QC`.
(`STORE_OPS_ADMIN` is only a short name for this set in section 5; it is not a real permission code.)

6. **List new requests and open one.** Use
   `GET /admin/selling-requests?status=SUBMITTED&page=0&size=20` and
   `GET /admin/selling-requests/<requestId>`. The detail shows customer data, attachments, and
   timeline.

7. **Move the request into review.** Call the generic status endpoint. `status` is required.
   `customerVisibleMessage` and `internalNote` are optional; `note` is used as a fallback for both.

   ```bash
   curl -X POST http://localhost:8080/api/v1/admin/selling-requests/<requestId>/status \
     -H "Authorization: Bearer <adminAccessToken>" \
     -H "Content-Type: application/json" \
     -d '{
       "status": "UNDER_REVIEW",
       "customerVisibleMessage": "Our team is reviewing your device details.",
       "internalNote": "Photos look complete"
     }'
   ```

   Response: `200 AdminDetail` with the new `status`. From `SUBMITTED`, the generic endpoint accepts
   `UNDER_REVIEW`, `CONTACT_PENDING`, `REJECTED`, and `CUSTOMER_CANCELLED`. It also accepts
   `CONTACTED`, `CUSTOMER_UNAVAILABLE`, `INSPECTION_FAILED`, and `COMPLETED` when the current state
   allows them. Later workflow statuses need their own action endpoint. Sending one of those to
   this generic endpoint returns `400 DEDICATED_ACTION_REQUIRED`. A move that is not allowed returns
   `409 INVALID_STATUS_TRANSITION`.

### 9.6 Repair estimate approval (buyer and admin)

Goal: buyer books a repair, admin moves the booking to `AWAITING_CUSTOMER_APPROVAL`, and the buyer
accepts or declines the estimate. The estimate is fixed at booking from the `issue` value. There is
no endpoint to edit the estimate.

1. **Find a store and a slot (optional, public).** Call `GET /stores?city=Bengaluru` and
   `GET /stores/<storeId>/slots?date=2026-12-23`. Each slot has `start`, `end`, `available`, and
   `remaining`. Pick an available slot and send its time label as `slot` (for example
   `"10:00-11:00"`). The backend stores `slot` as text.

2. **Book the repair.** Use a buyer token. Send a supported `issue` value, `date` as
   `YYYY-MM-DD`, and a non-empty `slot`. `storeId` and `notes` are optional.

   ```bash
   curl -X POST http://localhost:8080/api/v1/repairs \
     -H "Authorization: Bearer <accessToken>" \
     -H "Content-Type: application/json" \
     -d '{
       "device": "Samsung Galaxy S22",
       "issue": "Screen / Display",
       "storeId": "<storeId>",
       "date": "2026-12-23",
       "slot": "10:00-11:00",
       "notes": "Bottom edge flickers"
     }'
   ```

   Supported `issue` values and estimates:

   - `Screen / Display` -> `1499`
   - `Battery / Charging` -> `899`
   - `Audio / Connectivity` -> `599`
   - `Software / Performance` -> `499`
   - `Other / Diagnosis` -> `299`

   Response: `201 RepairBookingResponse` with `id`, `estimate`, and `status` `REQUESTED`. Save `id`
   as `bookingId`. Missing or bad fields return `400 REPAIR_INVALID`.

3. **Admin moves the booking to estimate approval.** Advance the status with the admin marketplace
   endpoint. It needs `ROLE_ADMIN` only. Send `status` (or `action`); the allowed statuses are
   `REQUESTED`, `CONFIRMED`, `UNDER_DIAGNOSIS`, `AWAITING_CUSTOMER_APPROVAL`,
   `REPAIR_IN_PROGRESS`, `QUALITY_CHECK`, `COMPLETED`, and `CANCELLED`.

   ```bash
   curl -X POST http://localhost:8080/api/v1/admin/marketplace/repairs/<bookingId> \
     -H "Authorization: Bearer <adminAccessToken>" \
     -H "Content-Type: application/json" \
     -d '{"status":"AWAITING_CUSTOMER_APPROVAL"}'
   ```

   Response: `RepairBookingResponse` with the new `status`. Admin can use `CONFIRMED` and
   `UNDER_DIAGNOSIS` before this step. An unsupported status returns `400 REPAIR_INVALID_STATUS`;
   an unknown booking returns `404 REPAIR_NOT_FOUND`.

4. **Buyer loads their bookings.** Call `GET /repairs/mine` with the buyer token. It returns a plain
   array of `RepairBookingResponse` (no paging). Find the booking by `id` and show the estimate only
   when `status` is `AWAITING_CUSTOMER_APPROVAL`.

   ```bash
   curl http://localhost:8080/api/v1/repairs/mine \
     -H "Authorization: Bearer <accessToken>"
   ```

5. **Buyer approves or declines the estimate.** Send `approved` as a boolean. `true` accepts the
   estimate and moves the booking to `REPAIR_IN_PROGRESS`. `false` declines it and moves the
   booking to `CANCELLED`. Always send the field: a missing body or a non-true value is treated as
   a decline.

   ```bash
   curl -X POST http://localhost:8080/api/v1/repairs/<bookingId>/estimate \
     -H "Authorization: Bearer <accessToken>" \
     -H "Content-Type: application/json" \
     -d '{"approved": true}'
   ```

   Response: `RepairBookingResponse` with status `REPAIR_IN_PROGRESS` or `CANCELLED`.

   Errors: `400 REPAIR_ESTIMATE_UNAVAILABLE` when the booking is not in
   `AWAITING_CUSTOMER_APPROVAL`; `404 REPAIR_NOT_FOUND` when the booking is missing or belongs to
   another buyer.

6. **Reload after the decision.** Call `GET /repairs/mine` to confirm the new status. If the
   estimate was declined, hide the approval buttons and show the booking as `CANCELLED`.
