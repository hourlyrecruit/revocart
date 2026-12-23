# Swagger API Testing Guide

This guide shows how to test RevoCart API endpoints with Swagger UI.
It gives the URL for each service, the steps to sign in, and examples for each module.
It is based on the real controllers, DTOs, security configs, and Springdoc config in this repository.
No live test was run for this doc. Field tables and full endpoint coverage are in
`docs/api/FRONTEND_API_GUIDE.md`.

Related docs:
- `docs/api/FRONTEND_API_GUIDE.md` — endpoint reference, field tables, error codes, workflows
- `docs/development/INTELLIJ_RUN_GUIDE.md` — how to start the 11 apps
- `docs/architecture/02-api-security-and-integration-standards.md` — API and security rules

Fast path:
1. Start infrastructure and services (section 1).
2. Copy the token helper in section 1.1.
3. Run one public call (section 3), then the payment checks in section 7.6.
4. Use section 6 for the standard click order in Swagger UI.

---

## 1. Before you start

Swagger UI is served by each service on its own port.
The gateway also has a Swagger UI page. It shows a group list for all services.

Swagger UI is only useful when the services are running and registered.
Start the infrastructure and the services first.

```bash
# 1. Start infrastructure (Postgres, Kafka, Redis, MinIO, Elasticsearch) from the repo root
docker compose -f docker/docker-compose.yml up -d

# 2. Wait for the containers to become healthy
docker compose -f docker/docker-compose.yml ps

# 3. Start Eureka first (port 8761), then the 9 services, then the gateway (port 8080).
#    Use the run steps in docs/development/INTELLIJ_RUN_GUIDE.md.
```

Infrastructure ports:

| Component | Port | Quick check |
| --- | ---: | --- |
| PostgreSQL | 5433 | `docker compose -f docker/docker-compose.yml ps postgres` shows `healthy` |
| Kafka | 9092 | `docker compose -f docker/docker-compose.yml ps kafka` shows `healthy` |
| Redis | 6379 | `docker compose -f docker/docker-compose.yml ps redis` shows `healthy` |
| MinIO (S3) | 9000, 9001 | `http://localhost:9000/minio/health/live` returns `200` |
| Elasticsearch | 9200 | `http://localhost:9200/_cluster/health` returns `200` |

Checklist before you test:
- Each service has the `local` profile active. Identity uses `local` by default.
  Other services need it set in the run config. Without it, `application-local.yml` is not loaded.
- Set the environment values from `.env` in each run config (`POSTGRES_*`, `KAFKA_*`, `REDIS_*`, `EUREKA_*`).
- The payment service also uses `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, and `RAZORPAY_BASE_URL`.
  Leave the Razorpay values empty to test COD only. Online payment returns `503 PAYMENT_GATEWAY_NOT_CONFIGURED`.
- Operations uploads use local files by default (`REVOCART_STORAGE_TYPE=local`).
  For MinIO or Supabase S3, set `REVOCART_STORAGE_TYPE=s3` and the `S3_ENDPOINT`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_PUBLIC_BUCKET`, `S3_PRIVATE_BUCKET` values.
  Use `S3_CREATE_BUCKET_IF_MISSING=true` locally with MinIO. Use `false` for Supabase and create both buckets manually.
- `REVOCART_INTERNAL_TOKEN` must be strong (at least 32 characters) for non-local profiles. The local profile uses `revocart-local-internal-token`.
- Start Eureka before the services. Start the gateway after the services register.
- Reporting service (8090) may fail to start on local machines (known issue in the run guide).
  Test the other modules first.

Check that the docs endpoint is up:

```bash
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8081/v3/api-docs
# 200
```

### 1.1 Copy-paste quick start (Git Bash or any bash shell)

Use these commands to get a buyer token and make one protected call. Replace the password
with your local password.

```bash
API="http://localhost:8080/api/v1"
BUYER_EMAIL="buyer2@test.local"
BUYER_PASSWORD="<your local buyer password>"

# Sign in and keep the access token in a shell variable.
BUYER_LOGIN=$(curl -s -X POST "$API/auth/login" \
  -H "Content-Type: application/json" \
  -d "{\"identifier\":\"$BUYER_EMAIL\",\"password\":\"$BUYER_PASSWORD\",\"deviceInfo\":\"swagger-test\"}")
echo "$BUYER_LOGIN"
BUYER_TOKEN=$(echo "$BUYER_LOGIN" | jq -r '.accessToken')
echo "token length: ${#BUYER_TOKEN}"

# Protected buyer call.
curl -s "$API/users/me" -H "Authorization: Bearer $BUYER_TOKEN"
```

- If `jq` is not installed, copy the `accessToken` value from the login JSON and run:
  `BUYER_TOKEN="<accessToken>"`.
- For admin calls, repeat the same login with your admin email and save `ADMIN_TOKEN`.
- Run the login command again when a call returns `401 UNAUTHORIZED`. The token lasts 15 minutes.

Public call without a token:

```bash
API="http://localhost:8080/api/v1"
curl -s "$API/products?page=0&size=3&sort=featured"
```

Check all service docs pages at once:

```bash
for port in 8081 8083 8084 8085 8086 8087 8088 8089 8090; do
  code=$(curl -s -o /dev/null -w "%{http_code}" "http://localhost:$port/v3/api-docs")
  echo "$port -> $code"
done
```

---

## 2. Swagger UI URLs

Open Swagger UI for the service you want to test:

| Module | Service | Port | Swagger UI | OpenAPI JSON |
| --- | --- | ---: | --- | --- |
| M01 | Identity and Access | 8081 | `http://localhost:8081/swagger-ui.html` | `http://localhost:8081/v3/api-docs` |
| M03 | Catalog and Search | 8083 | `http://localhost:8083/swagger-ui.html` | `http://localhost:8083/v3/api-docs` |
| M04 | Inventory and Refurbishment | 8084 | `http://localhost:8084/swagger-ui.html` | `http://localhost:8084/v3/api-docs` |
| M05 | Pricing and Checkout | 8085 | `http://localhost:8085/swagger-ui.html` | `http://localhost:8085/v3/api-docs` |
| M06 | Order and Fulfillment | 8086 | `http://localhost:8086/swagger-ui.html` | `http://localhost:8086/v3/api-docs` |
| M07 | Payment and Settlement | 8087 | `http://localhost:8087/swagger-ui.html` | `http://localhost:8087/v3/api-docs` |
| M08 | Operations (store, repair, workforce, content) | 8088 | `http://localhost:8088/swagger-ui.html` | `http://localhost:8088/v3/api-docs` |
| M09 | Support and Notification | 8089 | `http://localhost:8089/swagger-ui.html` | `http://localhost:8089/v3/api-docs` |
| M10 | Reporting and Analytics | 8090 | `http://localhost:8090/swagger-ui.html` | `http://localhost:8090/v3/api-docs` |

Gateway page:

- URL: `http://localhost:8080/swagger-ui.html`
- It shows a **Select a definition** list: Gateway (its own spec, no paths) plus M01 to M10.
- The group list comes from `infrastructure/revocart-gateway/src/main/resources/application-local.yml`.
  The gateway must run with the `local` profile to show the groups.
- The gateway page loads each service spec from the direct service URL (for example
  `http://localhost:8081/v3/api-docs`). The service must be running, or the group fails to load.

**Important:** when you click **Try it out** in a service's Swagger UI, the browser sends the
request to that service's own port (for example `http://localhost:8081`), not to the gateway.
So the request does not pass through the gateway rate limits or gateway role rules.
The service still checks the JWT signature, roles, permissions, and ownership.

To test the real public path, send the same call to `http://localhost:8080/api/v1/...` with
`curl`, Postman, or an HTTP client (see section 5).

Paths that are public on the gateway but not on the service (or the other way round) can behave
differently. Examples:
- `/api/v1/homepage/**`, `/api/v1/media/**`, `/api/v1/return-policies/effective`, and
  `/api/v1/warranty/policies/effective` need a token at the gateway. The service may allow them without one.
- `/internal/**` paths show up in the service Swagger page, but the gateway does not route them.
  They are service-to-service endpoints and need the `X-Internal-Token` header.
  Do not use them as buyer or admin user APIs.

---

## 3. First test: a public endpoint (no token)

Use Catalog and Search for the first test.

1. Open `http://localhost:8083/swagger-ui.html`.
2. Find `GET /api/v1/products` and click it.
3. Click **Try it out**.
4. Fill the query fields:
   - `page`: `0`
   - `size`: `12`
   - `sort`: `featured`
   - leave `query`, `category`, `brand`, `productType` empty
5. Click **Execute**.

Equivalent curl:

```bash
curl "http://localhost:8083/api/v1/products?page=0&size=12&sort=featured"
```

Expected response: `200 OK` with a page object:

```json
{
  "content": [
    {
      "id": "11111111-1111-1111-1111-111111111111",
      "sku": "SKU-001",
      "name": "Example Phone",
      "brand": "ExampleBrand",
      "category": "Mobiles",
      "productType": "REFURBISHED",
      "price": 12999.00,
      "currency": "INR",
      "status": "ACTIVE",
      "featured": true
    }
  ],
  "page": 0,
  "size": 12,
  "totalElements": 1,
  "totalPages": 1,
  "first": true,
  "last": true
}
```

The values are examples. The real values come from your local database.
If `content` is empty, your local database has no seed products. That is not an error.

