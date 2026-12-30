# RevoCart Frontend Development Guide

Version: 1.0 (2026-12-30)
Purpose: front-end screens, components, forms, actions, validation and access rules derived from the current backend. It does not describe any existing front-end code.

## 0. Shared client rules

- Base URL: `http://localhost:8080/api/v1`. Never call service ports directly.
- One HTTP client with JSON headers, Bearer token, one refresh retry, and error `message` parsing.
- Send `Idempotency-Key` (UUID) on checkout order creation and payment creation. Reuse the same key on retry of the same attempt.
- Never compute price, stock, discount, tax, shipping or payment status in the UI. Use backend values.
- Do not call internal endpoints (`/internal/v1/*`) or webhooks.
- Handle `401` by one shared refresh attempt, then sign out. Handle `429` with `Retry-After`. Handle `403` by hiding or disabling actions.
- Log `correlationId` from error responses.

## 1. Authentication and account

Screens: Register, OTP verify, Login, Forgot password, Reset password, Profile.

Components: form inputs, password strength meter, OTP 6-digit input, resend countdown (60 s), submit button, error banner, toast.

Forms:
- Register: `fullName` (2–150), `email`, `phone` (E.164, e.g. `+919876543210`), `password` (backend requires at least 12 with upper/lower/digit/symbol; DTO allows 8–128; enforce the stronger policy), `requestedRole` fixed to `BUYER`.
- Login: `identifier` (email or phone), `password`, optional `deviceInfo`.
- OTP request: `target`, `channel` (`EMAIL` or `SMS`), `purpose` (`REGISTRATION`, `LOGIN`, `PASSWORD_RESET`).
- OTP verify: `target`, `purpose`, `otpCode` (6 digits), optional `deviceInfo`.
- Reset request: `email`.
- Reset confirm: `target`, `otpCode`, `newPassword` (12–128, same policy).
- Profile update: `fullName`, `phone`.

Actions: register -> OTP request -> OTP verify -> tokens; login; refresh; logout (optional all sessions); password reset request -> confirm; load/update profile.

Validation: email format, phone E.164, password policy, OTP 6 digits, required fields. Show backend `message` for `VALIDATION_FAILED`, `AUTH_ACCOUNT_LOCKED` (423), OTP errors.

Role visibility: all public before login. Profile menu only after login. Admin links only for `ADMIN` tokens with matching permission codes.

Status indicators: account status (`PENDING_VERIFICATION`, `ACTIVE`, `SUSPENDED`, `DEACTIVATED`); lockout message with wait time.

## 2. Catalog browsing

Screens: Home, Product list/search, Product detail, Wishlist.

Components: search box, filter sidebar (category, brand, condition/type, price range, discount range, attributes), sort select, product grid, product card, pagination, image gallery, variant selector, availability badge, recommended products rail, wishlist toggle.

Forms:
- Product list query: `query, category, brand, productType, sort (featured|newest|priceAsc|priceDesc), page, size (default 12)`.
- Search: `query, category, brand, model, productType, priceMin, priceMax, discountMin, discountMax, featured, variantSku, sort, page, size`, plus attributes map for POST.
- Wishlist add: `{ productId }`.

Actions: load products/search, load categories/brands, load variants/media/attributes, load availability, add/remove wishlist, load recommendations.

Validation: numeric ranges; hide recommendations section on 404/network error; disable add-to-cart when `purchasable` is false.

Role visibility: wishlist visible to `BUYER` only; recommendations endpoints require a token, so hide or request login when anonymous. Stock badge from `/inventory/availability`.

Important: `ProductResponse` does not include stock. Always call availability endpoints and merge.

## 3. Cart and checkout

Screens: Cart, Checkout (address, delivery/pickup, coupon, payment method), Order confirmation.

Components: cart item list with quantity controls, empty cart state, totals, coupon input, fulfillment toggle, address form, store picker, payment method select, order summary panel, place order button.

Forms:
- Cart item add: `{ productId, quantity? }`.
- Cart item update: `{ quantity }`.
- Checkout preview: query `couponCode?, fulfillmentMode=DELIVERY|PICKUP, storeId?, state?, city?, pincode?`.
- Checkout order: `CheckoutRequest { shippingAddress { fullName, phone, line1, line2, city, state, pincode }, couponCode, fulfillmentMode, storeId, paymentMethod, pickupContactName, pickupContactPhone }`.