What to check in Swagger:
- **Response code** under the Execute button.
- **Response body**: required fields are present, IDs are UUID strings, prices are numbers.
- **Response headers**: `X-Correlation-Id` and gateway `X-RateLimit-*` headers (gateway calls only).
- **Server response** shows the exact URL that Swagger called.

---

## 4. Get a token (buyer and admin)

### 4.1 Sign in through Identity Swagger

1. Open `http://localhost:8081/swagger-ui.html`.
2. Open `POST /api/v1/auth/login`.
3. Click **Try it out** and send this body:

```json
{
  "identifier": "buyer2@test.local",
  "password": "<your local buyer password>",
  "deviceInfo": "swagger-test"
}
```

4. Click **Execute**. Expected `200 OK`:

```json
{
  "accessToken": "<buyerAccessToken>",
  "refreshToken": "<buyerRefreshToken>",
  "tokenType": "Bearer",
  "expiresInSeconds": 900,
  "user": {
    "userId": "22222222-2222-2222-2222-222222222222",
    "roles": ["BUYER"],
    "isInternalStaff": false
  }
}
```

5. Copy `accessToken` from the response. You need it for every protected call.
   Access tokens expire after 900 seconds by default. Refresh when you get `401`.

The local test buyer account `buyer2@test.local` appears in the curl example in
`docs/api/FRONTEND_API_GUIDE.md`. Use the password that is valid in your local database.

### 4.2 Admin token

Admin and staff accounts are not created by public sign-up.
Use one of these:
- Sign in with an admin account that already exists in your local database.
- Start identity with the bootstrap variables set:
  `REVOCART_BOOTSTRAP_ADMIN_EMAIL` and `REVOCART_BOOTSTRAP_ADMIN_PASSWORD`
  (see `AdminBootstrapRunner`). On first start, identity creates that admin user.

Send the same login request with the admin email and password.
Expected: `user.roles` includes `"ADMIN"` and the token `permissions` claim has the admin codes.
The seeded `ADMIN` role has all permission codes by default.

### 4.3 Create a new buyer with Swagger (full sign-up flow)

Send these three calls in order in Identity Swagger:

1. `POST /api/v1/auth/register` — expected `201 Created`:

```json
{
  "fullName": "Swagger Buyer",
  "email": "swagger.buyer@test.local",
  "phone": "+919876543210",
  "password": "SwaggerPass-123!",
  "requestedRole": "BUYER"
}
```

```json
{
  "userId": "<newUserId>",
  "accountStatus": "PENDING_VERIFICATION",
  "roles": ["BUYER"],
  "message": "Account created. Verify the OTP to activate the account."
}
```

2. `POST /api/v1/auth/otp/request` — expected `200 OK`:

```json
{
  "target": "swagger.buyer@test.local",
  "channel": "EMAIL",
  "purpose": "REGISTRATION"
}
```

```json
{
  "target": "swagger.buyer@test.local",
  "expiresAt": "2026-12-21T10:15:00Z",
  "message": "OTP sent.",
  "devCode": "123456"
}
```

`devCode` is returned only in local dev. Use it as `otpCode` in the next call.
Do not call `/auth/otp/request` more than 5 times per minute through the gateway.

3. `POST /api/v1/auth/otp/verify` — expected `200 OK`:

```json
{
  "target": "swagger.buyer@test.local",
  "purpose": "REGISTRATION",
  "otpCode": "123456",
  "deviceInfo": "swagger-test"
}
```

Response: `AuthTokenResponse` with `accessToken` and `refreshToken`.

### 4.4 Refresh a token

`POST /api/v1/auth/token/refresh` with no Bearer header:

```json
{
  "refreshToken": "<yourRefreshToken>"
}
```

Expected `200 OK` with a new `accessToken` and a new `refreshToken`.
Refresh tokens rotate. Use the new pair and discard the old pair.

### 4.5 Sign out

`POST /api/v1/auth/logout` with header `Authorization: Bearer <accessToken>`:

```json
{
  "refreshToken": "<yourRefreshToken>",
  "revokeAllSessions": false
}
```

Expected `204 No Content`.

---

## 5. Call protected endpoints

### 5.1 Authorize button (Bearer JWT)

Each `OpenApiConfig` (all 9 services and the gateway) now defines a Bearer security scheme named
`bearerAuth` (HTTP bearer, JWT) and adds it as a global security requirement. Swagger UI therefore
shows an **Authorize** button.

To call protected endpoints in Swagger UI:

1. Get an access token with `POST /api/v1/auth/login` (section 4).
2. Open the Swagger UI page and click **Authorize**.
3. Paste only the token value (without `Bearer `) and click **Authorize**.
4. Click **Try it out** on the protected endpoint. Swagger UI adds the
   `Authorization: Bearer <token>` header.
5. Click **Logout** to clear the token.

The scheme is global, so public calls also show a lock icon. That is a display detail only.

Notes:
- Use this on the service Swagger page, or on the gateway page for gateway calls.
- The token expires in 15 minutes. If a call returns `401 UNAUTHORIZED`, sign in again and paste
the new token.
- Visual verification (2026-12-21): the **Authorize** button and the `bearerAuth` (http, Bearer)
dialog were checked in a browser on the gateway (`http://localhost:8080/swagger-ui.html`) and on
the identity service (`http://localhost:8081/swagger-ui.html`). Both showed the scheme with the
description "Paste the access token from POST /api/v1/auth/login".
- `curl` and Postman still work as before (sections 5.2 and 5.3).

### 5.2 Test with curl from a terminal

Set two shell variables after login:

```bash
BUYER_TOKEN="<buyerAccessToken>"
ADMIN_TOKEN="<adminAccessToken>"
API="http://localhost:8080/api/v1"
```

Send the token on every protected call:

```bash
# Current user profile
curl -s "$API/users/me" -H "Authorization: Bearer $BUYER_TOKEN"

# Cart
curl -s "$API/carts" -H "Authorization: Bearer $BUYER_TOKEN"

# Admin list of orders
curl -s "$API/admin/orders?page=0&size=10" -H "Authorization: Bearer $ADMIN_TOKEN"
```

When you run the same call on a service port, remove the gateway rate limits and gateway role
checks from the test. For example, `http://localhost:8089/api/v1/return-policies/effective?categoryId=<id>`
on the support port with `Authorization: Bearer $BUYER_TOKEN`.

### 5.3 Import into Postman or Insomnia

1. In Postman: **Import** > **Link** > paste the service OpenAPI URL, for example
   `http://localhost:8081/v3/api-docs`. Repeat for each service you need.
2. Add a collection-level Bearer token (or an `Authorization` header value `Bearer <token>`).
3. Send the request to the service port for a service-level test, or to
   `http://localhost:8080/api/v1/...` for a full gateway test.

### 5.4 Security scheme code (applied)

The Bearer scheme is already in the `OpenApiConfig` class of all 9 services and the gateway.
It is compiled and does not need another code change. Example for
`services/revocart-identity-service/src/main/java/com/revocart/identity/config/OpenApiConfig.java`:

```java
package com.revocart.identity.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI serviceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("RevoCart Identity & Access Service")
                        .version("v1")
                        .description("Module 01: User identity, authentication, public roles, and staff permissions"))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
```

After a code change to `OpenApiConfig`, restart the service and refresh Swagger UI.
Each service has its own `OpenApiConfig` class, and each class has the same scheme.

---

## 6. How to test one endpoint in Swagger UI

Use this order for every endpoint:

1. Open the service Swagger UI (section 2) or the gateway page and pick the module group.
2. Expand the endpoint row. Read:
   - the HTTP method and path,
   - the required role or permission (from the endpoint table in this guide or the frontend guide),
   - the parameters, query fields, and request body schema,
   - the response codes and the response schema.
3. Click **Try it out**.
4. Fill the path and query fields. Replace `{id}` placeholders with real UUIDs.
   For JSON bodies, replace placeholder field values with real test data.
5. Click **Execute**.
6. Check the **Code**, the **Response body**, and the **Response headers**.
7. Click **Clear** to reset the form. Click **Cancel** to close it.
8. To repeat the test outside Swagger, copy the **curl** command shown under **Request URL**.
   Add `-H "Authorization: Bearer <token>"` for protected endpoints.

For `multipart/form-data` endpoints (file upload):
- Open the endpoint in Swagger.
- Click **Try it out**.
- Click **Choose File** and select a test file.
- Fill the other fields (for example `attachmentType`) and click **Execute**.

For file download endpoints:
- The Execute result shows the response bytes or a download link in the Swagger UI.
- Check the status (`200`) and `Content-Disposition` header.

Rules for test data:
- Do not reuse IDs from another module. Use the `id` values returned by earlier calls.
- Create data in dependency order. Example: category -> product -> cart -> checkout -> payment.
- Write actions change your local database. Use clear test names (`Swagger Test ...`) so you can
  find and clean up the records.
- Do not commit tokens, passwords, or `.env` values to the repository or screenshots.

---

## 7. Endpoint examples by module

All paths in this section include the `/api/v1` prefix.
`Auth` column values:
- `Public` — no token needed at the gateway.
- `User` — any valid access token.
- `Buyer` — `ROLE_BUYER` token.
- `Admin` — `ROLE_ADMIN` token plus at least one of the listed permission codes.
- `Admin (role)` — `ROLE_ADMIN` token only, no permission code.

The success code column shows the normal success response. Error codes are listed in
`docs/api/FRONTEND_API_GUIDE.md` section 3.7 and in Swagger responses.