Actions: add/update/remove/clear cart; preview; shipping quote optional; place order with `Idempotency-Key`; then payment creation.

Validation:
- Delivery needs full shipping address.
- Pickup needs `storeId`.
- Quantity at least 1.
- Coupon errors shown inline from backend message.
- Payment method one of `UPI`, `CARD`, `NETBANKING`, `WALLET`, `COD`.

Status indicators: cart subtotal, discount, tax split, shipping fee, total, ETA, shipping zone.

Role visibility: cart/checkout only for `BUYER`.

## 4. Orders

Screens: Buyer orders list/detail, Admin orders list/detail, Admin shipments, Admin cancellations, Admin invoices.

Components: order list table, order detail panel, status timeline, items table, payment/refund status badges, shipment progress, cancel button, invoice viewer, cancel-items selector.

Forms:
- Buyer cancel order: no body.
- Buyer cancel items: `CancelItemsRequest`.
- Admin status: `UpdateStatusRequest { status, note? }`.
- Admin shipment create: shipment request (items, type, courier).
- Admin shipment status: status request.
- Admin cancellation refund: no body.
- Admin invoice create: invoice request.

Actions: list/detail orders, cancel order (only `PENDING_PAYMENT` or `CONFIRMED`), cancel items, view shipments, view invoice; admin update status, create/advance shipments, cancel items, refund cancellation, create/view/cancel invoices, credit/debit notes, GST summary.

Validation: only offer valid next states:
- Order: `PENDING_PAYMENT -> CANCELLED`; `CONFIRMED -> PACKED | CANCELLED`; `PACKED -> SHIPPED`; `SHIPPED -> DELIVERED`.
- Shipment: `PENDING -> READY_FOR_PICKUP | DISPATCHED | CANCELLED`; `READY_FOR_PICKUP -> PICKED_UP | CANCELLED`; `PICKED_UP -> DELIVERED`; `DISPATCHED -> IN_TRANSIT | DELIVERED`; `IN_TRANSIT -> DELIVERED`.

Messages: show `INVALID_ORDER_TRANSITION` / `INVALID_SHIPMENT_TRANSITION` and disable invalid actions.

Role visibility: buyer screens require `BUYER`; admin screens require `ORDER_ADMIN` permission.

## 5. Payments

Screens: Payment step, Payment history, Payment detail, Refunds, Admin payments, Admin refunds, Admin reconciliation.

Components: payment method select, Razorpay checkout launcher, payment status badge, refund list, refund create form, audit/reconciliation cards.

Forms:
- Payment create: `{ orderId, method }` (header `Idempotency-Key?`).
- Payment verify: `{ razorpayOrderId, razorpayPaymentId, razorpaySignature }`.
- Refund create (admin): `{ amount, reason? }` (header `Idempotency-Key?`).
- Refund status update (admin): `UpdateRefundStatusRequest { status, note? }`.

Actions: create payment, launch Razorpay, verify, reload payment/order; list/detail payments, list refunds; admin list/filter payments, create refund, update refund status, audit, reconciliation.

Validation: method enum; amount > 0; never mark paid in UI until verify response. On gateway errors show Retry and keep order details.

Status indicators: `PROCESSING`, `PAID_PENDING_CONFIRMATION`, `SUCCESS`, `FAILED`, `PENDING_COD`, `PARTIALLY_REFUNDED`, `REFUNDED`; refund `PROCESSING`, `COMPLETED`, `FAILED`.

Role visibility: payment screens require `BUYER` for own data; admin payments require `PAYMENT_ADMIN`.

## 6. Operations: stores, repairs, selling requests

Screens: Store locator, Store detail/slots, Repair booking, My repairs, Sell Gadget form, My selling requests, Selling request detail, Admin stores, Admin selling request queue/detail, Admin appointments.

Components: store cards/map (latitude/longitude), slot calendar, repair issue select with estimate, repair status timeline, estimate approve/reject buttons, multi-step sell form, condition checklist, attachment uploader/download, selling status timeline, admin workflow action panel, appointment reschedule form.