### 7.1 M01 — Identity and Access (port 8081)

Swagger: `http://localhost:8081/swagger-ui.html`

Public and buyer endpoints:

| Method | Path | Auth | Success | Request notes / example |
| --- | --- | --- | --- | --- |
| POST | `/auth/register` | Public | 201 | `{ "fullName":"Swagger Buyer","email":"swagger.buyer@test.local","phone":"+919876543210","password":"<8+ chars>","requestedRole":"BUYER" }` |
| POST | `/auth/otp/request` | Public | 200 | `{ "target":"swagger.buyer@test.local","channel":"EMAIL","purpose":"REGISTRATION" }` |
| POST | `/auth/otp/verify` | Public | 200 | `{ "target":"swagger.buyer@test.local","purpose":"REGISTRATION","otpCode":"123456","deviceInfo":"swagger-test" }` |
| POST | `/auth/login` | Public | 200 | `{ "identifier":"buyer2@test.local","password":"<password>","deviceInfo":"swagger-test" }` |
| POST | `/auth/token/refresh` | Public | 200 | `{ "refreshToken":"<refreshToken>" }` |
| POST | `/auth/logout` | User | 204 | `{ "refreshToken":"<refreshToken>","revokeAllSessions":false }` |
| POST | `/auth/password-reset/request` | Public | 200 | `{ "email":"buyer2@test.local" }` — local dev can return `devCode` |
| POST | `/auth/password-reset/confirm` | Public | 204 | `{ "target":"buyer2@test.local","otpCode":"123456","newPassword":"<12+ chars>" }` |
| GET | `/auth/.well-known/jwks.json` | Public | 200 | Public key set for services. Not a UI call. |
| GET | `/users/me` | User | 200 | Returns the caller profile and permission list |
| PUT | `/users/me` | User | 200 | `{ "fullName":"Swagger Buyer","phone":"+919876543210" }` |

Test example: login, then copy the token and call `GET /users/me` with curl:

```bash
curl -s http://localhost:8081/api/v1/users/me \
  -H "Authorization: Bearer $BUYER_TOKEN"
```

Expected `200`: `{ "userId": "...", "fullName": "...", "email": "...", "phone": "...", "accountStatus": "ACTIVE", "isInternalStaff": false, "roles": ["BUYER"], "permissions": [], "createdAt": "..." }`.

Admin endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| POST | `/admin/staff-users` | `IDENTITY_STAFF_CREATE` | 201 | `{ "fullName":"Support Agent","email":"agent@test.local","phone":"+919876543211","temporaryPassword":"<8+ chars>","permissions":[{"permissionCode":"SUPPORT_READ","locationScope":null}] }` |
| PUT | `/admin/users/{userId}/permissions` | `IDENTITY_PERM_MANAGE` | 200 | Body holds the user's permission grants |
| POST | `/admin/users/{userId}/status` | `IDENTITY_USER_STATUS` | 200 | `{ "targetStatus":"SUSPENDED","reason":"Swagger test" }` |
| POST | `/admin/users/{userId}/unlock` | `IDENTITY_USER_STATUS` | 204 | No body |
| GET | `/admin/roles/{roleCode}/permissions` | `IDENTITY_ROLE_PERM_READ` | 200 | Example `roleCode`: `ADMIN` |
| PUT | `/admin/roles/{roleCode}/permissions` | `IDENTITY_ROLE_PERM_MANAGE` | 200 | Body holds the permission code list |
| GET | `/admin/customers` | `IDENTITY_ADMIN` | 200 | Query: `page`, `size`, `query` |
| GET | `/admin/outbox-events/failed` | `IDENTITY_OUTBOX_READ` | 200 | Query: `eventType?`, `topic?`, `aggregateId?`, `failedFrom?`, `failedTo?`, `page`, `size` |
| GET | `/admin/outbox-events/{eventId}` | `IDENTITY_OUTBOX_READ` | 200 | Use an `eventId` from the failed list |
| POST | `/admin/outbox-events/{eventId}/replay` | `IDENTITY_OUTBOX_REPLAY` | 200 | No body, or `{ "reason":"swagger test" }` |

Outbox failed list example:

```bash
curl -s "http://localhost:8080/api/v1/admin/outbox-events/failed?page=0&size=20" \
  -H "Authorization: Bearer $ADMIN_TOKEN"
```

Expected `200` with a page of events where `status` is `FAILED`.
If the list is empty, that is valid: no failed outbox events exist. The failed-outbox list fix was
checked live on 2026-12-21: the call returned `200` with an empty page.

---

### 7.2 M03 — Catalog and Search (port 8083)

Swagger: `http://localhost:8083/swagger-ui.html`

Public endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/products` | Public | 200 | Query: `query?`, `category?`, `brand?`, `productType?`, `sort=featured\|newest\|priceAsc\|priceDesc`, `page=0`, `size=12` |
| GET | `/products/{id}` | Public | 200 | Use a product `id` from the list |
| GET | `/categories` | Public | 200 | No input |
| GET | `/brands` | Public | 200 | No input |
| GET | `/search/products` | Public | 200 | Query: `query?`, `category?`, `brand?`, `model?`, `productType?`, `priceMin?`, `priceMax?`, `discountMin?`, `discountMax?`, `featured?`, `variantSku?`, `sort?`, `page?`, `size?` |
| POST | `/search/products` | Public | 200 | JSON search body with the same fields plus `attributes: { "key": "value" }` |
| GET | `/products/{id}/variants` | Public | 200 | Use a product `id` |
| GET | `/products/{id}/media` | Public | 200 | Use a product `id` |
| GET | `/products/{id}/attributes` | Public | 200 | Use a product `id` |
| GET | `/recommendations/homepage?limit=8` | Public | 200 | Query: `limit` |
| GET | `/recommendations/products/{id}?limit=8` | Public | 200 | Use a product `id` |
| GET | `/recommendations/cart?productIds=<id1>,<id2>&limit=8` | Public | 200 | Query: `productIds`, `limit` |

Search example:

```bash
curl -s "http://localhost:8083/api/v1/search/products?query=phone&page=0&size=12"
```

Public test in Swagger: open `GET /api/v1/products`, click **Try it out**, fill `page=0, size=12`,
click **Execute**. Expected `200` and a page object with `content`.
A bad sort value or a missing product `id` returns `400` or `404` with the error JSON.

Buyer endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/wishlist` | Buyer | 200 | No input |
| POST | `/wishlist/items` | Buyer | 201 | `{ "productId":"<productId>" }` |
| DELETE | `/wishlist/items/{productId}` | Buyer | 204 | Use the product `id` |

Wishlist example:

```bash
curl -s -X POST http://localhost:8080/api/v1/wishlist/items \
  -H "Authorization: Bearer $BUYER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"productId":"<productId>"}'
```

Expected `201` with the saved item. After this, `GET /wishlist` includes the item.
`DELETE /wishlist/items/<productId>` returns `204` and removes it.

Admin endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/admin/products` | `CATALOG_ADMIN` | 200 | Query: `page`, `size`, filters |
| GET | `/admin/products/stats` | `CATALOG_ADMIN` | 200 | No input |
| POST | `/admin/products` | `CATALOG_ADMIN` | 201 | `{ "sku":"SWAG-SKU-001","name":"Swagger Test Product","brand":"SwaggerBrand","category":"Mobiles","description":"Test product","productType":"REFURBISHED","price":9999.00,"currency":"INR","imageUrl":null,"specs":"64GB","status":"ACTIVE","featured":false }` |
| PUT | `/admin/products/{id}` | `CATALOG_ADMIN` | 200 | Same body shape with changed values |
| GET | `/admin/attributes` | `CATALOG_ADMIN` | 200 | No input |
| POST | `/admin/attributes` | `CATALOG_ADMIN` | 201 | JSON attribute definition |
| GET | `/admin/products/{id}/attributes` | `CATALOG_ADMIN` | 200 | Use a product `id` |
| PUT | `/admin/products/{id}/attributes` | `CATALOG_ADMIN` | 200 | JSON object with attribute values |
| GET | `/admin/products/{id}/variants` | `CATALOG_ADMIN` | 200 | Use a product `id` |
| POST | `/admin/products/{id}/variants` | `CATALOG_ADMIN` | 201 | JSON variant body |
| PUT | `/admin/products/variants/{variantId}` | `CATALOG_ADMIN` | 200 | JSON variant body |
| GET | `/admin/products/{id}/media` | `CATALOG_ADMIN` | 200 | Use a product `id` |
| POST | `/admin/products/{id}/media` | `CATALOG_ADMIN` | 201 | JSON media body (`url`, `mediaType`, primary flag) |
| PATCH | `/admin/products/{id}/media/{mediaId}/primary` | `CATALOG_ADMIN` | 200 | No body |
| DELETE | `/admin/products/{id}/media/{mediaId}` | `CATALOG_ADMIN` | 204 | No body |
| GET | `/admin/recommendation-rules` | `CATALOG_ADMIN` | 200 | No input |
| POST | `/admin/recommendation-rules` | `CATALOG_ADMIN` | 201 | JSON rule body |
| PATCH | `/admin/recommendation-rules/{id}/active` | `CATALOG_ADMIN` | 200 | `{ "active": true }` |

Create-product example:

```bash
curl -s -X POST http://localhost:8080/api/v1/admin/products \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "sku": "SWAG-SKU-001",
    "name": "Swagger Test Product",
    "brand": "SwaggerBrand",
    "category": "Mobiles",
    "description": "Created from the Swagger testing guide",
    "productType": "REFURBISHED",
    "price": 9999.00,
    "currency": "INR",
    "specs": "64GB",
    "status": "ACTIVE",
    "featured": false
  }'
```

Expected `201`. Save `id` as `productId`. Then check `GET /products/<productId>` is `200`
and the new item appears in `GET /products`.
The category and brand facet lists read from stored products. Check them after this call.

---

### 7.3 M04 — Inventory and Refurbishment (port 8084)

Swagger: `http://localhost:8084/swagger-ui.html`

Public endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/inventory/availability/{catalogProductId}` | Public | 200 | Use a product `id`. Query: `storeId?` |
| GET | `/inventory/availability?productIds=<id1>,<id2>` | Public | 200 | Query: `productIds` (repeat or comma list), `storeId?` |

Availability example:

```bash
curl -s "http://localhost:8084/api/v1/inventory/availability/<productId>"
```

Expected `200` with fields `catalogProductId`, `availableUnits`, `reservedUnits`,
`quantityAvailableUnits`, `inventoryModel`, `purchasable`.
For a product without stock, the call still returns `200` with zero or low values.
A malformed product `id` returns `400`.

Admin endpoints (all need `INVENTORY_ADMIN`):

| Method | Path | Success | Example input |
| --- | --- | --- | --- |
| GET | `/admin/inventory/devices` | 200 | Query filters, `page`, `size` |
| GET | `/admin/inventory/devices/{id}` | 200 | Device `id` from the list |
| GET | `/admin/inventory/stats` | 200 | No input |
| POST | `/admin/inventory/supplier-stock` | 201 | JSON supplier stock body |
| POST | `/admin/inventory/devices/{id}/inspection` | 200 | JSON inspection body |
| POST | `/admin/inventory/devices/{id}/quality-checks` | 200 | JSON quality check body |
| POST | `/admin/inventory/devices/{id}/refurbishment/start` | 200 | JSON body as shown in Swagger |
| POST | `/admin/inventory/devices/{id}/refurbishment/complete` | 200 | JSON body as shown in Swagger |
| POST | `/admin/inventory/devices/{id}/approve` | 200 | JSON body as shown in Swagger |
| POST | `/admin/inventory/devices/{id}/scrap` | 200 | JSON body as shown in Swagger |
| POST | `/admin/inventory/devices/{id}/move` | 200 | JSON move body (destination warehouse/store) |
| GET | `/admin/inventory/warehouses` | 200 | No input |
| POST | `/admin/inventory/warehouses` | 201 | JSON warehouse body |
| POST | `/admin/inventory/warehouses/{id}/store-mapping` | 200 | JSON mapping body |
| GET | `/admin/inventory/stock` | 200 | Query filters, `page`, `size` |
| GET | `/admin/inventory/stock/low-stock` | 200 | No input |
| POST | `/admin/inventory/stock/receipts` | 201 | JSON receipt body |
| POST | `/admin/inventory/stock/adjustments` | 200 | JSON adjustment body |
| POST | `/admin/inventory/stock/transfers` | 201 | JSON transfer body |
| PUT | `/admin/inventory/stock/thresholds` | 200 | JSON threshold body |
| GET | `/admin/inventory/stock/product-configs/{catalogProductId}` | 200 | Product `id` |
| PUT | `/admin/inventory/stock/product-configs/{catalogProductId}` | 200 | JSON config body |

Test order for admin calls: create or find a device, then run the action endpoints in the
step order shown in Swagger. Action endpoints reject a wrong state with `409` (for example
approve a device that is not ready). Each call returns the changed record.

---

### 7.4 M05 — Pricing and Checkout (port 8085)

Swagger: `http://localhost:8085/swagger-ui.html`

Public and buyer endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/pricing/gst-configuration` | User (gateway) | 200 | No input |
| POST | `/pricing/shipping/quote` | Buyer or Admin | 200 | `{ "pincode":"560001","city":"Bengaluru","state":"Karnataka","subtotal":9999.00 }` |
| GET | `/carts` | Buyer | 200 | Returns the caller cart (empty cart is valid) |
| POST | `/carts/items` | Buyer | 201 | `{ "productId":"<productId>","quantity":1 }` |
| PATCH | `/carts/items/{itemId}` | Buyer | 200 | `{ "quantity":2 }` |
| DELETE | `/carts/items/{itemId}` | Buyer | 200 | `itemId` is `items[].id` from the cart response, not the product id |
| DELETE | `/carts` | Buyer | 200 | No input |
| GET | `/checkout/preview` | Buyer | 200 | Query: `fulfillmentMode=DELIVERY`, `state=Karnataka`, `city=Bengaluru`, `pincode=560001`, `couponCode?` |
| POST | `/checkout/orders` | Buyer | 201 | Checkout body below. Header `Idempotency-Key: <new uuid>` is optional but recommended |

Cart example:

```bash
curl -s http://localhost:8080/api/v1/carts \
  -H "Authorization: Bearer $BUYER_TOKEN"

curl -s -X POST http://localhost:8080/api/v1/carts/items \
  -H "Authorization: Bearer $BUYER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"productId":"<productId>","quantity":1}'
```

Expected `201` with `cartId`, `items[]`, `itemCount`, `subtotal`, `currency`, `updatedAt`.
Save `items[0].id` as `itemId`.

Checkout order example:

```bash
curl -s -X POST http://localhost:8080/api/v1/checkout/orders \
  -H "Authorization: Bearer $BUYER_TOKEN" \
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
    "couponCode": null,
    "fulfillmentMode": "DELIVERY",
    "storeId": null,
    "pickupContactName": null,
    "pickupContactPhone": null
  }'
```

Expected `201` with the order object (`id`, `orderNumber`, `status: "PENDING_PAYMENT"`,
`total`, `items[]`, `timeline[]`). Save `id` as `orderId`.
For `PICKUP`, send `fulfillmentMode: "PICKUP"`, a real `storeId`, and the pickup contact fields.
Empty cart returns `400 CART_EMPTY`. Reusing the same `Idempotency-Key` for a different request
returns `409 IDEMPOTENCY_KEY_REUSED`.

Admin endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/admin/pricing/tax-configurations` | `PRICING_ADMIN` | 200 | No input |
| POST | `/admin/pricing/tax-configurations` | `PRICING_ADMIN` | 201 | `{ "categoryId":"<categoryId>","productId":null,"hsnSac":"8517","gstRate":18.00 }` |
| PATCH | `/admin/pricing/tax-configurations/{id}/active` | `PRICING_ADMIN` | 200 | `{ "active": true }` |
| GET | `/admin/pricing/gst-configuration` | `PRICING_ADMIN` | 200 | No input |
| PUT | `/admin/pricing/gst-configuration` | `PRICING_ADMIN` | 200 | JSON GST registration body |
| GET | `/admin/promotions/coupons` | `PRICING_ADMIN` | 200 | No input |
| POST | `/admin/promotions/coupons` | `PRICING_ADMIN` | 201 | JSON coupon body (`code`, `discountType`, `discountValue`, ...) |
| PATCH | `/admin/promotions/coupons/{id}/active` | `PRICING_ADMIN` | 200 | `{ "active": true }` |
| GET | `/admin/promotions/rules` | `PRICING_ADMIN` | 200 | No input |
| POST | `/admin/promotions/rules` | `PRICING_ADMIN` | 201 | JSON promotion rule body |
| PATCH | `/admin/promotions/rules/{id}/active` | `PRICING_ADMIN` | 200 | `{ "active": true }` |
| GET | `/admin/pricing/shipping-zones` | `PRICING_ADMIN` | 200 | No input |
| POST | `/admin/pricing/shipping-zones` | `PRICING_ADMIN` | 201 | `{ "name":"Karnataka","country":"India","state":"Karnataka","city":null,"pincodePrefix":"56" }` |
| GET | `/admin/pricing/shipping-rates` | `PRICING_ADMIN` | 200 | Query: `zoneId?` |
| POST | `/admin/pricing/shipping-rates` | `PRICING_ADMIN` | 201 | JSON shipping rate body (`zoneId`, `rateType`, `baseRate`, ...) |

Test order: list tax configurations first. Create a tax row for a real product or category,
then call `GET /pricing/gst-configuration` and `POST /pricing/shipping/quote` to check the change.

---

### 7.5 M06 — Order and Fulfillment (port 8086)

Swagger: `http://localhost:8086/swagger-ui.html`

Buyer endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/orders` | Buyer | 200 | Query: `status?`, `query?`, `page=0`, `size=10` |
| GET | `/orders/{id}` | Buyer | 200 | Use `orderId` from checkout |
| POST | `/orders/{id}/cancel` | Buyer | 200 | No body |
| GET | `/orders/{orderId}/shipments` | Buyer | 200 | Use `orderId` |
| POST | `/orders/{orderId}/cancel-items` | Buyer | 200 | `{ "reason":"Swagger test", "items":[{"orderItemId":"<orderItemId>","quantity":1}] }` |
| GET | `/orders/{orderId}/invoice` | Buyer | 200 | Use `orderId` |

Buyer order example:

```bash
curl -s "http://localhost:8080/api/v1/orders?page=0&size=10" \
  -H "Authorization: Bearer $BUYER_TOKEN"