Forms:
- Repair booking: `RepairBookingRequest { device, issue, storeId, date YYYY-MM-DD, slot, notes }`.
- Repair estimate: `{ approved: true|false }`.
- Selling request create: `CreateSellingRequest` fields (device category, brand, model, variant, storage, purchase year, IMEI/serial, condition checklist object, accessories array, customer notes, visit type, preferred store ID, preferred start/end, address lines, city, state, pincode, customer name, phone, email).
- Cancel selling request: `{ reason? }`.
- Attachment upload: multipart `file`, optional `attachmentType`.
- Admin status: `StatusUpdateRequest { status, note?, customerVisibleMessage?, internalNote? }`.
- Admin notes: `NotesRequest { internalNotes?, customerVisibleMessage? }`.
- Admin message: `MessageRequest { message, visibility }`.
- Admin schedule: `ScheduleRequest { scheduledStart, scheduledEnd, storeId, notes? }`.
- Admin inspection complete: `CompleteInspectionRequest { result, findings, tests{}, photos[], customerVisibleMessage, internalNotes }`.
- Admin collect: `CollectRequest { receiptReference, notes? }`.
- Admin payment record: `RecordPaymentRequest { outcome, method, reference, failureReason? }`.
- Admin correction: correction request.
- Admin appointment reschedule: `ScheduleRequest`.
- Admin appointment status: `UpdateStatusRequest`.

Actions: buyer book repair, list/view, approve/reject estimate; create selling request, list/view, cancel, upload/download/delete attachments; admin store CRUD, selling request workflow (status, notes, messages, schedule, inspection start/complete, collect, payment initiate/record, inventory intake, corrections, attachments, report export), appointment list/reschedule/status.

Validation:
- Repair issue options only the five listed values.
- Selling request: required device details, visit type valid, preferred visit time not in past, purchase year valid, email valid, address required for home visit.
- Appointment store hours/capacity enforced by backend.
- Dates ISO: `YYYY-MM-DD` for dates, ISO instant for timestamps.

Status indicators:
- Repair: `REQUESTED`, `CONFIRMED`, `UNDER_DIAGNOSIS`, `AWAITING_CUSTOMER_APPROVAL`, `REPAIR_IN_PROGRESS`, `QUALITY_CHECK`, `COMPLETED`, `CANCELLED`.
- Acquisition: all 20 statuses (offer states shown only as read-only badges; no offer actions).
- Appointment statuses from backend.

Role visibility: buyer screens require `BUYER`; admin operations require `STORE_OPS_ADMIN` (any one code); marketplace quick actions require only `ROLE_ADMIN`.

Important: do not build offer/accept UI; no endpoints exist.

## 7. Homepage and media

Screens: Home page (sections, banners, campaigns), Admin homepage editor, Media library.

Components: section renderer, banner carousel, campaign cards, media upload form, media grid, active toggle.

Forms:
- Banner: `BannerRequest`.
- Campaign: `CampaignRequest`.
- Section: `SectionRequest`.
- Section item: `SectionItemRequest`.
- Media upload: multipart `file`, optional `title`, `altText`, `category`, `visibility` (default `PUBLIC`).

Actions: load homepage sections/banners/campaigns; admin CRUD banners/campaigns/sections, add/remove/activate items; media upload/update/activate/delete; fetch media content.

Validation: homepage paths require a token at the gateway; anonymous pages must handle 401/403 gracefully. Public media binary path is public.

Role visibility: homepage editor/media library require `STORE_OPS_ADMIN`; public content visible only when signed in unless backend gateway changes.

## 8. Support and returns

Screens: Support tickets list/create/detail, Admin support tickets, Return policies admin, Returns buyer/admin, Warranty policies/claims.

Components: ticket thread (buyer/admin messages), status badge, return request form with item selector and policy info, pickup scheduling, inspection outcome, decision buttons, refund status, warranty claim form, appointment scheduling, resolution form, charge/cost forms, close button.