curl -s "http://localhost:8080/api/v1/orders/<orderId>" \
  -H "Authorization: Bearer $BUYER_TOKEN"
```

Expected `200`. A buyer sees only their own orders. Another buyer's order returns `404` or `403`
as defined in the order service. Check `status`, `paymentStatus`, `items[]`, and `timeline[]`.

Admin endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/admin/orders` | `ORDER_ADMIN` | 200 | Query: `status?`, `query?`, `page=0`, `size=10` |
| GET | `/admin/orders/{id}` | `ORDER_ADMIN` | 200 | Order `id` |
| POST | `/admin/orders/{id}/status` | `ORDER_ADMIN` | 200 | `{ "targetStatus":"CONFIRMED","note":"swagger test" }` |
| GET | `/admin/orders/{orderId}/shipments` | `ORDER_ADMIN` | 200 | Order `id` |
| POST | `/admin/orders/{orderId}/shipments` | `ORDER_ADMIN` | 201 | `{ "storeId":"<storeId>","fulfillmentType":"DELIVERY","courierProvider":null,"trackingNumber":null,"shippingFee":0,"subsidyAmount":0,"items":[{"orderItemId":"<orderItemId>","quantity":1}] }` |
| POST | `/admin/orders/shipments/{shipmentId}/status` | `ORDER_ADMIN` | 200 | `{ "status":"DISPATCHED","courierProvider":"BlueDart","trackingNumber":"BD123456","trackingUrl":null,"manualTrackingNote":null }` |
| GET | `/admin/orders/{orderId}/cancellations` | `ORDER_ADMIN` | 200 | Order `id` |
| POST | `/admin/orders/{orderId}/cancel-items` | `ORDER_ADMIN` | 200 | `{ "reason":"Admin cancel from Swagger", "items":[{"orderItemId":"<orderItemId>","quantity":1}] }` |
| POST | `/admin/orders/cancellations/{cancellationId}/refund` | `ORDER_ADMIN` | 200 | No body |
| GET | `/admin/orders/{orderId}/invoice` | `ORDER_ADMIN` | 200 | Order `id` |
| POST | `/admin/orders/{orderId}/invoice` | `ORDER_ADMIN` | 201 | Invoice body as shown in Swagger |
| GET | `/admin/invoices` | `ORDER_ADMIN` | 200 | Query: `page`, `size`, filters |
| GET | `/admin/invoices/{invoiceId}` | `ORDER_ADMIN` | 200 | Invoice `id` |
| POST | `/admin/invoices/{invoiceId}/cancel` | `ORDER_ADMIN` | 200 | `{ "reason":"Swagger test" }` |
| POST | `/admin/invoices/{invoiceId}/credit-notes` | `ORDER_ADMIN` | 201 | JSON credit note body |
| POST | `/admin/invoices/{invoiceId}/debit-notes` | `ORDER_ADMIN` | 201 | JSON debit note body |
| GET | `/admin/gst/reports/summary` | `ORDER_ADMIN` | 200 | Query: `from?`, `to?` |

Order status update example:

```bash
curl -s -X POST http://localhost:8080/api/v1/admin/orders/<orderId>/status \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"targetStatus":"CONFIRMED","note":"swagger test"}'
```

Expected `200` with the updated order. Allowed target values:
`CONFIRMED`, `PACKED`, `SHIPPED`, `DELIVERED`, `CANCELLED`.
A skipped or backwards move returns `409 INVALID_ORDER_TRANSITION`.
The order must be in a state that allows the move.

Shipment status example:

```bash
curl -s -X POST http://localhost:8080/api/v1/admin/orders/shipments/<shipmentId>/status \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"DISPATCHED","courierProvider":"BlueDart","trackingNumber":"BD123456"}'
```

Allowed shipment moves: `PENDING` -> `READY_FOR_PICKUP`, `DISPATCHED`, `CANCELLED`;
`READY_FOR_PICKUP` -> `PICKED_UP`, `CANCELLED`; `PICKED_UP` -> `DELIVERED`;
`DISPATCHED` -> `IN_TRANSIT`, `DELIVERED`; `IN_TRANSIT` -> `DELIVERED`.
`DISPATCHED` and `IN_TRANSIT` need a courier provider and tracking number.
A bad move returns `409 INVALID_SHIPMENT_TRANSITION`.
The shipment status fix was checked live on 2026-12-21: `PENDING` -> `READY_FOR_PICKUP` returned
`200` and wrote the order status history row.

The order service calls other services during some actions (inventory, payment).
If a downstream service is down, the call can return `409` or `502` with a service error code.

---

### 7.6 M07 — Payment and Settlement (port 8087)

Swagger: `http://localhost:8087/swagger-ui.html`

Buyer endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/payments` | Buyer | 200 | Query: `status?`, `page=0`, `size=10` |
| GET | `/payments/{id}` | Buyer | 200 | Payment `id` |
| POST | `/payments` | Buyer | 201 | `{ "orderId":"<orderId>","method":"COD" }`. Header `Idempotency-Key` is optional. |
| POST | `/payments/{id}/verify` | Buyer | 200 | `{ "razorpayOrderId":"<gatewayOrderId>","razorpayPaymentId":"<paymentId>","razorpaySignature":"<signature>" }` |
| GET | `/payments/{id}/refunds` | Buyer | 200 | Payment `id` |
| GET | `/selling-payments` | Buyer | 200 | Query: `requestId?`, `status?`, `page=0`, `size=10` |

COD payment example:

```bash
curl -s -X POST http://localhost:8080/api/v1/payments \
  -H "Authorization: Bearer $BUYER_TOKEN" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: 8a6f4d2c-1111-4222-8333-444455556666" \
  -d '{"orderId":"<orderId>","method":"COD"}'
```

Expected `201` with `id`, `orderId`, `amount`, `status: "PENDING_COD"`, `method: "COD"`.
The order moves to `CONFIRMED`. Do not call `/verify` for COD. It returns `409 NOT_ONLINE_PAYMENT`.

Allowed `method` values: `UPI`, `CARD`, `NETBANKING`, `WALLET`, `COD`.
Online payment needs Razorpay credentials in the payment service config.
Without them, `POST /payments` with an online method returns `503 PAYMENT_GATEWAY_NOT_CONFIGURED`.
A bad method returns `400 INVALID_PAYMENT_METHOD`.
Paying an order that already has a payment returns `409 ORDER_ALREADY_PAID`.

#### Online payment verification (`POST /payments/{id}/verify`)

The backend now checks the payment on the server. It runs these checks in order:

1. `razorpayOrderId` must match the payment `gatewayOrderId`.
2. The HMAC signature must match `razorpayOrderId|razorpayPaymentId`, using `RAZORPAY_KEY_SECRET`.
3. The backend calls Razorpay `GET /payments/{razorpayPaymentId}` and checks:
   - `order_id` equals the Razorpay order id,
   - `amount` equals the payment amount in paise (amount x 100),
   - `currency` equals the payment currency,
   - the payment is captured (`captured: true` or `status: "captured"`).

| Failure | HTTP | Code | What to do |
| --- | ---: | --- | --- |
| Razorpay order id does not match the payment | 400 | `PAYMENT_ORDER_MISMATCH` | Use the `gatewayOrderId` from the payment response |
| Signature is wrong or reused from another payment | 400 | `PAYMENT_SIGNATURE_INVALID` | Use the signature from the Razorpay checkout callback for this payment |
| Gateway payment belongs to another order | 400 | `PAYMENT_GATEWAY_ORDER_MISMATCH` | Check the `razorpayPaymentId` for this order |
| Gateway amount does not match the order amount | 400 | `PAYMENT_AMOUNT_MISMATCH` | Use a real payment for this exact order amount |
| Gateway currency does not match | 400 | `PAYMENT_CURRENCY_MISMATCH` | Use an INR payment |
| Payment record already has another gateway payment id | 409 | `PAYMENT_GATEWAY_MISMATCH` | Use the payment id that belongs to this payment record |
| Gateway payment is authorized but not captured | 409 | `PAYMENT_NOT_CAPTURED` | Capture the payment in the Razorpay test dashboard, then retry verify |
| Payment is not captured | 409 | `PAYMENT_NOT_CAPTURED` | Complete the payment in Razorpay, then retry verify |
| Payment is already `FAILED` | 409 | `PAYMENT_FAILED` | Create a new payment for the order |
| Payment status is not `PROCESSING` or `PAID_PENDING_CONFIRMATION` | 409 | `PAYMENT_NOT_VERIFIABLE` | Reload the payment and check its status |
| Razorpay did not return payment details | 502 | `PAYMENT_GATEWAY_ERROR` | Retry once. Check the Razorpay keys and logs |
| Razorpay is unreachable or timed out | 503 | `PAYMENT_GATEWAY_UNAVAILABLE` | Wait and retry. Check network access to `RAZORPAY_BASE_URL` |

Verify is safe to repeat. If the payment is already `SUCCESS`, a repeat call returns the same
`SUCCESS` payment and does not confirm the order again. If the call fails and the payment stays
`PROCESSING` or `PAID_PENDING_CONFIRMATION`, retry the same call with the same Razorpay values.

#### Test the Razorpay webhook from a terminal

Webhook testing needs `RAZORPAY_WEBHOOK_SECRET` set in the payment service run config.
The gateway does not route `/api/v1/webhooks/payments/razorpay`. Call the payment service port
directly.

```bash
PAYMENT_BASE="http://localhost:8087"
WEBHOOK_SECRET="<RAZORPAY_WEBHOOK_SECRET value>"
BODY='{"id":"evt_local_001","event":"payment.failed","payload":{"payment":{"entity":{"id":"pay_local_001","order_id":"order_local_001","error_description":"Local webhook test","notes":{"paymentId":"<paymentId>"}}}}}'
SIG=$(printf '%s' "$BODY" | openssl dgst -sha256 -hmac "$WEBHOOK_SECRET" | sed 's/^.* //')
curl -s -X POST "$PAYMENT_BASE/api/v1/webhooks/payments/razorpay" \
  -H "Content-Type: application/json" \
  -H "X-Razorpay-Signature: $SIG" \
  -d "$BODY"