Forms:
- Create ticket: `CreateTicketRequest { subject, category ORDER|PAYMENT|SELLING|ACCOUNT|PRODUCT|OTHER, description }`.
- Add message: `{ message }` (admin can set `internal`).
- Ticket status update: `UpdateStatusRequest { status, note? }`.
- Return policy: `ReturnPolicyRequest { categoryId, effectiveFrom, effectiveTo, returnWindowDays (>0), fullRefundAllowed, partialRefundAllowed, restockingFeePercent (0–100), policyText }`.
- Create return: `CreateReturnRequest { orderId, returnMethod STORE_HANDOVER|HOME_PICKUP, pickupAddress, reason, items[{ orderItemId, productId, categoryId, quantity }] }`.
- Schedule pickup: `SchedulePickupRequest { pickupScheduledAt, pickupAddress? }`.
- Inspection: `{ outcome PASSED|FAILED|NEEDS_FURTHER_REVIEW, notes? }`.
- Decision: `DecisionRequest { decision APPROVE|REJECT, note? }`.
- Warranty policy: `PolicyRequest`.
- Warranty claim create: `CreateClaimRequest { entitlementId, issueDescription }`.
- Appointment: `AppointmentRequest { mode HOME_COURIER_PICKUP|STORE_HANDOVER|INSPECTION, scheduledAt, storeId?, pickupAddress?, notes? }`.
- Inspection: `InspectionRequest`.
- Resolution: `ResolutionRequest { resolution REPAIR|REPLACEMENT|REFUND|REJECTION, notes, additionalChargeAmount, refundAmount }`.
- Additional charge: `{ status PENDING|PAID|WAIVED }`.
- Cost: `CostRequest { costAmount >=0, costNotes }`.

Actions: buyer create ticket, list/detail, add message; admin list/detail, status update, reply/internal note; buyer create return, list/detail, cancel; admin pickup/receive/inspect/decide/refund; buyer entitlements/claims; admin policies/claims workflow; notifications preferences.

Validation:
- Ticket category enum; subject/description required; messages blocked in `RESOLVED`/`CLOSED`.
- Return only for `DELIVERED` orders; quantity rules; policy window/full/partial flags; pickup address required for `HOME_PICKUP`.
- Warranty appointment mode requires store for store handover and pickup address for home pickup/inspection.
- Resolution requires inspection completed; refund requires resolution `REFUND` and status `APPROVED` with refund amount.
- Cost amount non-negative; restocking fee 0–100; return window > 0.

Status indicators: ticket, return, refund, warranty claim, charge statuses as documented.

Role visibility: buyer actions for own records; admin support actions require `SUPPORT_ADMIN`.

## 9. Notifications

Screens: Notification preferences, Admin notification templates, Admin recipients, Admin delivery logs.

Components: preference toggles by event category/channel, template editor with versions/audit, recipient form, delivery log table with retry.

Forms:
- Preference update: `{ eventCategory, channel, enabled }`.
- Template: `TemplateRequest { templateKey, name, channel EMAIL|SMS|IN_APP, eventCategory, subjectTemplate, bodyTemplate, critical?, active?, changeNote? }`.
- Recipient: `AdminRecipientRequest { eventCategory, email, mobile }` (at least one).

Actions: get/update preferences; admin create/update templates, toggle active, view versions/audit; recipients get/put; delivery logs list/detail/retry; internal dispatch (not frontend).

Important: no buyer notification inbox or message list endpoint exists. Do not build a bell that expects messages. Build preferences only. If an inbox is required, backend work is needed (gap analysis).

Role visibility: preferences for `BUYER` or `ADMIN`; admin template/recipient/log screens for `SUPPORT_ADMIN`.

## 10. Reporting and analytics

Screens: Admin dashboard, Analytics pages, Reports page, Snapshot history, Export.

Components: KPI cards, tables, charts, date range selectors, report type selector, export buttons.

Forms/queries: analytics endpoints mostly no body; reports `GET /admin/reports/{reportType}` with `from?, to?`; export `GET /admin/reports/{reportType}/export?format=pdf|xlsx`; snapshots `GET /admin/reports/snapshots/history` with `reportType?, from?, to?, page?, size?`.

Actions: load overview and domain analytics, load report, view snapshot history, download PDF/XLSX.

Validation: report type must be a backend-supported value; handle file download separately from JSON errors; show empty/unauthorized states.