```

Expected result:
- First call: `{"status":"PROCESSED","eventId":"evt_local_001","outcome":"..."}`.
  Use a real `paymentId` in `notes.paymentId` from a payment in `PROCESSING` or `FAILED` status.
  `payment.failed` moves the payment to `FAILED`.
- Same call again: `{"status":"DUPLICATE","eventId":"evt_local_001"}`. No second change happens.
  Use a new event `id` for each new test event.
- Event `id` missing: `400 WEBHOOK_EVENT_ID_MISSING`.
- Wrong signature: `401 WEBHOOK_SIGNATURE_INVALID`.
- Webhook secret not set: `503 PAYMENT_WEBHOOK_NOT_CONFIGURED`.

Failed event retry: if the first processing fails (for example, the order service is down), the
call returns an error and the payment is not confirmed. Fix the cause, then send the same body and
signature again. The event is processed again. A completed event is not processed twice.

Admin endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/admin/payments` | `PAYMENT_ADMIN` | 200 | Query filters, `page`, `size` |
| POST | `/admin/payments/{paymentId}/refunds` | `PAYMENT_ADMIN` | 201 | `{ "amount": 100.00, "reason": "Swagger test", "idempotencyKey": "<new uuid>" }` |
| GET | `/admin/payments/refunds` | `PAYMENT_ADMIN` | 200 | Query filters, `page`, `size` |
| PATCH | `/admin/payments/refunds/{refundId}/status` | `PAYMENT_ADMIN` | 200 | `{ "status":"COMPLETED" }` (or `PROCESSING`, `FAILED`) |
| GET | `/admin/payments/audit` | `PAYMENT_ADMIN` | 200 | Query filters |
| GET | `/admin/payments/reconciliation` | `PAYMENT_ADMIN` | 200 | Query filters |

Refund example:

```bash
curl -s -X POST http://localhost:8080/api/v1/admin/payments/<paymentId>/refunds \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"amount": 100.00, "reason": "Swagger test"}'
```

Expected `201` (or the error code from section 3.7.7: `PAYMENT_NOT_FOUND`,
`PAYMENT_NOT_REFUNDABLE`, `REFUND_EXCEEDS_BALANCE`). Use a small amount and a successful payment.

---

### 7.7 M08 — Operations: stores, repairs, selling, content, procurement (port 8088)

Swagger: `http://localhost:8088/swagger-ui.html`

Public and buyer endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/stores` | Public | 200 | Query: `city?` |
| GET | `/stores/{id}` | Public | 200 | Store `id` from the list |
| GET | `/stores/{id}/slots?date=YYYY-MM-DD` | Public | 200 | Query: `date` (required) |
| POST | `/repairs` | Buyer | 201 | `{ "device":"Example Phone","issue":"Screen flicker","storeId":"<storeId>","date":"2026-12-22","slot":"10:00","notes":"Swagger test" }` |
| GET | `/repairs/mine` | Buyer | 200 | No input |
| POST | `/repairs/{id}/estimate` | Buyer | 200 | `{ "approved": true }` |
| POST | `/selling-requests` | Buyer | 201 | Selling request body below |
| GET | `/selling-requests` | Buyer | 200 | Query: `status?`, `query?`, `page=0`, `size=10` |
| GET | `/selling-requests/{id}` | Buyer | 200 | Request `id` |
| POST | `/selling-requests/{id}/cancel` | Buyer | 200 | `{ "reason":"Swagger test" }` |
| POST | `/selling-requests/{id}/attachments` | Buyer | 201 | Multipart: `file` (choose a file), query `attachmentType?` |
| GET | `/selling-requests/{id}/attachments/{attachmentId}/download` | Buyer | 200 | Returns file bytes |
| DELETE | `/selling-requests/{id}/attachments/{attachmentId}` | Buyer | 204 | No input |
| GET | `/homepage` | User (gateway) | 200 | No input |
| GET | `/homepage/banners` | User (gateway) | 200 | No input |
| GET | `/homepage/campaigns` | User (gateway) | 200 | No input |
| GET | `/media/{id}/content` | User (gateway) | 200 | Media `id`; returns binary content |

Repair example:

```bash
curl -s -X POST http://localhost:8080/api/v1/repairs \
  -H "Authorization: Bearer $BUYER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"device":"Example Phone","issue":"Screen flicker","storeId":"<storeId>","date":"2026-12-22","slot":"10:00","notes":"Swagger test"}'
```

Expected `201` with `id`, `device`, `issue`, `estimate`, `status`, `date`, `slot`.
A past date or an unknown store returns `400` or `404`.

Selling request example:

```bash
curl -s -X POST http://localhost:8080/api/v1/selling-requests \
  -H "Authorization: Bearer $BUYER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "deviceCategory": "Mobile Phone",
    "brand": "ExampleBrand",
    "model": "X1",
    "variant": "128GB",
    "storage": "128GB",
    "purchaseYear": 2023,
    "imeiSerial": "IMEI123456789012345",
    "conditionChecklist": {"screen": "good", "battery": "good"},
    "accessories": ["charger"],
    "customerNotes": "Swagger test",
    "visitType": "STORE_VISIT",
    "preferredStoreId": "<storeId>",
    "addressLine1": null,
    "addressLine2": null,
    "city": "Bengaluru",
    "state": "Karnataka",
    "pincode": "560001",
    "customerName": "Asha Rao",
    "customerPhone": "9876543210",
    "customerEmail": "buyer2@test.local"
  }'
```

Expected `201` with `CustomerDetail` (`id`, `status`, ...). Open Swagger to see the exact
allowed values for `visitType` and required fields before you send the body.

File upload in Swagger: open `POST /api/v1/selling-requests/{id}/attachments`, click
**Try it out**, type the request `id`, choose a small test file, set `attachmentType` if shown,
click **Execute**. Expected `201` with an attachment record. Then use the download endpoint
with the returned `attachmentId`.

To delete an attachment, open `DELETE /api/v1/selling-requests/{id}/attachments/{attachmentId}`
(or the admin variant), click **Try it out**, enter both ids, click **Execute**. Expected `204`.

Admin endpoints (all need `STORE_OPS_ADMIN` unless shown otherwise):

| Group | Endpoints |
| --- | --- |
| Stores | `GET /admin/stores`, `GET /admin/stores/{id}`, `POST /admin/stores` (201), `PUT /admin/stores/{id}` |
| Selling requests | `GET /admin/selling-requests`, `GET /admin/selling-requests/{id}`, `POST /admin/selling-requests/{id}/status`, `POST /admin/selling-requests/{id}/notes`, `POST /admin/selling-requests/{id}/messages`, `POST /admin/selling-requests/{id}/schedule`, `POST /admin/selling-requests/{id}/inspection/start`, `POST /admin/selling-requests/{id}/inspection/complete`, `POST /admin/selling-requests/{id}/collect`, `POST /admin/selling-requests/{id}/payment/initiate`, `POST /admin/selling-requests/{id}/payment/record`, `POST /admin/selling-requests/{id}/inventory-intake` (201), `POST /admin/selling-requests/{id}/corrections` (201), `GET /admin/selling-requests/{id}/corrections`, `GET /admin/selling-requests/reports/acquisition` (200 file), `POST /admin/selling-requests/{id}/attachments` (201), `GET /admin/selling-requests/{id}/attachments/{attachmentId}/download` (200 file), `DELETE /admin/selling-requests/{id}/attachments/{attachmentId}` (204), `POST /admin/selling-requests/{id}/inspections` (201), `GET /admin/selling-requests/{id}/inspections` |
| Appointments | `GET /admin/appointments`, `GET /admin/appointments/{id}`, `PATCH /admin/appointments/{id}/reschedule`, `PATCH /admin/appointments/{id}/status` |
| Marketplace | `GET /admin/marketplace`, `POST /admin/marketplace/repairs/{id}`, `POST /admin/marketplace/stores/{id}`, `POST /admin/marketplace/offers/{id}` — needs `ROLE_ADMIN` only |
| Media | `POST /admin/media` (201, multipart file), `GET /admin/media`, `GET /admin/media/{id}`, `PUT /admin/media/{id}`, `PATCH /admin/media/{id}/active`, `DELETE /admin/media/{id}` (204) |
| Homepage | `GET/POST /admin/homepage/banners`, `PUT /admin/homepage/banners/{id}`, `PATCH /admin/homepage/banners/{id}/active`, `GET/POST /admin/homepage/campaigns`, `PUT /admin/homepage/campaigns/{id}`, `PATCH /admin/homepage/campaigns/{id}/active`, `GET/POST /admin/homepage/sections`, `PUT /admin/homepage/sections/{id}`, `PATCH /admin/homepage/sections/{id}/active`, `POST /admin/homepage/sections/{id}/items`, `DELETE /admin/homepage/sections/{sectionId}/items/{itemId}`, `PATCH /admin/homepage/sections/{sectionId}/items/{itemId}/active` |
| Checklists | `GET /admin/inspection-checklists`, `POST /admin/inspection-checklists` (201), `GET /admin/inspection-checklists/{id}`, `GET /admin/inspection-checklists/active`, `PATCH /admin/inspection-checklists/{id}/active` |
| Shipping | `GET/POST /admin/shipping/couriers`, `GET/PUT /admin/shipping/couriers/{id}`, `PATCH /admin/shipping/couriers/{id}/active`, `GET/POST /admin/shipping/couriers/{id}/regions`, `GET /admin/shipping/courier-regions`, `PATCH /admin/shipping/courier-regions/{regionId}/active`, `POST /admin/shipping/couriers/select`, `POST /admin/shipping/tracking` (201), `GET /admin/shipping/tracking` |
| Suppliers | `GET/POST /admin/suppliers`, `GET/PUT /admin/suppliers/{id}`, `PATCH /admin/suppliers/{id}/active`, `GET /admin/suppliers/{id}/history` |
| Purchase orders | `GET/POST /admin/purchase-orders`, `GET /admin/purchase-orders/{id}`, `POST /admin/purchase-orders/{id}/approve`, `POST /admin/purchase-orders/{id}/cancel`, `POST /admin/purchase-orders/{id}/receipts` (201), `GET /admin/purchase-orders/{id}/receipts`, `GET /admin/purchase-order-receipts/{receiptId}` |
| Supplier payments | `GET/POST /admin/supplier-payments`, `POST /admin/supplier-payments/{id}/reconcile` |
| Procurement report | `GET /admin/procurement/reports` |

For each action endpoint, open it in Swagger to see the exact JSON body fields.
Most actions return `200` with the updated record. State guards return `409`
(for example `APPOINTMENT_NOT_RESCHEDULABLE`, `ATTACHMENT_NOT_ALLOWED`, `CHECKLIST_INACTIVE`).

---

### 7.8 M09 — Support, returns, warranty, notifications (port 8089)

Swagger: `http://localhost:8089/swagger-ui.html`

Buyer endpoints:

| Method | Path | Auth | Success | Example input |
| --- | --- | --- | --- | --- |
| GET | `/support/tickets` | Buyer | 200 | Query: `status?`, `page=0`, `size=10` |
| POST | `/support/tickets` | Buyer | 201 | `{ "subject":"Swagger test ticket","category":"ORDER","description":"Created from Swagger" }` — check allowed `category` values in Swagger |
| GET | `/support/tickets/{id}` | Buyer | 200 | Ticket `id` |
| POST | `/support/tickets/{id}/messages` | Buyer | 200 | `{ "message":"Adding a message from Swagger" }` |
| POST | `/returns` | Buyer | 201 | Return body below |
| GET | `/returns` | Buyer | 200 | Query: `page=0`, `size=20` |
| GET | `/returns/{id}` | Buyer | 200 | Return `id` |
| POST | `/returns/{id}/cancel` | Buyer | 200 | No body |
| GET | `/return-policies/effective` | User (gateway) | 200 | Query: `categoryId=<uuid>`, `date?=YYYY-MM-DD` |
| GET | `/warranty/entitlements` | Buyer | 200 | No input |
| POST | `/warranty/claims` | Buyer | 201 | `{ "entitlementId":"<entitlementId>","issueDescription":"Swagger test claim" }` |
| GET | `/warranty/claims` | Buyer | 200 | Query: `page=0`, `size=20` |
| GET | `/warranty/claims/{id}` | Buyer | 200 | Claim `id` |
| GET | `/warranty/policies/effective` | User (gateway) | 200 | Query: `categoryId=<uuid>`, `date?` |
| GET | `/notifications/preferences` | Buyer or Admin | 200 | No input |
| PUT | `/notifications/preferences` | Buyer or Admin | 200 | `{ "eventCategory":"ORDER","channel":"EMAIL","enabled":true }` |

Support ticket example:

```bash
curl -s -X POST http://localhost:8080/api/v1/support/tickets \
  -H "Authorization: Bearer $BUYER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"subject":"Swagger test ticket","category":"ORDER","description":"Created from Swagger"}'
```

Expected `201` with `id`, `ticketReference`, `userId`, `subject`, `category`, `description`,
`status`, `createdAt`, `updatedAt`, `resolvedAt`, `messages[]`.

Return example (use an order that is `DELIVERED` and a real `orderItemId`, `productId`, `categoryId`):

```bash
curl -s -X POST http://localhost:8080/api/v1/returns \
  -H "Authorization: Bearer $BUYER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "orderId": "<orderId>",
    "returnMethod": "PICKUP",
    "pickupAddress": "12 MG Road, Bengaluru 560001",
    "reason": "Swagger test return",
    "items": [
      {
        "orderItemId": "<orderItemId>",
        "productId": "<productId>",
        "categoryId": "<categoryId>",
        "quantity": 1
      }
    ]
  }'
```

Expected `201` with `ReturnDetail` (`id`, `status: "REQUESTED"`, `items[]`, ...).
A wrong order status or item returns `400` or `409` (for example return window or eligibility error).

Admin endpoints (all need `SUPPORT_ADMIN`):

| Method | Path | Success | Example input |
| --- | --- | --- | --- |
| GET | `/admin/support/tickets` | 200 | Query: `status?`, `page`, `size` |
| GET | `/admin/support/tickets/{id}` | 200 | Ticket `id` |
| PATCH | `/admin/support/tickets/{id}/status` | 200 | `{ "status":"IN_PROGRESS" }` |
| POST | `/admin/support/tickets/{id}/messages` | 200 | `{ "message":"Admin reply from Swagger" }` |
| GET | `/admin/return-policies` | 200 | Query: `categoryId?` |
| POST | `/admin/return-policies` | 201 | JSON return policy body |
| POST | `/admin/return-policies/{id}/active` | 200 | `{ "active": true }` |
| GET | `/admin/returns` | 200 | Query: `status?`, `orderId?`, `page`, `size` |
| GET | `/admin/returns/{id}` | 200 | Return `id` |
| POST | `/admin/returns/{id}/pickup` | 200 | `{ "pickupScheduledAt":"2026-12-22T10:00:00+05:30","pickupAddress":"12 MG Road, Bengaluru 560001" }` |
| POST | `/admin/returns/{id}/received` | 200 | `{ "note":"Received at warehouse" }` (body is optional) |
| POST | `/admin/returns/{id}/inspections` | 200 | `{ "outcome":"PASSED","notes":"Looks fine" }` |
| POST | `/admin/returns/{id}/decision` | 200 | `{ "decision":"APPROVED","note":"Approved from Swagger" }` |
| POST | `/admin/returns/{id}/refund` | 200 | No body |
| GET | `/admin/warranty/policies` | 200 | No input |
| POST | `/admin/warranty/policies` | 201 | JSON warranty policy body |
| POST | `/admin/warranty/policies/{id}/active` | 200 | `{ "active": true }` |
| GET | `/admin/warranty/claims` | 200 | Query: filters, `page`, `size` |
| GET | `/admin/warranty/claims/{id}` | 200 | Claim `id` |
| POST | `/admin/warranty/claims/{id}/appointments` | 200 | JSON appointment body |
| POST | `/admin/warranty/claims/{id}/inspection` | 200 | JSON inspection body |
| POST | `/admin/warranty/claims/{id}/resolution` | 200 | JSON resolution body |
| POST | `/admin/warranty/claims/{id}/additional-charge` | 200 | JSON charge body |
| POST | `/admin/warranty/claims/{id}/refund` | 200 | JSON refund body |
| POST | `/admin/warranty/claims/{id}/cost` | 200 | JSON cost body |
| POST | `/admin/warranty/claims/{id}/close` | 200 | No body or JSON close body |
| GET | `/admin/warranty/reports` | 200 | Query: filters |
| GET | `/admin/notifications/templates` | 200 | No input |
| POST | `/admin/notifications/templates` | 201 | JSON template body |
| GET | `/admin/notifications/templates/{id}` | 200 | Template `id` |
| PUT | `/admin/notifications/templates/{id}` | 200 | JSON template body |
| PATCH | `/admin/notifications/templates/{id}/active` | 200 | `{ "active": true, "note":"Swagger test" }` |
| GET | `/admin/notifications/templates/{id}/versions` | 200 | Template `id` |
| GET | `/admin/notifications/templates/{id}/audit` | 200 | Template `id` |
| GET | `/admin/notifications/recipients` | 200 | No input |
| PUT | `/admin/notifications/recipients` | 200 | JSON recipient body |
| GET | `/admin/notification-delivery-logs` | 200 | Query: `status?`, `channel?`, `category?`, `userId?`, `page`, `size` |
| GET | `/admin/notification-delivery-logs/{id}` | 200 | Delivery `id` |
| POST | `/admin/notification-delivery-logs/{id}/retry` | 200 | No body |

Return workflow test order (use the return `id` from the buyer return call):