Role visibility: reporting screens require `REPORTING_ADMIN`.

## 11. Admin identity and permissions

Screens: Admin customers, Staff users, Role permissions, Permission catalogue, Outbox events.

Components: customer table with query/status filters, staff user form, permission editor with allow/deny/location scope, role permission toggles, outbox failed events list with detail/replay.

Forms/actions:
- Create staff user: `CreateStaffUserRequest`.
- Update user permissions: `UpdateUserPermissionsRequest`.
- Assign permission group: path params.
- Update user status: `UpdateUserStatusRequest`.
- Unlock user: no body.
- Get/replace role permissions: `UpdateRolePermissionsRequest`.
- Outbox: list failed, detail, replay.

Validation: permission codes from catalogue; roles limited to `ADMIN`/`BUYER` for role permission endpoints; buyer accounts get no permissions.

Role visibility: identity admin screens require `IDENTITY_ADMIN` permission codes.

## 12. Admin inventory

Screens: Devices list/detail, Intake/refurb forms, Quality checks, Warehouses/mapping, Stock list/low stock, Receipts/adjustments/transfers, Product config.

Components: device table with status/source/grade filters, action buttons per device, warehouse form, stock table, receipt form, transfer form, threshold form, product config form.

Forms/actions: use endpoints and DTOs in API reference; device actions inspection, quality checks, refurb start/complete, approve, scrap, move; warehouse create/mapping; stock receipts/adjustments/transfers/thresholds; product config get/update.

Validation: filters only enum values; non-negative thresholds/costs/quantities; valid location type; store reference only for store locations.

Status indicators: all device statuses and source/grade values.

Role visibility: requires `INVENTORY_ADMIN`.

## 13. Admin pricing and promotions

Screens: Tax configurations, GST configuration, Coupons, Promotion rules, Shipping zones, Shipping rates.

Components: CRUD forms, active toggles, list tables.

Forms/actions: tax config create/toggle, GST config get/put, coupon create/toggle, promotion rule create/toggle, shipping zone create, shipping rate create.

Validation: coupon/rule fields per DTO; rate/zone fields; active flags.

Role visibility: requires `PRICING_ADMIN`.

## 14. Admin operations extras

Screens: Suppliers, Purchase orders, Receipts, Supplier payments, Procurement report, Courier providers/regions, Tracking events, Inspection checklists, Media library, Homepage editor, Appointments.

Components: supplier form, PO form/items, receipt form with idempotency, supplier payment form/reconcile, courier provider/region forms, tracking event form, checklist editor, appointment reschedule/status.

Forms/actions: endpoints and DTOs in API reference (`SupplierRequest`, `PurchaseOrderRequest`, `ReceiveRequest`, `SupplierPaymentRequest`, `CourierProviderRequest`, `CourierRegionRequest`, `CourierSelectionRequest`, `TrackingUpdateRequest`, `ChecklistRequest`, `ScheduleRequest`, `UpdateStatusRequest`).

Validation: PO approval only from `DRAFT`; cancel blocked after receipts; supplier code unique; courier code unique; region base cost >= 0 and valid ETA; tracking status/source enums; at least one recipient contact.

Role visibility: requires `STORE_OPS_ADMIN`.

## 15. Empty states and error handling

- Empty list: show "No items" and next action (create/add).
- 404 on optional sections: hide section, keep page.
- 409 state conflict: disable action and show backend message.
- 403: hide admin menu items and show access denied state.
- 429: wait message with `Retry-After`.
- Network error: retry button, keep entered data.
- File download errors: separate handling from JSON errors.

## 16. Do-not-build list (backend gaps)

- Seller/partner login, KYC, seller applications, listings, offers.
- Product reviews/ratings.
- Guest checkout.
- Buyer notification inbox/message list.
- Push/real-time notifications.
- Admin category/brand management.
- Product delete/archive/publish.
- Admin workforce module.
- Admin search index operations.
- Automated courier provider integration.
- Scheduled reports/email delivery.
- Warranty entitlement creation UI (internal only).
- Offer make/accept/decline UI.
- Buyer address book.
- Fulfillment carrier webhook handling.

These are not available in backend. See gap analysis for details and required backend work.