```bash
RETURN_ID="<returnId>"
AUTH="Authorization: Bearer $ADMIN_TOKEN"
BASE="http://localhost:8080/api/v1/admin/returns"

curl -s -X POST "$BASE/$RETURN_ID/pickup" -H "$AUTH" -H "Content-Type: application/json" \
  -d '{"pickupScheduledAt":"2026-12-22T10:00:00+05:30","pickupAddress":"12 MG Road, Bengaluru 560001"}'
curl -s -X POST "$BASE/$RETURN_ID/received" -H "$AUTH" -H "Content-Type: application/json" \
  -d '{"note":"Received at warehouse"}'
curl -s -X POST "$BASE/$RETURN_ID/inspections" -H "$AUTH" -H "Content-Type: application/json" \
  -d '{"outcome":"PASSED","notes":"Looks fine"}'
curl -s -X POST "$BASE/$RETURN_ID/decision" -H "$AUTH" -H "Content-Type: application/json" \
  -d '{"decision":"APPROVED","note":"Approved from Swagger"}'
curl -s -X POST "$BASE/$RETURN_ID/refund" -H "$AUTH"
```

Check the status after each call:
`REQUESTED` -> `PICKUP_SCHEDULED` -> `INSPECTION_PENDING` -> `INSPECTION_PASSED`
-> `APPROVED` -> refund action.

Notes for local testing:
- `/return-policies/**` and `/admin/return-policies/**` are routed by the gateway.
  Earlier local builds returned `404 GATEWAY_NOT_FOUND`; the route is now in
  `infrastructure/revocart-gateway/src/main/resources/application.yml`.
  Checked live on 2026-12-21: `GET /api/v1/admin/return-policies` and
  `GET /api/v1/return-policies/effective?categoryId=00000000-0000-0000-0000-000000000001`
  returned `200` through `http://localhost:8080`.
- The refund route fix was checked live on 2026-12-21: `POST /admin/returns/{id}/refund` returned
  `200` and the return moved to `REFUND_PROCESSING` with `refund.status` = `PROCESSING`.
  If the order has no successful payment, the call returns `404 PAYMENT_NOT_FOUND` and the return
  stays `APPROVED` with `refund.status` = `PENDING`.

---

### 7.9 M10 — Reporting and Analytics (port 8090)

Swagger: `http://localhost:8090/swagger-ui.html`

All endpoints need `REPORTING_ADMIN`. The service calls the other services' internal endpoints,
so the other services must be running.

| Method | Path | Success | Example input |
| --- | --- | --- | --- |
| GET | `/admin/analytics/overview` | 200 | Query: date range as shown in Swagger |
| GET | `/admin/analytics/customers` | 200 | Query: date range |
| GET | `/admin/analytics/catalog` | 200 | Query: date range |
| GET | `/admin/analytics/inventory` | 200 | Query: date range |
| GET | `/admin/analytics/orders` | 200 | Query: date range |
| GET | `/admin/analytics/payments` | 200 | Query: date range |
| GET | `/admin/analytics/acquisitions` | 200 | Query: date range |
| GET | `/admin/analytics/support` | 200 | Query: date range |
| GET | `/admin/analytics/notifications` | 200 | Query: date range |
| GET | `/admin/reports/overview` | 200 | Query: date range |
| GET | `/admin/reports/{reportType}` | 200 | `reportType` value from Swagger |
| GET | `/admin/reports/snapshots/history` | 200 | Query: `page`, `size` |
| GET | `/admin/reports/{reportType}/export` | 200 file | Query: `format=pdf\|xlsx` |

Example:

```bash
curl -s http://localhost:8080/api/v1/admin/analytics/overview \
  -H "Authorization: Bearer $ADMIN_TOKEN"
```

Expected `200` with the overview payload. If a downstream service is down, the reporting
service returns a service error (`5xx`). Fix the downstream service first.
Reporting startup issue: see `docs/development/INTELLIJ_RUN_GUIDE.md` section 11.

---

## 8. Common problems in Swagger testing

| Symptom | Cause | Fix |
| --- | --- | --- |
| `401 UNAUTHORIZED` in Swagger **Try it out** on a protected endpoint | No token was entered in **Authorize**, the token expired, or the token was pasted with `Bearer ` in front | Click **Authorize**, paste the token value only (no `Bearer `), and try again. Get a new token if it is older than 15 minutes (section 4) |
| `401` with curl on a protected endpoint | Token is missing, expired (15 min), or signed by another identity instance (ephemeral key changed on restart) | Sign in again and copy the new `accessToken` |
| `403 FORBIDDEN` | Token has the wrong role, or the admin token lacks the permission code, or the account is suspended | Check `user.roles` in the login response; use an `ADMIN` token for `/admin/**`; check the permission code for the endpoint |
| `404 GATEWAY_NOT_FOUND` | The gateway route is missing or the service is not registered in Eureka | Call the service port directly for a local test, or check the gateway route and Eureka status |
| `404` on a service call | Wrong port, wrong path, or unknown ID | Compare the path with the service Swagger page and the ID with the record you created |
| `404` from Swagger UI page | Service is down or docs are blocked | Check the service log; check `GET /v3/api-docs` returns `200` |
| Gateway Swagger page has only "Gateway" | Gateway started without the `local` profile | Start the gateway with the `local` profile, or open the service Swagger URL directly |
| Gateway group shows "Failed to load API definition" | The service port in the group URL is down | Start that service, then refresh Swagger UI |
| `429 RATE_LIMIT_EXCEEDED` | Gateway rate limit hit (default 120/min; login 10/min; OTP 5/min; checkout 20/min; payments 20/min) | Wait for `Retry-After` seconds; do not repeat login or OTP calls in a loop |
| `500 INTERNAL_ERROR` on an endpoint | Backend defect or missing downstream dependency | Read the service log with the `correlationId` from the response. Check the error tables and known limits in `FRONTEND_API_GUIDE.md` |
| `503 PAYMENT_GATEWAY_NOT_CONFIGURED` | No Razorpay credentials in the local payment config | Test COD payment only; online payment needs real test credentials |
| `400 PAYMENT_AMOUNT_MISMATCH`, `PAYMENT_CURRENCY_MISMATCH`, or `PAYMENT_GATEWAY_ORDER_MISMATCH` | The Razorpay payment does not match this order | Use a real Razorpay test payment for the same order and amount. Do not reuse ids from another order |
| `409 PAYMENT_NOT_CAPTURED` | Razorpay payment is authorized but not captured, or not captured yet | Capture the payment in the Razorpay test dashboard, then retry verify |
| `502 PAYMENT_GATEWAY_ERROR` or `503 PAYMENT_GATEWAY_UNAVAILABLE` | The payment service could not fetch payment details from Razorpay | Check the Razorpay keys, network access, and `RAZORPAY_BASE_URL`. Retry the call |
| Webhook returns `{"status":"DUPLICATE"}` | The same webhook event was sent again | This is correct. Use a new event `id` for a new test |
| `503 PAYMENT_WEBHOOK_NOT_CONFIGURED` | `RAZORPAY_WEBHOOK_SECRET` is not set in the payment service config | Set the secret and restart the payment service |
| CORS error in browser console when loading gateway groups | Mixed host names or blocked origin | Open Swagger UI on `http://localhost:8080`, not `127.0.0.1`, and keep services on `localhost` |
| Empty list with `200` | Local database has no matching records | Create records first through admin or buyer flows |

Response header `X-Correlation-Id` (or the correlation ID in the error body) helps you find
the service log line for a failed call.

---

## 9. Test checklist for each endpoint

Use this checklist so each endpoint test is complete:

- [ ] Method and path match the service Swagger page and `FRONTEND_API_GUIDE.md`.
- [ ] Auth type is correct: Public, User, Buyer, or Admin with a permission code.
- [ ] A missing token gives `401`; a buyer token on an admin route gives `403`.
- [ ] Success status matches (for example `200`, `201`, or `204`).
- [ ] Response body has the expected fields and correct types.
- [ ] Required body fields left empty give `400 VALIDATION_FAILED`.
- [ ] Unknown ID gives `404` with the expected error code.
- [ ] Bad state change gives `409` with the expected error code.
- [ ] List endpoints return the page shape (`content`, `page`, `size`, `totalElements`, `totalPages`, `first`, `last`).
- [ ] Write calls change the record: check with the matching `GET` call.
- [ ] Gateway call and direct service call behave as expected (rate limit, role, routing).
- [ ] Test data is named clearly and cleaned up or noted.

---

## 10. What Swagger does not cover

- Swagger does not run webhooks for you. `POST /api/v1/webhooks/payments/razorpay`,
  `POST /api/v1/webhooks/notifications/**`, `POST /api/v1/webhooks/fulfillment/**`, and
  `POST /api/v1/webhooks/shipping/**` need provider signatures or tokens. Do not call them
  from the browser. For the Razorpay webhook, use the terminal recipe in section 7.6:
  it shows how to sign the body with `openssl` and how to check the duplicate response.
- Swagger shows `/internal/**` endpoints in the service spec. They need the
  `X-Internal-Token` header and are not routed by the gateway. Test them only with the
  internal token from your local env, and never from frontend code.
  In non-local profiles the payment service fails at startup if `REVOCART_INTERNAL_TOKEN` is
  empty, weak, or shorter than 32 characters.
- Swagger does not test rate limits through the gateway. Use curl against
  `http://localhost:8080` for that.
- Swagger does not show gateway routing. A path can exist in the service and still return
  `404 GATEWAY_NOT_FOUND` through the gateway if the route is missing.
- Swagger does not replace the full guided flows. For the end-to-end steps, see
  `docs/api/FRONTEND_API_GUIDE.md` section 9.
