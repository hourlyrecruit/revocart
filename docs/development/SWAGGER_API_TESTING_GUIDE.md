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
## 7. Complete endpoint catalog (generated from OpenAPI)

This section lists every endpoint exposed by the running services.
The data comes from each service `/v3/api-docs/{group}` endpoint.
Paths include the `/api/v1` prefix. Internal paths use `/internal/v1`.

Auth:
- `Public` — no token needed at the gateway.
- `Bearer` — click Authorize and paste an access token.
- Role and permission details are in the `403` response description for that endpoint.

ID placeholders such as `{id}`, `{userId}`, `{productId}` must be replaced with real values.
Get these values from the related GET or list endpoint first.

### Identity & Access Service (port 8081)

Base URL through the gateway: `http://localhost:8080`.
Direct service URL: `http://localhost:8081` (use this for `/internal/**` and webhooks).
Swagger UI: `http://localhost:8081/swagger-ui.html` or gateway group `identity`.

#### 01 - Account Security

##### POST `/api/v1/admin/users/{userId}/unlock`

- Purpose: Admin unlock
- Example: An admin unlocks a user account.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `userId` (string, required): ID from a previous response.
- Responses:
  - `204`: Account unlocked.
  - `404`: User not found. (`ErrorResponse`)
- Verify: After the write, call GET `/api/v1/admin/users/{userId}/unlock` or `/api/v1/admin/users/{userId}` to confirm the change.

##### POST `/api/v1/auth/password-reset/confirm`

- Purpose: Confirm password reset
- Example: A buyer confirms a password reset.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`PasswordResetConfirmRequest`)
  - Fields:
    - `target` (string, yes) minLength=1
    - `otpCode` (string, yes) minLength=1
    - `newPassword` (string, yes) minLength=12; maxLength=128
  - Sample request body:
    ```json
    {
      "target": "<target>",
      "otpCode": "<otpCode>",
      "newPassword": "<newPassword>"
    }
    ```
- Responses:
  - `204`: Password reset completed.
  - `400`: Invalid OTP or weak password. (`ErrorResponse`)
- Verify: After the write, call GET `/api/v1/auth/password-reset/confirm` to confirm the change.

##### POST `/api/v1/auth/password-reset/request`

- Purpose: Request password reset
- Example: A buyer requests a password reset.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`PasswordResetRequest`)
  - Fields:
    - `email` (string, yes) format=email; minLength=1
  - Sample request body:
    ```json
    {
      "email": "buyer@example.com"
    }
    ```
- Responses:
  - `200`: Password reset OTP sent (if email exists). Local development may return the code. (`OtpRequestResponse`)
  - Example success body for `200`:
    ```json
    {
      "target": "<target>",
      "expiresAt": "<date-time>",
      "message": "<message>",
      "devCode": "<devCode>"
    }
    ```
- Verify: After the write, call GET `/api/v1/auth/password-reset/request` to confirm the change.

#### 02 - Admin

##### GET `/api/v1/admin/roles/{roleCode}/permissions`

- Purpose: Get role permissions
- Example: An admin views permissions.
- Auth: Bearer JWT (Authorize). Protected. Required: needs ROLE_ADMIN and IDENTITY_ROLE_PERM_READ.
- Read-only.
- Path parameters:
  - `roleCode` (string, required): ID from a previous response.
- Responses:
  - `200`: Current permission codes for the role. (`RolePermissionsResponse`)
  - `400`: VALIDATION_FAILED; unknown role code. (`ErrorResponse`)
  - `401`: UNAUTHORIZED. (`ErrorResponse`)
  - `403`: FORBIDDEN; needs ROLE_ADMIN and IDENTITY_ROLE_PERM_READ. (`ErrorResponse`)
  - `404`: IDENTITY_ROLE_NOT_FOUND. (`ErrorResponse`)
  - Example success body for `200`:
    ```json
    {
      "role": "ADMIN",
      "permissions": [
        "<permissions>"
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/roles/{roleCode}/permissions` or `/api/v1/admin/roles/{roleCode}` to confirm the change.

##### GET `/api/v1/admin/permissions`

- Purpose: Get all permission codes in the permission catalogue, regardless of role, group, or user assignment.
- Example: An admin views the complete permission catalogue to render a checkbox list.
- Auth: Bearer JWT (Authorize). Protected. Required: needs ROLE_ADMIN and IDENTITY_ROLE_PERM_READ.
- Read-only.
- Responses:
  - `200`: All permission catalogue entries. (`PermissionResponse`)
  - `401`: UNAUTHORIZED. (`ErrorResponse`)
  - `403`: FORBIDDEN; needs ROLE_ADMIN and IDENTITY_ROLE_PERM_READ. (`ErrorResponse`)
- Example success body for `200`:
  ```json
  [
    {
      "code": "IDENTITY_USER_READ",
      "name": "Read Users",
      "moduleScope": "M01",
      "description": "View user information"
    }
  ]
  ```
- Frontend integration: use this endpoint for the complete catalogue and `GET /api/v1/admin/roles/{roleCode}/permissions` for the currently assigned role permissions. Do not merge group-level or user-level grants into the role-permission response.
- Difference: the catalogue endpoint returns every available permission code; the role endpoint returns only direct role-permission mappings.

##### PUT `/api/v1/admin/roles/{roleCode}/permissions`

- Purpose: Replace role permissions
- Example: An admin updates permissions.
- Auth: Bearer JWT (Authorize). Protected. Required: needs ROLE_ADMIN and IDENTITY_ROLE_PERM_MANAGE.
- Modifies data.
- Path parameters:
  - `roleCode` (string, required): ID from a previous response.
- Request body: `application/json` (`UpdateRolePermissionsRequest`)
  - Fields:
    - `permissions` (array, yes)
  - Sample request body:
    ```json
    {
      "permissions": [
        "<permissions>"
      ]
    }
    ```
- Responses:
  - `200`: Role permissions replaced. (`RolePermissionsResponse`)
  - `400`: VALIDATION_FAILED or PERMISSION_NOT_FOUND. (`ErrorResponse`)
  - `401`: UNAUTHORIZED. (`ErrorResponse`)
  - `403`: FORBIDDEN; needs ROLE_ADMIN and IDENTITY_ROLE_PERM_MANAGE. (`ErrorResponse`)
  - `404`: IDENTITY_ROLE_NOT_FOUND. (`ErrorResponse`)
  - `409`: IDENTITY_ADMIN_LOCKOUT_PREVENTED. (`ErrorResponse`)
  - Example success body for `200`:
    ```json
    {
      "role": "ADMIN",
      "permissions": [
        "<permissions>"
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/roles/{roleCode}/permissions` or `/api/v1/admin/roles/{roleCode}` to confirm the change.

##### POST `/api/v1/admin/staff-users`

- Purpose: Create staff user
- Example: An admin creates or submits staff users.
- Auth: Bearer JWT (Authorize). Protected. Required: needs ROLE_ADMIN and IDENTITY_STAFF_CREATE.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`CreateStaffUserRequest`)
  - Fields:
    - `fullName` (string, yes) minLength=2; maxLength=150
    - `email` (string, yes) format=email; minLength=1
    - `phone` (string, no) pattern=^\+[1-9]\d{7,14}$
    - `temporaryPassword` (string, yes) minLength=8; maxLength=128
    - `permissions` (array, no)
    - `permissions[].permissionCode` (string, yes) minLength=1
    - `permissions[].locationScope` (string, no) format=uuid
  - Sample request body:
    ```json
    {
      "fullName": "<fullName>",
      "email": "buyer@example.com",
      "phone": "<string matching pattern>",
      "temporaryPassword": "<temporaryPassword>",
      "permissions": [
        {
          "permissionCode": "<permissionCode>",
          "locationScope": "<uuid>"
        }
      ]
    }
    ```
- Responses:
  - `201`: Staff user created. (`UserProfileResponse`)
  - `400`: VALIDATION_FAILED or ROLE_NOT_FOUND. (`ErrorResponse`)
  - `401`: UNAUTHORIZED. (`ErrorResponse`)
  - `403`: FORBIDDEN; needs ROLE_ADMIN and IDENTITY_STAFF_CREATE. (`ErrorResponse`)
  - `409`: IDENTITY_DUPLICATE_EMAIL_OR_PHONE. (`ErrorResponse`)
  - Example success body for `201`:
    ```json
    {
      "userId": "<uuid>",
      "fullName": "<fullName>",
      "email": "<email>",
      "phone": "<phone>",
      "accountStatus": "PENDING_VERIFICATION",
      "isInternalStaff": false,
      "roles": [
        "<roles>"
      ],
      "permissions": [
        {
          "code": "<code>",
          "locationScope": "<uuid>"
        }
      ],
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/staff-users` to confirm the change.

##### PUT `/api/v1/admin/users/{userId}/permissions`

- Purpose: Update user permissions
- Example: An admin updates permissions.
- Auth: Bearer JWT (Authorize). Protected. Required: needs ROLE_ADMIN and IDENTITY_PERM_MANAGE.
- Modifies data.
- Path parameters:
  - `userId` (string, required): ID from a previous response.
- Request body: `application/json` (`UpdateUserPermissionsRequest`)
  - Fields:
    - `roles` (array, yes) minItems=1
    - `permissions` (array, no)
    - `permissions[].permissionCode` (string, yes) minLength=1
    - `permissions[].locationScope` (string, no) format=uuid
  - Sample request body:
    ```json
    {
      "roles": [
        "ADMIN"
      ],
      "permissions": [
        {
          "permissionCode": "<permissionCode>",
          "locationScope": "<uuid>"
        }
      ]
    }
    ```
- Responses:
  - `200`: Roles and direct grants replaced. (`UserProfileResponse`)
  - `400`: VALIDATION_FAILED, ROLE_NOT_FOUND or PERMISSION_NOT_FOUND. (`ErrorResponse`)
  - `401`: UNAUTHORIZED. (`ErrorResponse`)
  - `403`: FORBIDDEN; needs ROLE_ADMIN and IDENTITY_PERM_MANAGE. (`ErrorResponse`)
  - `404`: IDENTITY_USER_NOT_FOUND. (`ErrorResponse`)
  - `409`: IDENTITY_ADMIN_LOCKOUT_PREVENTED. (`ErrorResponse`)
  - Example success body for `200`:
    ```json
    {
      "userId": "<uuid>",
      "fullName": "<fullName>",
      "email": "<email>",
      "phone": "<phone>",
      "accountStatus": "PENDING_VERIFICATION",
      "isInternalStaff": false,
      "roles": [
        "<roles>"
      ],
      "permissions": [
        {
          "code": "<code>",
          "locationScope": "<uuid>"
        }
      ],
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/users/{userId}/permissions` or `/api/v1/admin/users/{userId}` to confirm the change.

##### POST `/api/v1/admin/users/{userId}/status`

- Purpose: Update user status
- Example: An admin creates or submits status.
- Auth: Bearer JWT (Authorize). Protected. Required: needs ROLE_ADMIN and IDENTITY_USER_STATUS.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `userId` (string, required): ID from a previous response.
- Request body: `application/json` (`UpdateUserStatusRequest`)
  - Fields:
    - `targetStatus` (string, yes) enum: PENDING_VERIFICATION, ACTIVE, SUSPENDED, DEACTIVATED
    - `reason` (string, yes) minLength=0; maxLength=500
  - Sample request body:
    ```json
    {
      "targetStatus": "PENDING_VERIFICATION",
      "reason": "<reason>"
    }
    ```
- Responses:
  - `200`: Account status changed. (`UserProfileResponse`)
  - `400`: VALIDATION_FAILED or IDENTITY_INVALID_STATE_TRANSITION. (`ErrorResponse`)
  - `401`: UNAUTHORIZED. (`ErrorResponse`)
  - `403`: FORBIDDEN; needs ROLE_ADMIN and IDENTITY_USER_STATUS. (`ErrorResponse`)
  - `404`: IDENTITY_USER_NOT_FOUND. (`ErrorResponse`)
  - `409`: IDENTITY_INVALID_STATE_TRANSITION or IDENTITY_ADMIN_LOCKOUT_PREVENTED. (`ErrorResponse`)
  - Example success body for `200`:
    ```json
    {
      "userId": "<uuid>",
      "fullName": "<fullName>",
      "email": "<email>",
      "phone": "<phone>",
      "accountStatus": "PENDING_VERIFICATION",
      "isInternalStaff": false,
      "roles": [
        "<roles>"
      ],
      "permissions": [
        {
          "code": "<code>",
          "locationScope": "<uuid>"
        }
      ],
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/users/{userId}/status` or `/api/v1/admin/users/{userId}` to confirm the change.

#### Admin user, role, and permission management (detailed guide)

This section explains the five Identity/Admin endpoints that manage staff users, user permissions, role permissions, and account status. It is based on the actual controller, DTO, service, security, and database implementation. No code was changed.

##### Quick reference

| Endpoint | Method | Path | Required permission |
|---|---|---|---|
| Create staff user | POST | `/api/v1/admin/staff-users` | `IDENTITY_STAFF_CREATE` |
| Update user permissions | PUT | `/api/v1/admin/users/{userId}/permissions` | `IDENTITY_PERM_MANAGE` |
| Get role permissions | GET | `/api/v1/admin/roles/{roleCode}/permissions` | `IDENTITY_ROLE_PERM_READ` |
| Replace role permissions | PUT | `/api/v1/admin/roles/{roleCode}/permissions` | `IDENTITY_ROLE_PERM_MANAGE` |
| Update user status | POST | `/api/v1/admin/users/{userId}/status` | `IDENTITY_USER_STATUS` |

All five also require the ADMIN public role at the gateway (`/api/v1/admin/**` requires `ROLE_ADMIN`). Method-level checks use the permission code.

---

##### 1) `POST /api/v1/admin/staff-users`

- Business purpose: Create an internal staff account (for example a support agent or warehouse operator) and optionally grant direct permission codes.
- Real-world scenario: An administrator onboards a new staff member and gives them only the permissions they need.
- Method and URL: `POST /api/v1/admin/staff-users`
- Path parameters: none.
- Request body (`CreateStaffUserRequest`):
  - `fullName` (string, required): 2 to 150 characters.
  - `email` (string, required): valid email.
  - `phone` (string, optional): E.164 format, e.g. `+919876543210`.
  - `temporaryPassword` (string, required): 8 to 128 characters.
  - `permissions` (array, optional): list of `{ permissionCode, locationScope }`.
- Example request body:
  ```json
  {
    "fullName": "Support Agent One",
    "email": "support1@example.com",
    "phone": "+919876543210",
    "temporaryPassword": "TempPass123!",
    "permissions": [
      { "permissionCode": "SUPPORT_READ", "locationScope": null },
      { "permissionCode": "SUPPORT_ESCALATE", "locationScope": null }
    ]
  }
  ```
- Success response: `201 Created` with `UserProfileResponse`.
  ```json
  {
    "userId": "<uuid>",
    "fullName": "Support Agent One",
    "email": "support1@example.com",
    "phone": "+919876543210",
    "accountStatus": "ACTIVE",
    "isInternalStaff": true,
    "roles": [],
    "permissions": [
      { "code": "SUPPORT_READ", "locationScope": null },
      { "code": "SUPPORT_ESCALATE", "locationScope": null }
    ],
    "createdAt": "<date-time>"
  }
  ```
- Status codes: `201` created; `400` validation or `ROLE_NOT_FOUND`/`PERMISSION_NOT_FOUND`; `401` unauthorized; `403` forbidden; `409` duplicate email or phone.
- Authorization: gateway `ROLE_ADMIN`; identity `IDENTITY_STAFF_CREATE`.
- Access: not SUPER_ADMIN-only. Any admin with the code can call it. In the default database, only the bootstrap admin (via the SUPER_ADMIN group) has it.
- Prerequisites: permission codes must exist (seeded by Flyway). The created user has no public role; permissions are direct grants only.
- Swagger steps: open Identity Swagger, click Authorize and paste the admin Bearer token, expand `POST /api/v1/admin/staff-users`, click Try it out, paste the JSON, click Execute.

##### 2) `PUT /api/v1/admin/users/{userId}/permissions`

- Business purpose: Replace all roles and direct permissions of a user. Used to change what a user can do.
- Real-world scenario: An administrator promotes a staff user or removes their access.
- Method and URL: `PUT /api/v1/admin/users/{userId}/permissions`
- Path parameter: `userId` (uuid) of the target user.
- Request body (`UpdateUserPermissionsRequest`):
  - `roles` (array of `PublicRole`, required, non-empty): `ADMIN` or `BUYER`.
  - `permissions` (array, optional): list of `{ permissionCode, locationScope }`.
- Example request body:
  ```json
  {
    "roles": ["BUYER"],
    "permissions": [
      { "permissionCode": "SUPPORT_ESCALATE", "locationScope": null }
    ]
  }
  ```
- Success response: `200 OK` with `UserProfileResponse`.
- Status codes: `200`; `400` validation or `ROLE_NOT_FOUND`/`PERMISSION_NOT_FOUND`; `401`; `403`; `404` `IDENTITY_USER_NOT_FOUND`; `409` `IDENTITY_ADMIN_LOCKOUT_PREVENTED`.
- Authorization: gateway `ROLE_ADMIN`; identity `IDENTITY_PERM_MANAGE`.
- Behavior: deletes all existing user roles and direct permissions, then inserts the new ones. Bumps the target user's token version, revokes refresh sessions, and invalidates the effective-permission cache.
- Access: not SUPER_ADMIN-only by code. Any admin with `IDENTITY_PERM_MANAGE` can change any user, including other administrators.
- Security note: the implementation does not check that the granted codes are a subset of the caller's permissions, and does not block self-modification.

##### 3) `GET /api/v1/admin/roles/{roleCode}/permissions`

- Business purpose: Read the direct permission mappings of a public role (`ADMIN` or `BUYER`).
- Real-world scenario: An administrator checks which permissions are attached directly to a role before editing them.
- Method and URL: `GET /api/v1/admin/roles/{roleCode}/permissions`
- Path parameter: `roleCode` (enum): `ADMIN` or `BUYER`.
- Request body: none.
- Success response: `200 OK` with `RolePermissionsResponse`.
  ```json
  {
    "role": "ADMIN",
    "permissions": ["CATALOG_PUBLISH"]
  }
  ```
- Status codes: `200`; `400` unknown role code; `401`; `403`; `404` `IDENTITY_ROLE_NOT_FOUND`.
- Authorization: gateway `ROLE_ADMIN`; identity `IDENTITY_ROLE_PERM_READ`.
- Important: this endpoint returns only direct `role_permissions` rows. It does not include permission-group grants or direct user overrides. That is why it can return one code while the admin JWT contains 42 codes.

##### 4) `PUT /api/v1/admin/roles/{roleCode}/permissions`

- Business purpose: Replace all direct permission mappings of a public role.
- Real-world scenario: An administrator changes the default permission set for every user who has that role.
- Method and URL: `PUT /api/v1/admin/roles/{roleCode}/permissions`
- Path parameter: `roleCode` (enum): `ADMIN` or `BUYER`.
- Request body (`UpdateRolePermissionsRequest`):
  - `permissions` (array of strings, required, non-null): permission codes.
- Example request body:
  ```json
  {
    "permissions": ["CATALOG_PUBLISH", "SUPPORT_ESCALATE"]
  }
  ```
- Success response: `200 OK` with `RolePermissionsResponse`.
- Status codes: `200`; `400` validation or `PERMISSION_NOT_FOUND`; `401`; `403`; `404` `IDENTITY_ROLE_NOT_FOUND`; `409` `IDENTITY_ADMIN_LOCKOUT_PREVENTED`.
- Authorization: gateway `ROLE_ADMIN`; identity `IDENTITY_ROLE_PERM_MANAGE`.
- Behavior: deletes all role-permission rows for the role, inserts the new list, then bumps the token version of every user with that role, revokes their refresh sessions, and invalidates their effective-permission cache.
- Access: not SUPER_ADMIN-only by code. Subject to the admin lockout guard, which prevents removing the last active administrator's ability to manage role permissions.

##### 5) `POST /api/v1/admin/users/{userId}/status`

- Business purpose: Activate, suspend, or deactivate a user account.
- Real-world scenario: An administrator suspends a user after a policy violation or deactivates a departing employee.
- Method and URL: `POST /api/v1/admin/users/{userId}/status`
- Path parameter: `userId` (uuid) of the target user.
- Request body (`UpdateUserStatusRequest`):
  - `targetStatus` (enum, required): `PENDING_VERIFICATION`, `ACTIVE`, `SUSPENDED`, `DEACTIVATED`.
  - `reason` (string, required): 1 to 500 characters; used for audit.
- Example request body:
  ```json
  {
    "targetStatus": "SUSPENDED",
    "reason": "Policy violation during review."
  }
  ```
- Success response: `200 OK` with `UserProfileResponse`.
- Status codes: `200`; `400` validation or `IDENTITY_INVALID_STATE_TRANSITION`; `401`; `403`; `404` `IDENTITY_USER_NOT_FOUND`; `409` invalid transition or `IDENTITY_ADMIN_LOCKOUT_PREVENTED`.
- Authorization: gateway `ROLE_ADMIN`; identity `IDENTITY_USER_STATUS`.
- Rules enforced by code:
  - A `DEACTIVATED` account cannot be reactivated.
  - An account cannot be moved back to `PENDING_VERIFICATION`.
  - Suspending or deactivating increments the token version and revokes refresh sessions.
- Access: not SUPER_ADMIN-only by code. Suspending or deactivating an administrator is subject to the lockout guard.

---

#### ADMIN vs SUPER_ADMIN authorization

- There is no `SUPER_ADMIN` public role. `PublicRole` contains only `ADMIN` and `BUYER`.
- `SUPER_ADMIN` is a permission group (`permission_groups.code = 'SUPER_ADMIN'`) created during bootstrap and granted all 42 permission codes through `group_permissions`.
- The backend decides whether a user is a super admin using `PermissionGroupService.isSuperAdmin(userId)`, which checks `user_permission_groups` for the `SUPER_ADMIN` group.
- SUPER_ADMIN does not bypass permission checks. It receives permissions through the group, and those codes are placed in the JWT `permissions` claim at login or refresh.
- Bootstrap (`--bootstrap-admin`, an operator command) creates the first user with the `ADMIN` role and assigns the `SUPER_ADMIN` group. It refuses to run if an admin already exists.
- Can a normal ADMIN create another ADMIN? No. `createStaffUser` creates internal staff only (`isInternalStaff = true`) and does not assign a public role.
- Can an ADMIN create a SUPER_ADMIN? No. There is no HTTP endpoint that assigns permission groups. Only bootstrap does that.
- Can an ADMIN modify another administrator's permissions? Yes, if they hold `IDENTITY_PERM_MANAGE`, using `PUT /api/v1/admin/users/{userId}/permissions`. The lockout guard prevents removing the last active administrator's management permission. Group grants remain unless the group is removed, which has no public API.
- Can an ADMIN change another user's status? Yes, if they hold `IDENTITY_USER_STATUS`, including for administrators, subject to the lockout guard for suspension or deactivation.
- Can an ADMIN assign permissions to roles? Yes, if they hold `IDENTITY_ROLE_PERM_MANAGE`, subject to the lockout guard.
- Which operations are restricted to SUPER_ADMIN? None of the five are explicitly restricted. Access is code-based. A plain ADMIN without the SUPER_ADMIN group only has the permissions directly on the ADMIN role (currently `CATALOG_PUBLISH`), so they cannot call endpoints requiring other codes unless those codes are granted directly.
- Can SUPER_ADMIN modify its own permissions or status? Yes, through the same endpoints. The lockout guard may block the change if it would leave no active administrator able to manage permissions.
- What happens if an ADMIN lacks the required code? The gateway returns `403 FORBIDDEN` if the user is not an ADMIN role; the identity service returns `403 FORBIDDEN` if the specific permission code is missing.

---

#### How permissions are evaluated

Permission sources:

1. `role_permissions` table: direct role-to-permission mappings. In the current live database, the ADMIN role has `CATALOG_PUBLISH` and the BUYER role has `SUPPORT_ESCALATE`.
2. Permission groups and their mappings (`permission_groups`, `group_permissions`). The `SUPER_ADMIN` group contains all 42 permission codes.
3. User-to-group assignments (`user_permission_groups`). The bootstrap admin is assigned the `SUPER_ADMIN` group.
4. User-level overrides (`user_permissions`): direct grants with an optional `locationScope`. These are additive (allow). No deny rule was found in the reviewed code.
5. JWT claims: `roles` and `permissions` are written at login or refresh from `PermissionGroupService.effectivePermissions(userId)`.
6. Spring Security: the gateway requires `ROLE_ADMIN` for `/api/v1/admin/**`; the identity service requires one of the listed permission codes for the same path; each controller method requires its specific code via `@PreAuthorize`.

Effective permission calculation (`PermissionGroupServiceImpl.effectivePermissions`):

- Start with an empty set.
- Add permissions from `role_permissions` for each role assigned to the user.
- Add permissions from `group_permissions` for each group assigned to the user.
- Add permissions from `user_permissions` direct grants.
- Deduplicate and cache the result in Redis for 5 minutes.

Example:

- The admin user has the ADMIN role (direct: `CATALOG_PUBLISH`) and the `SUPER_ADMIN` group (42 codes). Effective set = 42 unique codes. The JWT contains 42 codes.
- `GET /api/v1/admin/roles/ADMIN/permissions` returns only direct role mappings: `["CATALOG_PUBLISH"]`. It does not include group grants.
- A buyer has the BUYER role (direct: `SUPPORT_ESCALATE`) and no groups. Effective set = 1 code.

Timing:

- Permission changes do not update an already issued JWT. The JWT claims are fixed at issuance.
- The code bumps `token_version`, revokes refresh sessions, publishes the new version to Redis, and invalidates the effective-permission cache.
- The gateway and identity service reject tokens whose `tokenVersion` does not match the database (via Redis or direct DB check). A new login or refresh is required to obtain a token with the updated permissions.
- Existing JWTs cannot retain old permissions after a successful change because the token version check fails.

---

#### Practical workflow

1. Create a staff user:
   - `POST /api/v1/admin/staff-users` with name, email, password, and optional permission list.
   - Response contains the new `userId` and granted permissions.
2. Adjust the user's access:
   - `PUT /api/v1/admin/users/{userId}/permissions` with the full desired `roles` and `permissions`.
   - This replaces, not merges, the previous values.
3. Inspect a role's direct permissions:
   - `GET /api/v1/admin/roles/ADMIN/permissions` (or `BUYER`).
4. Change a role's defaults:
   - `PUT /api/v1/admin/roles/{roleCode}/permissions` with the complete list of codes.
   - All users with that role receive a token version bump.
5. Change account status:
   - `POST /api/v1/admin/users/{userId}/status` with `targetStatus` and `reason`.

Verify after each write by reading the same resource or the user profile. For role changes, affected users must sign in again.

---

#### Permission and access matrix

| Operation | ADMIN (gateway role) | SUPER_ADMIN (permission group) | Required permission | Notes |
|---|---|---|---|---|
| Create staff user | Yes, if code present | Yes | `IDENTITY_STAFF_CREATE` | Creates internal staff only. |
| Update user permissions | Yes, if code present | Yes | `IDENTITY_PERM_MANAGE` | Replaces roles and direct permissions. |
| Get role permissions | Yes, if code present | Yes | `IDENTITY_ROLE_PERM_READ` | Direct role mappings only. |
| Replace role permissions | Yes, if code present | Yes | `IDENTITY_ROLE_PERM_MANAGE` | Affects all users with the role. |
| Update user status | Yes, if code present | Yes | `IDENTITY_USER_STATUS` | Suspension/deactivation revokes sessions. |

Access is controlled by permission codes, not by a `SUPER_ADMIN` role check. The gateway only checks the `ADMIN` role. The SUPER_ADMIN group simply grants all codes.

---

#### Security considerations

- Self-privilege: an administrator with `IDENTITY_PERM_MANAGE` can call `PUT /api/v1/admin/users/{userId}/permissions` with their own `userId` and grant themselves any valid permission code. No self-check exists.
- Beyond own authority: the endpoint does not verify that requested codes are a subset of the caller's permissions.
- SUPER_ADMIN assignment: no public API assigns permission groups, so an administrator cannot grant the `SUPER_ADMIN` group through these endpoints. They can, however, grant all permission codes directly, which grants the same code-level access but not `isSuperAdmin` status.
- Self-deactivation: `POST /api/v1/admin/users/{userId}/status` allows suspending or deactivating the caller's own account if the lockout guard passes (that is, another active administrator retains management permission).
- Last active super admin: `removeGroupFromUser` blocks removing the last member of the `SUPER_ADMIN` group. The lockout guard blocks permission or status changes that would leave no active administrator with `IDENTITY_ROLE_PERM_MANAGE`.
- Auditing: `STAFF_USER_CREATED`, `USER_PERMISSIONS_UPDATED` (or rejected), `USER_STATUS_CHANGED`, and `ROLE_PERMISSIONS_UPDATED` (or rejected) are recorded in `identity_audit_log`. Reads are not audited.
- Token invalidation: permission and status changes bump `token_version`, revoke refresh sessions, and publish to Redis. Old tokens are rejected by the gateway and identity service. A new login or refresh is needed to use the new permissions.
- Operational note: the gateway's stale-token check uses Redis. If Redis is unavailable, that check is skipped, and stale tokens may remain usable until natural expiry.
- Unconfirmed: whether peer services beyond the gateway re-check token version; the reviewed code shows this check in the identity service and the gateway only.

---

#### 03 - Admin Customer

##### GET `/api/v1/admin/customers`

- Purpose: List customers
- Example: An admin views customers.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `query` (string, optional)
  - `status` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK (`CustomerPage`)
- Verify: After the write, call GET `/api/v1/admin/customers` to confirm the change.

#### 04 - Admin Outbox

##### GET `/api/v1/admin/outbox-events/failed`

- Purpose: List failed events
- Example: An admin views failed.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `eventType` (string, optional)
  - `topic` (string, optional)
  - `aggregateId` (string, optional)
  - `failedFrom` (string, optional)
  - `failedTo` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
  - `sort` (string, optional): Sort as 'field' or 'field,asc|desc'. Allowed fields: id, aggregateId, eventType, topic, status, retryCount, nextRetryAt, lastError, failedAt, createdAt, publishedAt.
- Responses:
  - `200`: OK (`PageOutboxEventSummaryResponse`)
- Verify: After the write, call GET `/api/v1/admin/outbox-events/failed` to confirm the change.

##### GET `/api/v1/admin/outbox-events/{eventId}`

- Purpose: Get outbox event
- Example: An admin views an outbox event.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `eventId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`OutboxEventDetailResponse`)
  - Example success body for `200`:
    ```json
    {
      "eventId": "<uuid>",
      "aggregateId": "<aggregateId>",
      "eventType": "<eventType>",
      "topic": "<topic>",
      "payload": "<payload>",
      "status": "<status>",
      "retryCount": 0,
      "createdAt": "<date-time>",
      "failedAt": "<date-time>",
      "publishedAt": "<date-time>",
      "nextRetryAt": "<date-time>",
      "lastError": "<lastError>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/outbox-events/{eventId}` or `/api/v1/admin/outbox-events` to confirm the change.

##### POST `/api/v1/admin/outbox-events/{eventId}/replay`

- Purpose: Replay outbox event
- Example: An admin replays a failed outbox event.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `eventId` (string, required): ID from a previous response.
- Request body: `application/json` (`OutboxReplayRequest`)
  - Fields:
    - `reason` (string, no)
  - Sample request body:
    ```json
    {
      "reason": "<reason>"
    }
    ```
- Responses:
  - `200`: OK (`OutboxReplayResponse`)
  - Example success body for `200`:
    ```json
    {
      "eventId": "<uuid>",
      "previousStatus": "<previousStatus>",
      "newStatus": "<newStatus>",
      "outcome": "<outcome>",
      "replayedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/outbox-events/{eventId}/replay` or `/api/v1/admin/outbox-events/{eventId}` to confirm the change.

#### 05 - Auth

##### POST `/api/v1/auth/login`

- Purpose: Login
- Example: A buyer signs in to an account.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`LoginRequest`)
  - Fields:
    - `identifier` (string, yes) minLength=1
    - `password` (string, yes) minLength=1
    - `deviceInfo` (string, no)
  - Sample request body:
    ```json
    {
      "identifier": "<identifier>",
      "password": "<password>",
      "deviceInfo": "<deviceInfo>"
    }
    ```
- Responses:
  - `200`: Credentials accepted; tokens issued. (`AuthTokenResponse`)
  - `400`: VALIDATION_FAILED. (`ErrorResponse`)
  - `401`: AUTH_INVALID_CREDENTIALS. (`ErrorResponse`)
  - `403`: AUTH_ACCOUNT_SUSPENDED, AUTH_ACCOUNT_DEACTIVATED or AUTH_ACCOUNT_PENDING_VERIFICATION. (`ErrorResponse`)
  - `429`: RATE_LIMIT_EXCEEDED; see the Retry-After header. (`ErrorResponse`)
  - Example success body for `200`:
    ```json
    {
      "accessToken": "<accessToken>",
      "refreshToken": "<refreshToken>",
      "tokenType": "<tokenType>",
      "expiresInSeconds": 0,
      "user": {
        "userId": "<uuid>",
        "roles": [
          "<roles>"
        ],
        "isInternalStaff": false
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/auth/login` to confirm the change.

##### POST `/api/v1/auth/logout`

- Purpose: Logout
- Example: A buyer signs out of the current session.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`LogoutRequest`)
  - Fields:
    - `refreshToken` (string, no)
    - `revokeAllSessions` (boolean, no)
  - Sample request body:
    ```json
    {
      "refreshToken": "<refreshToken>",
      "revokeAllSessions": false
    }
    ```
- Responses:
  - `204`: Session revoked (one session or all sessions).
  - `401`: UNAUTHORIZED; a valid access token is required. (`ErrorResponse`)
- Verify: After the write, call GET `/api/v1/auth/logout` to confirm the change.

##### POST `/api/v1/auth/otp/request`

- Purpose: Request otp
- Example: A buyer requests a one-time password.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`OtpRequest`)
  - Fields:
    - `target` (string, yes) minLength=1
    - `channel` (string, yes) enum: EMAIL, SMS
    - `purpose` (string, yes) enum: REGISTRATION, LOGIN, PASSWORD_RESET
  - Sample request body:
    ```json
    {
      "target": "<target>",
      "channel": "EMAIL",
      "purpose": "REGISTRATION"
    }
    ```
- Responses:
  - `200`: OTP challenge created; delivery is best effort. (`OtpRequestResponse`)
  - `400`: VALIDATION_FAILED. (`ErrorResponse`)
  - `429`: RATE_LIMIT_EXCEEDED; see the Retry-After header. (`ErrorResponse`)
  - Example success body for `200`:
    ```json
    {
      "target": "<target>",
      "expiresAt": "<date-time>",
      "message": "<message>",
      "devCode": "<devCode>"
    }
    ```
- Verify: After the write, call GET `/api/v1/auth/otp/request` to confirm the change.

##### POST `/api/v1/auth/otp/verify`

- Purpose: Verify otp
- Example: A buyer verifies a one-time password.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`OtpVerifyRequest`)
  - Fields:
    - `target` (string, yes) minLength=1
    - `purpose` (string, yes) enum: REGISTRATION, LOGIN, PASSWORD_RESET
    - `otpCode` (string, yes) minLength=1; pattern=^\d{6}$
    - `deviceInfo` (string, no)
  - Sample request body:
    ```json
    {
      "target": "<target>",
      "purpose": "REGISTRATION",
      "otpCode": "<string matching pattern>",
      "deviceInfo": "<deviceInfo>"
    }
    ```
- Responses:
  - `200`: OTP accepted; tokens issued and the account is activated. (`AuthTokenResponse`)
  - `400`: AUTH_OTP_INVALID_OR_EXPIRED or VALIDATION_FAILED. (`ErrorResponse`)
  - `403`: AUTH_ACCOUNT_SUSPENDED or AUTH_ACCOUNT_DEACTIVATED. (`ErrorResponse`)
  - `429`: RATE_LIMIT_EXCEEDED; see the Retry-After header. (`ErrorResponse`)
  - Example success body for `200`:
    ```json
    {
      "accessToken": "<accessToken>",
      "refreshToken": "<refreshToken>",
      "tokenType": "<tokenType>",
      "expiresInSeconds": 0,
      "user": {
        "userId": "<uuid>",
        "roles": [
          "<roles>"
        ],
        "isInternalStaff": false
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/auth/otp/verify` to confirm the change.

##### POST `/api/v1/auth/register`

- Purpose: Register
- Example: A buyer creates a new account.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`RegisterRequest`)
  - Fields:
    - `fullName` (string, yes) minLength=2; maxLength=150
    - `email` (string, no) format=email; minLength=0; maxLength=255
    - `phone` (string, no) pattern=^\+[1-9]\d{7,14}$
    - `password` (string, yes) minLength=8; maxLength=128
    - `requestedRole` (string, yes) enum: ADMIN, BUYER
  - Sample request body:
    ```json
    {
      "fullName": "<fullName>",
      "email": "buyer@example.com",
      "phone": "<string matching pattern>",
      "password": "<password>",
      "requestedRole": "ADMIN"
    }
    ```
- Responses:
  - `201`: Account created in PENDING_VERIFICATION. (`RegisterResponse`)
  - `400`: VALIDATION_FAILED. (`ErrorResponse`)
  - `403`: IDENTITY_INVALID_ROLE_REQUEST (ADMIN cannot self-register). (`ErrorResponse`)
  - `409`: IDENTITY_DUPLICATE_EMAIL_OR_PHONE. (`ErrorResponse`)
  - Example success body for `201`:
    ```json
    {
      "userId": "<uuid>",
      "accountStatus": "PENDING_VERIFICATION",
      "roles": [
        "<roles>"
      ],
      "message": "<message>"
    }
    ```
- Verify: After the write, call GET `/api/v1/auth/register` to confirm the change.

##### POST `/api/v1/auth/token/refresh`

- Purpose: Refresh
- Example: A buyer refreshes an access token.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`RefreshTokenRequest`)
  - Fields:
    - `refreshToken` (string, yes) minLength=1
    - `deviceInfo` (string, no)
  - Sample request body:
    ```json
    {
      "refreshToken": "<refreshToken>",
      "deviceInfo": "<deviceInfo>"
    }
    ```
- Responses:
  - `200`: Refresh token rotated; new tokens issued. (`AuthTokenResponse`)
  - `400`: VALIDATION_FAILED. (`ErrorResponse`)
  - `401`: AUTH_INVALID_REFRESH_TOKEN or AUTH_REFRESH_TOKEN_REUSE_DETECTED. (`ErrorResponse`)
  - Example success body for `200`:
    ```json
    {
      "accessToken": "<accessToken>",
      "refreshToken": "<refreshToken>",
      "tokenType": "<tokenType>",
      "expiresInSeconds": 0,
      "user": {
        "userId": "<uuid>",
        "roles": [
          "<roles>"
        ],
        "isInternalStaff": false
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/auth/token/refresh` to confirm the change.

#### 06 - Internal Identity

##### GET `/internal/v1/identity/stats`

- Purpose: stats
- Example: An internal service views statistics.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/identity/stats` to confirm the change.

#### 07 - Jwks

##### GET `/api/v1/auth/.well-known/jwks.json`

- Purpose: Get jwk set
- Example: A buyer views jwks.json.
- Auth: Public (no token needed at gateway).
- Read-only.
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/auth/.well-known/jwks.json` to confirm the change.

#### 08 - User

##### GET `/api/v1/users/me`

- Purpose: Get current user
- Example: A buyer views me.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: Profile of the authenticated caller. (`UserProfileResponse`)
  - `401`: UNAUTHORIZED. (`ErrorResponse`)
  - `404`: IDENTITY_USER_NOT_FOUND. (`ErrorResponse`)
  - Example success body for `200`:
    ```json
    {
      "userId": "<uuid>",
      "fullName": "<fullName>",
      "email": "<email>",
      "phone": "<phone>",
      "accountStatus": "PENDING_VERIFICATION",
      "isInternalStaff": false,
      "roles": [
        "<roles>"
      ],
      "permissions": [
        {
          "code": "<code>",
          "locationScope": "<uuid>"
        }
      ],
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/users/me` to confirm the change.

##### PUT `/api/v1/users/me`

- Purpose: Update current user
- Example: A buyer updates me.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Request body: `application/json` (`UpdateProfileRequest`)
  - Fields:
    - `fullName` (string, yes) minLength=2; maxLength=150
    - `phone` (string, no) pattern=^\+[1-9]\d{7,14}$
  - Sample request body:
    ```json
    {
      "fullName": "<fullName>",
      "phone": "<string matching pattern>"
    }
    ```
- Responses:
  - `200`: OK (`UserProfileResponse`)
  - Example success body for `200`:
    ```json
    {
      "userId": "<uuid>",
      "fullName": "<fullName>",
      "email": "<email>",
      "phone": "<phone>",
      "accountStatus": "PENDING_VERIFICATION",
      "isInternalStaff": false,
      "roles": [
        "<roles>"
      ],
      "permissions": [
        {
          "code": "<code>",
          "locationScope": "<uuid>"
        }
      ],
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/users/me` to confirm the change.

### Catalog & Search Service (port 8083)

Base URL through the gateway: `http://localhost:8080`.
Direct service URL: `http://localhost:8083` (use this for `/internal/**` and webhooks).
Swagger UI: `http://localhost:8083/swagger-ui.html` or gateway group `catalog`.

#### 01 - Admin Product

##### GET `/api/v1/admin/products`

- Purpose: List products
- Example: An admin views products.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `query` (string, optional)
  - `category` (string, optional)
  - `brand` (string, optional)
  - `productType` (string, optional)
  - `status` (string, optional)
  - `sort` (string, optional); default: newest
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK (`PageResponseProductResponse`)
- Verify: After the write, call GET `/api/v1/admin/products` to confirm the change.

##### POST `/api/v1/admin/products`

- Purpose: Create
- Example: An admin creates a product.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`ProductRequest`)
  - Fields:
    - `sku` (string, yes) minLength=0; maxLength=64
    - `name` (string, yes) minLength=0; maxLength=200
    - `brand` (string, yes) minLength=0; maxLength=100
    - `category` (string, yes) minLength=0; maxLength=100
    - `description` (string, yes) minLength=1
    - `productType` (string, yes) minLength=1
    - `price` (number, yes) minimum=0.0
    - `currency` (string, no) minLength=0; maxLength=3
    - `imageUrl` (string, no)
    - `specs` (string, no)
    - `status` (string, no)
    - `featured` (boolean, no)
  - Sample request body:
    ```json
    {
      "sku": "<sku>",
      "name": "<name>",
      "brand": "<brand>",
      "category": "<category>",
      "description": "<description>",
      "productType": "<productType>",
      "price": 0.0,
      "currency": "<currency>",
      "imageUrl": "<imageUrl>",
      "specs": "<specs>",
      "status": "<status>",
      "featured": false
    }
    ```
- Responses:
  - `200`: OK (`ProductResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sku": "<sku>",
      "name": "<name>",
      "brand": "<brand>",
      "category": "<category>",
      "description": "<description>",
      "productType": "<productType>",
      "price": 0.0,
      "currency": "<currency>",
      "imageUrl": "<imageUrl>",
      "specs": "<specs>",
      "status": "<status>",
      "featured": false,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/products` to confirm the change.

##### GET `/api/v1/admin/products/stats`

- Purpose: Create
- Example: An admin views statistics.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/products/stats` to confirm the change.

##### PUT `/api/v1/admin/products/{id}`

- Purpose: Update
- Example: An admin updates a product.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`ProductRequest`)
  - Fields:
    - `sku` (string, yes) minLength=0; maxLength=64
    - `name` (string, yes) minLength=0; maxLength=200
    - `brand` (string, yes) minLength=0; maxLength=100
    - `category` (string, yes) minLength=0; maxLength=100
    - `description` (string, yes) minLength=1
    - `productType` (string, yes) minLength=1
    - `price` (number, yes) minimum=0.0
    - `currency` (string, no) minLength=0; maxLength=3
    - `imageUrl` (string, no)
    - `specs` (string, no)
    - `status` (string, no)
    - `featured` (boolean, no)
  - Sample request body:
    ```json
    {
      "sku": "<sku>",
      "name": "<name>",
      "brand": "<brand>",
      "category": "<category>",
      "description": "<description>",
      "productType": "<productType>",
      "price": 0.0,
      "currency": "<currency>",
      "imageUrl": "<imageUrl>",
      "specs": "<specs>",
      "status": "<status>",
      "featured": false
    }
    ```
- Responses:
  - `200`: OK (`ProductResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sku": "<sku>",
      "name": "<name>",
      "brand": "<brand>",
      "category": "<category>",
      "description": "<description>",
      "productType": "<productType>",
      "price": 0.0,
      "currency": "<currency>",
      "imageUrl": "<imageUrl>",
      "specs": "<specs>",
      "status": "<status>",
      "featured": false,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/products/{id}` or `/api/v1/admin/products` to confirm the change.

#### 02 - Catalog

##### GET `/api/v1/brands`

- Purpose: Brands
- Example: A buyer views brands.
- Auth: Public (no token needed at gateway).
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "name": "<name>",
        "productCount": 0
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/brands` to confirm the change.

##### GET `/api/v1/categories`

- Purpose: Categories
- Example: A buyer views categories.
- Auth: Public (no token needed at gateway).
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "name": "<name>",
        "productCount": 0
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/categories` to confirm the change.

##### GET `/api/v1/products`

- Purpose: List products
- Example: A buyer views products.
- Auth: Public (no token needed at gateway).
- Read-only.
- Query parameters:
  - `query` (string, optional)
  - `category` (string, optional)
  - `brand` (string, optional)
  - `productType` (string, optional)
  - `sort` (string, optional); default: featured
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 12
- Responses:
  - `200`: OK (`PageResponseProductResponse`)
- Verify: After the write, call GET `/api/v1/products` to confirm the change.

##### GET `/api/v1/products/{id}`

- Purpose: Get product
- Example: A buyer views products.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ProductResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sku": "<sku>",
      "name": "<name>",
      "brand": "<brand>",
      "category": "<category>",
      "description": "<description>",
      "productType": "<productType>",
      "price": 0.0,
      "currency": "<currency>",
      "imageUrl": "<imageUrl>",
      "specs": "<specs>",
      "status": "<status>",
      "featured": false,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/products/{id}` or `/api/v1/products` to confirm the change.

#### 03 - Catalog Ext

##### GET `/api/v1/admin/attributes`

- Purpose: List attributes
- Example: An admin views an attribute.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "name": "<name>",
        "slug": "<slug>",
        "dataType": "<dataType>",
        "unit": "<unit>",
        "filterable": false,
        "displayOrder": 0,
        "active": false
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/attributes` to confirm the change.

##### POST `/api/v1/admin/attributes`

- Purpose: Create attribute
- Example: An admin creates or submits an attribute.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`AttributeRequest`)
  - Fields:
    - `name` (string, no)
    - `slug` (string, no)
    - `dataType` (string, no)
    - `unit` (string, no)
    - `filterable` (boolean, no)
    - `displayOrder` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "name": "<name>",
      "slug": "<slug>",
      "dataType": "<dataType>",
      "unit": "<unit>",
      "filterable": false,
      "displayOrder": 0
    }
    ```
- Responses:
  - `200`: OK (`AttributeResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "name": "<name>",
      "slug": "<slug>",
      "dataType": "<dataType>",
      "unit": "<unit>",
      "filterable": false,
      "displayOrder": 0,
      "active": false
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/attributes` to confirm the change.

##### PUT `/api/v1/admin/products/variants/{variantId}`

- Purpose: Update variant
- Example: An admin updates a product.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `variantId` (string, required): ID from a previous response.
- Request body: `application/json` (`VariantRequest`)
  - Fields:
    - `sku` (string, no)
    - `name` (string, no)
    - `priceOverride` (number, no)
    - `attributes` (object, no)
    - `imageUrl` (string, no)
    - `status` (string, no)
  - Sample request body:
    ```json
    {
      "sku": "<sku>",
      "name": "<name>",
      "priceOverride": 0.0,
      "attributes": {},
      "imageUrl": "<imageUrl>",
      "status": "<status>"
    }
    ```
- Responses:
  - `200`: OK (`VariantResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "productId": "<uuid>",
      "sku": "<sku>",
      "name": "<name>",
      "priceOverride": 0.0,
      "attributes": {},
      "imageUrl": "<imageUrl>",
      "status": "<status>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/products/variants/{variantId}` or `/api/v1/admin/products/variants` to confirm the change.

##### GET `/api/v1/admin/products/{id}/attributes`

- Purpose: Create variant
- Example: An admin views products.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/products/{id}/attributes` or `/api/v1/admin/products/{id}` to confirm the change.

##### PUT `/api/v1/admin/products/{id}/attributes`

- Purpose: setAttributes
- Example: An admin updates a product.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/products/{id}/attributes` or `/api/v1/admin/products/{id}` to confirm the change.

##### GET `/api/v1/admin/products/{id}/media`

- Purpose: Admin media
- Example: An admin views media.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "productId": "<uuid>",
        "variantId": "<uuid>",
        "url": "<url>",
        "mediaType": "<mediaType>",
        "altText": "<altText>",
        "displayOrder": 0,
        "primary": false
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/products/{id}/media` or `/api/v1/admin/products/{id}` to confirm the change.

##### POST `/api/v1/admin/products/{id}/media`

- Purpose: Add media
- Example: An admin manages media.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`ProductMediaRequest`)
  - Fields:
    - `variantId` (string, no) format=uuid
    - `url` (string, no)
    - `mediaType` (string, no)
    - `altText` (string, no)
    - `displayOrder` (integer, no) format=int32
    - `primaryMedia` (boolean, no)
  - Sample request body:
    ```json
    {
      "variantId": "<uuid>",
      "url": "<url>",
      "mediaType": "<mediaType>",
      "altText": "<altText>",
      "displayOrder": 0,
      "primaryMedia": false
    }
    ```
- Responses:
  - `200`: OK (`ProductMediaResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "productId": "<uuid>",
      "variantId": "<uuid>",
      "url": "<url>",
      "mediaType": "<mediaType>",
      "altText": "<altText>",
      "displayOrder": 0,
      "primary": false
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/products/{id}/media` or `/api/v1/admin/products/{id}` to confirm the change.

##### DELETE `/api/v1/admin/products/{id}/media/{mediaId}`

- Purpose: Delete media
- Example: An admin manages media.
- Auth: Bearer JWT (Authorize). Protected.
- Destructive: yes. This deletes data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
  - `mediaId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/products/{id}/media/{mediaId}` or `/api/v1/admin/products/{id}/media` to confirm the change.

##### PATCH `/api/v1/admin/products/{id}/media/{mediaId}/primary`

- Purpose: Set primary media
- Example: An admin manages media.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
  - `mediaId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ProductMediaResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "productId": "<uuid>",
      "variantId": "<uuid>",
      "url": "<url>",
      "mediaType": "<mediaType>",
      "altText": "<altText>",
      "displayOrder": 0,
      "primary": false
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/products/{id}/media/{mediaId}/primary` or `/api/v1/admin/products/{id}/media/{mediaId}` to confirm the change.

##### GET `/api/v1/admin/products/{id}/variants`

- Purpose: Admin variants
- Example: An admin views products.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "productId": "<uuid>",
        "sku": "<sku>",
        "name": "<name>",
        "priceOverride": 0.0,
        "attributes": {},
        "imageUrl": "<imageUrl>",
        "status": "<status>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/products/{id}/variants` or `/api/v1/admin/products/{id}` to confirm the change.

##### POST `/api/v1/admin/products/{id}/variants`

- Purpose: Create variant
- Example: An admin creates a product.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`VariantRequest`)
  - Fields:
    - `sku` (string, no)
    - `name` (string, no)
    - `priceOverride` (number, no)
    - `attributes` (object, no)
    - `imageUrl` (string, no)
    - `status` (string, no)
  - Sample request body:
    ```json
    {
      "sku": "<sku>",
      "name": "<name>",
      "priceOverride": 0.0,
      "attributes": {},
      "imageUrl": "<imageUrl>",
      "status": "<status>"
    }
    ```
- Responses:
  - `200`: OK (`VariantResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "productId": "<uuid>",
      "sku": "<sku>",
      "name": "<name>",
      "priceOverride": 0.0,
      "attributes": {},
      "imageUrl": "<imageUrl>",
      "status": "<status>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/products/{id}/variants` or `/api/v1/admin/products/{id}` to confirm the change.

##### GET `/api/v1/admin/recommendation-rules`

- Purpose: List rules
- Example: An admin views recommendation rules.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "name": "<name>",
        "ruleType": "<ruleType>",
        "priority": 0,
        "active": false,
        "parameters": {},
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/recommendation-rules` to confirm the change.

##### POST `/api/v1/admin/recommendation-rules`

- Purpose: Create rule
- Example: An admin creates or submits recommendation rules.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`RecommendationRuleRequest`)
  - Fields:
    - `name` (string, no)
    - `ruleType` (string, no)
    - `priority` (integer, no) format=int32
    - `parameters` (object, no)
  - Sample request body:
    ```json
    {
      "name": "<name>",
      "ruleType": "<ruleType>",
      "priority": 0,
      "parameters": {}
    }
    ```
- Responses:
  - `200`: OK (`RecommendationRuleResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "name": "<name>",
      "ruleType": "<ruleType>",
      "priority": 0,
      "active": false,
      "parameters": {},
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/recommendation-rules` to confirm the change.

##### PATCH `/api/v1/admin/recommendation-rules/{id}/active`

- Purpose: Set rule active
- Example: An admin updates active.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`RecommendationRuleResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "name": "<name>",
      "ruleType": "<ruleType>",
      "priority": 0,
      "active": false,
      "parameters": {},
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/recommendation-rules/{id}/active` or `/api/v1/admin/recommendation-rules/{id}` to confirm the change.

##### GET `/api/v1/products/{id}/attributes`

- Purpose: Homepage recommendations
- Example: A buyer views products.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/products/{id}/attributes` or `/api/v1/products/{id}` to confirm the change.

##### GET `/api/v1/products/{id}/media`

- Purpose: Public media
- Example: A buyer views media.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "productId": "<uuid>",
        "variantId": "<uuid>",
        "url": "<url>",
        "mediaType": "<mediaType>",
        "altText": "<altText>",
        "displayOrder": 0,
        "primary": false
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/products/{id}/media` or `/api/v1/products/{id}` to confirm the change.

##### GET `/api/v1/products/{id}/variants`

- Purpose: Public variants
- Example: A buyer views products.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "productId": "<uuid>",
        "sku": "<sku>",
        "name": "<name>",
        "priceOverride": 0.0,
        "attributes": {},
        "imageUrl": "<imageUrl>",
        "status": "<status>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/products/{id}/variants` or `/api/v1/products/{id}` to confirm the change.

##### GET `/api/v1/recommendations/cart`

- Purpose: Cart recommendations
- Example: A buyer views cart.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `productIds` (array, optional)
  - `limit` (integer, optional); default: 8
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "sku": "<sku>",
        "name": "<name>",
        "brand": "<brand>",
        "category": "<category>",
        "model": "<model>",
        "description": "<description>",
        "productType": "<productType>",
        "price": 0.0,
        "comparePrice": 0.0,
        "discountPercent": 0.0,
        "currency": "<currency>",
        "imageUrl": "<imageUrl>",
        "featured": false,
        "status": "<status>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/recommendations/cart` to confirm the change.

##### GET `/api/v1/recommendations/homepage`

- Purpose: Homepage recommendations
- Example: A buyer loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `limit` (integer, optional); default: 8
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "sku": "<sku>",
        "name": "<name>",
        "brand": "<brand>",
        "category": "<category>",
        "model": "<model>",
        "description": "<description>",
        "productType": "<productType>",
        "price": 0.0,
        "comparePrice": 0.0,
        "discountPercent": 0.0,
        "currency": "<currency>",
        "imageUrl": "<imageUrl>",
        "featured": false,
        "status": "<status>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/recommendations/homepage` to confirm the change.

##### GET `/api/v1/recommendations/products/{id}`

- Purpose: Product recommendations
- Example: A buyer views products.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Query parameters:
  - `limit` (integer, optional); default: 8
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "sku": "<sku>",
        "name": "<name>",
        "brand": "<brand>",
        "category": "<category>",
        "model": "<model>",
        "description": "<description>",
        "productType": "<productType>",
        "price": 0.0,
        "comparePrice": 0.0,
        "discountPercent": 0.0,
        "currency": "<currency>",
        "imageUrl": "<imageUrl>",
        "featured": false,
        "status": "<status>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/recommendations/products/{id}` or `/api/v1/recommendations/products` to confirm the change.

##### GET `/api/v1/search/products`

- Purpose: Search get
- Example: A buyer searches products by keyword and filters.
- Auth: Public (no token needed at gateway).
- Read-only.
- Query parameters:
  - `query` (string, optional)
  - `category` (string, optional)
  - `brand` (string, optional)
  - `model` (string, optional)
  - `productType` (string, optional)
  - `priceMin` (number, optional)
  - `priceMax` (number, optional)
  - `discountMin` (number, optional)
  - `discountMax` (number, optional)
  - `featured` (boolean, optional)
  - `variantSku` (string, optional)
  - `sort` (string, optional)
  - `page` (integer, optional)
  - `size` (integer, optional)
- Responses:
  - `200`: OK (`PageResponseSearchProductResponse`)
- Verify: After the write, call GET `/api/v1/search/products` to confirm the change.

##### POST `/api/v1/search/products`

- Purpose: Search post
- Example: A buyer searches products by keyword and filters.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`SearchRequest`)
  - Fields:
    - `query` (string, no)
    - `category` (string, no)
    - `brand` (string, no)
    - `model` (string, no)
    - `productType` (string, no)
    - `priceMin` (number, no)
    - `priceMax` (number, no)
    - `discountMin` (number, no)
    - `discountMax` (number, no)
    - `featured` (boolean, no)
    - `variantSku` (string, no)
    - `attributes` (object, no)
    - `sort` (string, no)
    - `page` (integer, no) format=int32
    - `size` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "query": "<query>",
      "category": "<category>",
      "brand": "<brand>",
      "model": "<model>",
      "productType": "<productType>",
      "priceMin": 0.0,
      "priceMax": 0.0,
      "discountMin": 0.0,
      "discountMax": 0.0,
      "featured": false,
      "variantSku": "<variantSku>",
      "attributes": {
        "key": "<key>"
      },
      "sort": "<sort>",
      "page": 0,
      "size": 0
    }
    ```
- Responses:
  - `200`: OK (`PageResponseSearchProductResponse`)
- Verify: After the write, call GET `/api/v1/search/products` to confirm the change.

#### 04 - Internal Catalog

##### GET `/internal/v1/catalog/products/{id}`

- Purpose: Get product
- Example: An internal service views products.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`ProductResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sku": "<sku>",
      "name": "<name>",
      "brand": "<brand>",
      "category": "<category>",
      "description": "<description>",
      "productType": "<productType>",
      "price": 0.0,
      "currency": "<currency>",
      "imageUrl": "<imageUrl>",
      "specs": "<specs>",
      "status": "<status>",
      "featured": false,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/catalog/products/{id}` or `/internal/v1/catalog/products` to confirm the change.

##### GET `/internal/v1/catalog/stats`

- Purpose: stats
- Example: An internal service views statistics.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/catalog/stats` to confirm the change.

#### 05 - Wishlist

##### GET `/api/v1/wishlist`

- Purpose: List
- Example: A buyer views saved items.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "productId": "<uuid>",
        "sku": "<sku>",
        "name": "<name>",
        "brand": "<brand>",
        "category": "<category>",
        "description": "<description>",
        "productType": "<productType>",
        "price": 0.0,
        "currency": "<currency>",
        "imageUrl": "<imageUrl>",
        "specs": "<specs>",
        "status": "<status>",
        "featured": false,
        "savedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/wishlist` to confirm the change.

##### POST `/api/v1/wishlist/items`

- Purpose: Add
- Example: A buyer saves an item for later.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`AddWishlistItemRequest`)
  - Fields:
    - `productId` (string, yes) format=uuid
  - Sample request body:
    ```json
    {
      "productId": "<uuid>"
    }
    ```
- Responses:
  - `200`: OK (`WishlistItemResponse`)
  - Example success body for `200`:
    ```json
    {
      "productId": "<uuid>",
      "sku": "<sku>",
      "name": "<name>",
      "brand": "<brand>",
      "category": "<category>",
      "description": "<description>",
      "productType": "<productType>",
      "price": 0.0,
      "currency": "<currency>",
      "imageUrl": "<imageUrl>",
      "specs": "<specs>",
      "status": "<status>",
      "featured": false,
      "savedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/wishlist/items` to confirm the change.

##### DELETE `/api/v1/wishlist/items/{productId}`

- Purpose: Remove
- Example: A buyer removes a saved item.
- Auth: Bearer JWT (Authorize). Protected.
- Destructive: yes. This deletes data.
- Path parameters:
  - `productId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/wishlist/items/{productId}` or `/api/v1/wishlist/items` to confirm the change.

### Inventory & Refurbishment Service (port 8084)

Base URL through the gateway: `http://localhost:8080`.
Direct service URL: `http://localhost:8084` (use this for `/internal/**` and webhooks).
Swagger UI: `http://localhost:8084/swagger-ui.html` or gateway group `inventory`.

#### 01 - Admin Inventory

##### GET `/api/v1/admin/inventory/devices`

- Purpose: List devices
- Example: An admin views a device.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `sourceType` (string, optional)
  - `conditionGrade` (string, optional)
  - `warehouseId` (string, optional)
  - `catalogProductId` (string, optional)
  - `query` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK (`PageResponseDeviceSummary`)
- Verify: After the write, call GET `/api/v1/admin/inventory/devices` to confirm the change.

##### GET `/api/v1/admin/inventory/devices/{id}`

- Purpose: Get device
- Example: An admin views a device.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`DeviceDetail`)
  - Example success body for `200`:
    ```json
    {
      "device": {
        "id": "<uuid>",
        "unitCode": "<unitCode>",
        "sourceType": "<sourceType>",
        "supplierReceiptId": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "customerCity": "<customerCity>",
        "customerState": "<customerState>",
        "catalogProductId": "<uuid>",
        "sku": "<sku>",
        "deviceCategory": "<deviceCategory>",
        "brand": "<brand>",
        "model": "<model>",
        "variant": "<variant>",
        "storage": "<storage>",
        "purchaseYear": 0,
        "imei": "<imei>",
        "serialNumber": "<serialNumber>",
        "acquisitionCost": 0.0,
        "currency": "<currency>",
        "conditionGrade": "<conditionGrade>",
        "inspectionResult": "<inspectionResult>",
        "inspectionFindings": "<inspectionFindings>",
        "inspectionTests": null,
        "conditionChecklist": null,
        "qualityStatus": "<qualityStatus>",
        "refurbishmentStatus": "<refurbishmentStatus>",
        "status": "<status>",
        "warehouse": {
          "id": "<uuid>",
          "code": "<code>",
          "name": "<name>"
        },
        "notes": "<notes>",
        "createdBy": "<uuid>",
        "updatedBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      },
      "qualityChecks": [
        {
          "id": "<uuid>",
          "checkType": "<checkType>",
          "result": "<result>",
          "notes": "<notes>",
          "checkedBy": "<uuid>",
          "checkedAt": "<date-time>"
        }
      ],
      "refurbishmentTasks": [
        {
          "id": "<uuid>",
          "taskType": "<taskType>",
          "status": "<status>",
          "assignedTo": "<uuid>",
          "notes": "<notes>",
          "startedAt": "<date-time>",
          "completedAt": "<date-time>",
          "completedBy": "<uuid>"
        }
      ],
      "movements": [
        {
          "id": "<uuid>",
          "movementType": "<movementType>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "fromWarehouseId": "<uuid>",
          "toWarehouseId": "<uuid>",
          "referenceType": "<referenceType>",
          "referenceId": "<uuid>",
          "details": "<details>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/devices/{id}` or `/api/v1/admin/inventory/devices` to confirm the change.

##### POST `/api/v1/admin/inventory/devices/{id}/approve`

- Purpose: Approve for availability
- Example: An admin approves a device.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`ApproveRequest`)
  - Fields:
    - `catalogProductId` (string, no) format=uuid
    - `sku` (string, no)
  - Sample request body:
    ```json
    {
      "catalogProductId": "<uuid>",
      "sku": "<sku>"
    }
    ```
- Responses:
  - `200`: OK (`DeviceDetail`)
  - Example success body for `200`:
    ```json
    {
      "device": {
        "id": "<uuid>",
        "unitCode": "<unitCode>",
        "sourceType": "<sourceType>",
        "supplierReceiptId": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "customerCity": "<customerCity>",
        "customerState": "<customerState>",
        "catalogProductId": "<uuid>",
        "sku": "<sku>",
        "deviceCategory": "<deviceCategory>",
        "brand": "<brand>",
        "model": "<model>",
        "variant": "<variant>",
        "storage": "<storage>",
        "purchaseYear": 0,
        "imei": "<imei>",
        "serialNumber": "<serialNumber>",
        "acquisitionCost": 0.0,
        "currency": "<currency>",
        "conditionGrade": "<conditionGrade>",
        "inspectionResult": "<inspectionResult>",
        "inspectionFindings": "<inspectionFindings>",
        "inspectionTests": null,
        "conditionChecklist": null,
        "qualityStatus": "<qualityStatus>",
        "refurbishmentStatus": "<refurbishmentStatus>",
        "status": "<status>",
        "warehouse": {
          "id": "<uuid>",
          "code": "<code>",
          "name": "<name>"
        },
        "notes": "<notes>",
        "createdBy": "<uuid>",
        "updatedBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      },
      "qualityChecks": [
        {
          "id": "<uuid>",
          "checkType": "<checkType>",
          "result": "<result>",
          "notes": "<notes>",
          "checkedBy": "<uuid>",
          "checkedAt": "<date-time>"
        }
      ],
      "refurbishmentTasks": [
        {
          "id": "<uuid>",
          "taskType": "<taskType>",
          "status": "<status>",
          "assignedTo": "<uuid>",
          "notes": "<notes>",
          "startedAt": "<date-time>",
          "completedAt": "<date-time>",
          "completedBy": "<uuid>"
        }
      ],
      "movements": [
        {
          "id": "<uuid>",
          "movementType": "<movementType>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "fromWarehouseId": "<uuid>",
          "toWarehouseId": "<uuid>",
          "referenceType": "<referenceType>",
          "referenceId": "<uuid>",
          "details": "<details>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/devices/{id}/approve` or `/api/v1/admin/inventory/devices/{id}` to confirm the change.

##### POST `/api/v1/admin/inventory/devices/{id}/inspection`

- Purpose: Inspect device
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`InspectionRequest`)
  - Fields:
    - `inspectionResult` (string, yes) minLength=1
    - `inspectionFindings` (string, no)
    - `conditionGrade` (string, no)
    - `requiresRefurbishment` (boolean, no)
  - Sample request body:
    ```json
    {
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "conditionGrade": "<conditionGrade>",
      "requiresRefurbishment": false
    }
    ```
- Responses:
  - `200`: OK (`DeviceDetail`)
  - Example success body for `200`:
    ```json
    {
      "device": {
        "id": "<uuid>",
        "unitCode": "<unitCode>",
        "sourceType": "<sourceType>",
        "supplierReceiptId": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "customerCity": "<customerCity>",
        "customerState": "<customerState>",
        "catalogProductId": "<uuid>",
        "sku": "<sku>",
        "deviceCategory": "<deviceCategory>",
        "brand": "<brand>",
        "model": "<model>",
        "variant": "<variant>",
        "storage": "<storage>",
        "purchaseYear": 0,
        "imei": "<imei>",
        "serialNumber": "<serialNumber>",
        "acquisitionCost": 0.0,
        "currency": "<currency>",
        "conditionGrade": "<conditionGrade>",
        "inspectionResult": "<inspectionResult>",
        "inspectionFindings": "<inspectionFindings>",
        "inspectionTests": null,
        "conditionChecklist": null,
        "qualityStatus": "<qualityStatus>",
        "refurbishmentStatus": "<refurbishmentStatus>",
        "status": "<status>",
        "warehouse": {
          "id": "<uuid>",
          "code": "<code>",
          "name": "<name>"
        },
        "notes": "<notes>",
        "createdBy": "<uuid>",
        "updatedBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      },
      "qualityChecks": [
        {
          "id": "<uuid>",
          "checkType": "<checkType>",
          "result": "<result>",
          "notes": "<notes>",
          "checkedBy": "<uuid>",
          "checkedAt": "<date-time>"
        }
      ],
      "refurbishmentTasks": [
        {
          "id": "<uuid>",
          "taskType": "<taskType>",
          "status": "<status>",
          "assignedTo": "<uuid>",
          "notes": "<notes>",
          "startedAt": "<date-time>",
          "completedAt": "<date-time>",
          "completedBy": "<uuid>"
        }
      ],
      "movements": [
        {
          "id": "<uuid>",
          "movementType": "<movementType>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "fromWarehouseId": "<uuid>",
          "toWarehouseId": "<uuid>",
          "referenceType": "<referenceType>",
          "referenceId": "<uuid>",
          "details": "<details>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/devices/{id}/inspection` or `/api/v1/admin/inventory/devices/{id}` to confirm the change.

##### POST `/api/v1/admin/inventory/devices/{id}/move`

- Purpose: Move device
- Example: An admin moves a device to another location.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`MoveRequest`)
  - Fields:
    - `warehouseId` (string, yes) format=uuid
    - `note` (string, no)
  - Sample request body:
    ```json
    {
      "warehouseId": "<uuid>",
      "note": "<note>"
    }
    ```
- Responses:
  - `200`: OK (`DeviceDetail`)
  - Example success body for `200`:
    ```json
    {
      "device": {
        "id": "<uuid>",
        "unitCode": "<unitCode>",
        "sourceType": "<sourceType>",
        "supplierReceiptId": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "customerCity": "<customerCity>",
        "customerState": "<customerState>",
        "catalogProductId": "<uuid>",
        "sku": "<sku>",
        "deviceCategory": "<deviceCategory>",
        "brand": "<brand>",
        "model": "<model>",
        "variant": "<variant>",
        "storage": "<storage>",
        "purchaseYear": 0,
        "imei": "<imei>",
        "serialNumber": "<serialNumber>",
        "acquisitionCost": 0.0,
        "currency": "<currency>",
        "conditionGrade": "<conditionGrade>",
        "inspectionResult": "<inspectionResult>",
        "inspectionFindings": "<inspectionFindings>",
        "inspectionTests": null,
        "conditionChecklist": null,
        "qualityStatus": "<qualityStatus>",
        "refurbishmentStatus": "<refurbishmentStatus>",
        "status": "<status>",
        "warehouse": {
          "id": "<uuid>",
          "code": "<code>",
          "name": "<name>"
        },
        "notes": "<notes>",
        "createdBy": "<uuid>",
        "updatedBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      },
      "qualityChecks": [
        {
          "id": "<uuid>",
          "checkType": "<checkType>",
          "result": "<result>",
          "notes": "<notes>",
          "checkedBy": "<uuid>",
          "checkedAt": "<date-time>"
        }
      ],
      "refurbishmentTasks": [
        {
          "id": "<uuid>",
          "taskType": "<taskType>",
          "status": "<status>",
          "assignedTo": "<uuid>",
          "notes": "<notes>",
          "startedAt": "<date-time>",
          "completedAt": "<date-time>",
          "completedBy": "<uuid>"
        }
      ],
      "movements": [
        {
          "id": "<uuid>",
          "movementType": "<movementType>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "fromWarehouseId": "<uuid>",
          "toWarehouseId": "<uuid>",
          "referenceType": "<referenceType>",
          "referenceId": "<uuid>",
          "details": "<details>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/devices/{id}/move` or `/api/v1/admin/inventory/devices/{id}` to confirm the change.

##### POST `/api/v1/admin/inventory/devices/{id}/quality-checks`

- Purpose: Record quality check
- Example: An admin records a quality check.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`QualityCheckRequest`)
  - Fields:
    - `checkType` (string, yes) minLength=1
    - `result` (string, yes) minLength=1
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "checkType": "<checkType>",
      "result": "<result>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`DeviceDetail`)
  - Example success body for `200`:
    ```json
    {
      "device": {
        "id": "<uuid>",
        "unitCode": "<unitCode>",
        "sourceType": "<sourceType>",
        "supplierReceiptId": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "customerCity": "<customerCity>",
        "customerState": "<customerState>",
        "catalogProductId": "<uuid>",
        "sku": "<sku>",
        "deviceCategory": "<deviceCategory>",
        "brand": "<brand>",
        "model": "<model>",
        "variant": "<variant>",
        "storage": "<storage>",
        "purchaseYear": 0,
        "imei": "<imei>",
        "serialNumber": "<serialNumber>",
        "acquisitionCost": 0.0,
        "currency": "<currency>",
        "conditionGrade": "<conditionGrade>",
        "inspectionResult": "<inspectionResult>",
        "inspectionFindings": "<inspectionFindings>",
        "inspectionTests": null,
        "conditionChecklist": null,
        "qualityStatus": "<qualityStatus>",
        "refurbishmentStatus": "<refurbishmentStatus>",
        "status": "<status>",
        "warehouse": {
          "id": "<uuid>",
          "code": "<code>",
          "name": "<name>"
        },
        "notes": "<notes>",
        "createdBy": "<uuid>",
        "updatedBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      },
      "qualityChecks": [
        {
          "id": "<uuid>",
          "checkType": "<checkType>",
          "result": "<result>",
          "notes": "<notes>",
          "checkedBy": "<uuid>",
          "checkedAt": "<date-time>"
        }
      ],
      "refurbishmentTasks": [
        {
          "id": "<uuid>",
          "taskType": "<taskType>",
          "status": "<status>",
          "assignedTo": "<uuid>",
          "notes": "<notes>",
          "startedAt": "<date-time>",
          "completedAt": "<date-time>",
          "completedBy": "<uuid>"
        }
      ],
      "movements": [
        {
          "id": "<uuid>",
          "movementType": "<movementType>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "fromWarehouseId": "<uuid>",
          "toWarehouseId": "<uuid>",
          "referenceType": "<referenceType>",
          "referenceId": "<uuid>",
          "details": "<details>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/devices/{id}/quality-checks` or `/api/v1/admin/inventory/devices/{id}` to confirm the change.

##### POST `/api/v1/admin/inventory/devices/{id}/refurbishment/complete`

- Purpose: Complete refurbishment
- Example: An admin completes refurbishment.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`RefurbishmentCompleteRequest`)
  - Fields:
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`DeviceDetail`)
  - Example success body for `200`:
    ```json
    {
      "device": {
        "id": "<uuid>",
        "unitCode": "<unitCode>",
        "sourceType": "<sourceType>",
        "supplierReceiptId": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "customerCity": "<customerCity>",
        "customerState": "<customerState>",
        "catalogProductId": "<uuid>",
        "sku": "<sku>",
        "deviceCategory": "<deviceCategory>",
        "brand": "<brand>",
        "model": "<model>",
        "variant": "<variant>",
        "storage": "<storage>",
        "purchaseYear": 0,
        "imei": "<imei>",
        "serialNumber": "<serialNumber>",
        "acquisitionCost": 0.0,
        "currency": "<currency>",
        "conditionGrade": "<conditionGrade>",
        "inspectionResult": "<inspectionResult>",
        "inspectionFindings": "<inspectionFindings>",
        "inspectionTests": null,
        "conditionChecklist": null,
        "qualityStatus": "<qualityStatus>",
        "refurbishmentStatus": "<refurbishmentStatus>",
        "status": "<status>",
        "warehouse": {
          "id": "<uuid>",
          "code": "<code>",
          "name": "<name>"
        },
        "notes": "<notes>",
        "createdBy": "<uuid>",
        "updatedBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      },
      "qualityChecks": [
        {
          "id": "<uuid>",
          "checkType": "<checkType>",
          "result": "<result>",
          "notes": "<notes>",
          "checkedBy": "<uuid>",
          "checkedAt": "<date-time>"
        }
      ],
      "refurbishmentTasks": [
        {
          "id": "<uuid>",
          "taskType": "<taskType>",
          "status": "<status>",
          "assignedTo": "<uuid>",
          "notes": "<notes>",
          "startedAt": "<date-time>",
          "completedAt": "<date-time>",
          "completedBy": "<uuid>"
        }
      ],
      "movements": [
        {
          "id": "<uuid>",
          "movementType": "<movementType>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "fromWarehouseId": "<uuid>",
          "toWarehouseId": "<uuid>",
          "referenceType": "<referenceType>",
          "referenceId": "<uuid>",
          "details": "<details>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/devices/{id}/refurbishment/complete` to confirm the change.

##### POST `/api/v1/admin/inventory/devices/{id}/refurbishment/start`

- Purpose: Start refurbishment
- Example: An admin starts refurbishment.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`RefurbishmentStartRequest`)
  - Fields:
    - `taskType` (string, yes) minLength=1
    - `assignedTo` (string, no) format=uuid
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "taskType": "<taskType>",
      "assignedTo": "<uuid>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`DeviceDetail`)
  - Example success body for `200`:
    ```json
    {
      "device": {
        "id": "<uuid>",
        "unitCode": "<unitCode>",
        "sourceType": "<sourceType>",
        "supplierReceiptId": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "customerCity": "<customerCity>",
        "customerState": "<customerState>",
        "catalogProductId": "<uuid>",
        "sku": "<sku>",
        "deviceCategory": "<deviceCategory>",
        "brand": "<brand>",
        "model": "<model>",
        "variant": "<variant>",
        "storage": "<storage>",
        "purchaseYear": 0,
        "imei": "<imei>",
        "serialNumber": "<serialNumber>",
        "acquisitionCost": 0.0,
        "currency": "<currency>",
        "conditionGrade": "<conditionGrade>",
        "inspectionResult": "<inspectionResult>",
        "inspectionFindings": "<inspectionFindings>",
        "inspectionTests": null,
        "conditionChecklist": null,
        "qualityStatus": "<qualityStatus>",
        "refurbishmentStatus": "<refurbishmentStatus>",
        "status": "<status>",
        "warehouse": {
          "id": "<uuid>",
          "code": "<code>",
          "name": "<name>"
        },
        "notes": "<notes>",
        "createdBy": "<uuid>",
        "updatedBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      },
      "qualityChecks": [
        {
          "id": "<uuid>",
          "checkType": "<checkType>",
          "result": "<result>",
          "notes": "<notes>",
          "checkedBy": "<uuid>",
          "checkedAt": "<date-time>"
        }
      ],
      "refurbishmentTasks": [
        {
          "id": "<uuid>",
          "taskType": "<taskType>",
          "status": "<status>",
          "assignedTo": "<uuid>",
          "notes": "<notes>",
          "startedAt": "<date-time>",
          "completedAt": "<date-time>",
          "completedBy": "<uuid>"
        }
      ],
      "movements": [
        {
          "id": "<uuid>",
          "movementType": "<movementType>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "fromWarehouseId": "<uuid>",
          "toWarehouseId": "<uuid>",
          "referenceType": "<referenceType>",
          "referenceId": "<uuid>",
          "details": "<details>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/devices/{id}/refurbishment/start` to confirm the change.

##### POST `/api/v1/admin/inventory/devices/{id}/scrap`

- Purpose: Scrap device
- Example: An admin marks a device as scrapped.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`ScrapRequest`)
  - Fields:
    - `reason` (string, yes) minLength=1
  - Sample request body:
    ```json
    {
      "reason": "<reason>"
    }
    ```
- Responses:
  - `200`: OK (`DeviceDetail`)
  - Example success body for `200`:
    ```json
    {
      "device": {
        "id": "<uuid>",
        "unitCode": "<unitCode>",
        "sourceType": "<sourceType>",
        "supplierReceiptId": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "customerCity": "<customerCity>",
        "customerState": "<customerState>",
        "catalogProductId": "<uuid>",
        "sku": "<sku>",
        "deviceCategory": "<deviceCategory>",
        "brand": "<brand>",
        "model": "<model>",
        "variant": "<variant>",
        "storage": "<storage>",
        "purchaseYear": 0,
        "imei": "<imei>",
        "serialNumber": "<serialNumber>",
        "acquisitionCost": 0.0,
        "currency": "<currency>",
        "conditionGrade": "<conditionGrade>",
        "inspectionResult": "<inspectionResult>",
        "inspectionFindings": "<inspectionFindings>",
        "inspectionTests": null,
        "conditionChecklist": null,
        "qualityStatus": "<qualityStatus>",
        "refurbishmentStatus": "<refurbishmentStatus>",
        "status": "<status>",
        "warehouse": {
          "id": "<uuid>",
          "code": "<code>",
          "name": "<name>"
        },
        "notes": "<notes>",
        "createdBy": "<uuid>",
        "updatedBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      },
      "qualityChecks": [
        {
          "id": "<uuid>",
          "checkType": "<checkType>",
          "result": "<result>",
          "notes": "<notes>",
          "checkedBy": "<uuid>",
          "checkedAt": "<date-time>"
        }
      ],
      "refurbishmentTasks": [
        {
          "id": "<uuid>",
          "taskType": "<taskType>",
          "status": "<status>",
          "assignedTo": "<uuid>",
          "notes": "<notes>",
          "startedAt": "<date-time>",
          "completedAt": "<date-time>",
          "completedBy": "<uuid>"
        }
      ],
      "movements": [
        {
          "id": "<uuid>",
          "movementType": "<movementType>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "fromWarehouseId": "<uuid>",
          "toWarehouseId": "<uuid>",
          "referenceType": "<referenceType>",
          "referenceId": "<uuid>",
          "details": "<details>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/devices/{id}/scrap` or `/api/v1/admin/inventory/devices/{id}` to confirm the change.

##### GET `/api/v1/admin/inventory/stats`

- Purpose: Stats
- Example: An admin views statistics.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`InventoryStatsResponse`)
  - Example success body for `200`:
    ```json
    {
      "totalDevices": 0,
      "availableDevices": 0,
      "intakePendingDevices": 0,
      "inRefurbishmentDevices": 0,
      "qualityApprovalDevices": 0,
      "reservedDevices": 0,
      "soldDevices": 0,
      "scrappedDevices": 0,
      "supplierStockDevices": 0,
      "acquiredDevices": 0,
      "availableInventoryCostValue": 0.0,
      "acquiredInventoryCostValue": 0.0,
      "quantityStockOnHand": 0,
      "quantityStockReserved": 0,
      "quantityStockAvailable": 0,
      "lowStockItemCount": 0,
      "statusCounts": {
        "key": 0
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/stats` to confirm the change.

##### GET `/api/v1/admin/inventory/stock`

- Purpose: List stock
- Example: An admin views stock.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `catalogProductId` (string, optional)
  - `warehouseId` (string, optional)
  - `storeId` (string, optional)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "catalogProductId": "<uuid>",
        "variantKey": "<variantKey>",
        "warehouseId": "<uuid>",
        "warehouseCode": "<warehouseCode>",
        "sku": "<sku>",
        "onHandQuantity": 0,
        "reservedQuantity": 0,
        "availableQuantity": 0,
        "lowStockThreshold": 0,
        "effectiveLowStockThreshold": 0,
        "lastUnitCost": 0.0,
        "currency": "<currency>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/stock` to confirm the change.

##### POST `/api/v1/admin/inventory/stock/adjustments`

- Purpose: Adjust quantity stock
- Example: An admin creates or submits adjustments.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`StockAdjustmentRequest`)
  - Fields:
    - `catalogProductId` (string, yes) format=uuid
    - `variantKey` (string, no)
    - `warehouseId` (string, yes) format=uuid
    - `quantityDelta` (integer, yes) format=int32
    - `unitCost` (number, no)
    - `reason` (string, no)
    - `referenceType` (string, no)
    - `referenceId` (string, no) format=uuid
  - Sample request body:
    ```json
    {
      "catalogProductId": "<uuid>",
      "variantKey": "<variantKey>",
      "warehouseId": "<uuid>",
      "quantityDelta": 0,
      "unitCost": 0.0,
      "reason": "<reason>",
      "referenceType": "<referenceType>",
      "referenceId": "<uuid>"
    }
    ```
- Responses:
  - `200`: OK (`StockItemResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "catalogProductId": "<uuid>",
      "variantKey": "<variantKey>",
      "warehouseId": "<uuid>",
      "warehouseCode": "<warehouseCode>",
      "sku": "<sku>",
      "onHandQuantity": 0,
      "reservedQuantity": 0,
      "availableQuantity": 0,
      "lowStockThreshold": 0,
      "effectiveLowStockThreshold": 0,
      "lastUnitCost": 0.0,
      "currency": "<currency>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/stock/adjustments` to confirm the change.

##### GET `/api/v1/admin/inventory/stock/low-stock`

- Purpose: Low stock
- Example: An admin views low stock.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `storeId` (string, optional)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "catalogProductId": "<uuid>",
        "variantKey": "<variantKey>",
        "warehouseId": "<uuid>",
        "warehouseCode": "<warehouseCode>",
        "sku": "<sku>",
        "onHandQuantity": 0,
        "reservedQuantity": 0,
        "availableQuantity": 0,
        "lowStockThreshold": 0,
        "effectiveLowStockThreshold": 0,
        "lastUnitCost": 0.0,
        "currency": "<currency>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/stock/low-stock` to confirm the change.

##### GET `/api/v1/admin/inventory/stock/product-configs/{catalogProductId}`

- Purpose: Get product config
- Example: An admin views product configs.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `catalogProductId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ProductConfigResponse`)
  - Example success body for `200`:
    ```json
    {
      "catalogProductId": "<uuid>",
      "inventoryModel": "<inventoryModel>",
      "lowStockThreshold": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/stock/product-configs/{catalogProductId}` or `/api/v1/admin/inventory/stock/product-configs` to confirm the change.

##### PUT `/api/v1/admin/inventory/stock/product-configs/{catalogProductId}`

- Purpose: Configure product
- Example: An admin updates product configs.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `catalogProductId` (string, required): ID from a previous response.
- Request body: `application/json` (`ProductConfigRequest`)
  - Fields:
    - `inventoryModel` (string, no)
    - `lowStockThreshold` (integer, no) format=int32; minimum=0
  - Sample request body:
    ```json
    {
      "inventoryModel": "<inventoryModel>",
      "lowStockThreshold": 0
    }
    ```
- Responses:
  - `200`: OK (`ProductConfigResponse`)
  - Example success body for `200`:
    ```json
    {
      "catalogProductId": "<uuid>",
      "inventoryModel": "<inventoryModel>",
      "lowStockThreshold": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/stock/product-configs/{catalogProductId}` or `/api/v1/admin/inventory/stock/product-configs` to confirm the change.

##### POST `/api/v1/admin/inventory/stock/receipts`

- Purpose: Receive quantity stock
- Example: An admin records a receipt.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`QuantityReceiptRequest`)
  - Fields:
    - `supplierName` (string, no)
    - `invoiceReference` (string, no)
    - `warehouseId` (string, no) format=uuid
    - `catalogProductId` (string, yes) format=uuid
    - `variantKey` (string, no)
    - `sku` (string, no)
    - `quantity` (integer, yes) format=int32; minimum=1; maximum=100000
    - `unitCost` (number, no)
    - `currency` (string, no)
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "supplierName": "<supplierName>",
      "invoiceReference": "<invoiceReference>",
      "warehouseId": "<uuid>",
      "catalogProductId": "<uuid>",
      "variantKey": "<variantKey>",
      "sku": "<sku>",
      "quantity": 1,
      "unitCost": 0.0,
      "currency": "<currency>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`QuantityReceiptResponse`)
  - Example success body for `200`:
    ```json
    {
      "stockItemId": "<uuid>",
      "receiptId": "<uuid>",
      "receiptReference": "<receiptReference>",
      "warehouseId": "<uuid>",
      "quantity": 0,
      "onHandAfter": 0,
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/stock/receipts` to confirm the change.

##### PUT `/api/v1/admin/inventory/stock/thresholds`

- Purpose: Update stock threshold
- Example: An admin updates thresholds.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Request body: `application/json` (`ThresholdRequest`)
  - Fields:
    - `catalogProductId` (string, yes) format=uuid
    - `variantKey` (string, no)
    - `warehouseId` (string, yes) format=uuid
    - `lowStockThreshold` (integer, yes) format=int32; minimum=0
  - Sample request body:
    ```json
    {
      "catalogProductId": "<uuid>",
      "variantKey": "<variantKey>",
      "warehouseId": "<uuid>",
      "lowStockThreshold": 0
    }
    ```
- Responses:
  - `200`: OK (`StockItemResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "catalogProductId": "<uuid>",
      "variantKey": "<variantKey>",
      "warehouseId": "<uuid>",
      "warehouseCode": "<warehouseCode>",
      "sku": "<sku>",
      "onHandQuantity": 0,
      "reservedQuantity": 0,
      "availableQuantity": 0,
      "lowStockThreshold": 0,
      "effectiveLowStockThreshold": 0,
      "lastUnitCost": 0.0,
      "currency": "<currency>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/stock/thresholds` to confirm the change.

##### POST `/api/v1/admin/inventory/stock/transfers`

- Purpose: Transfer quantity stock
- Example: An admin creates or submits transfers.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`StockTransferRequest`)
  - Fields:
    - `catalogProductId` (string, yes) format=uuid
    - `variantKey` (string, no)
    - `fromWarehouseId` (string, yes) format=uuid
    - `toWarehouseId` (string, yes) format=uuid
    - `quantity` (integer, yes) format=int32; minimum=1
    - `note` (string, no)
  - Sample request body:
    ```json
    {
      "catalogProductId": "<uuid>",
      "variantKey": "<variantKey>",
      "fromWarehouseId": "<uuid>",
      "toWarehouseId": "<uuid>",
      "quantity": 1,
      "note": "<note>"
    }
    ```
- Responses:
  - `200`: OK (`StockTransferResponse`)
  - Example success body for `200`:
    ```json
    {
      "transferId": "<uuid>",
      "transferReference": "<transferReference>",
      "catalogProductId": "<uuid>",
      "variantKey": "<variantKey>",
      "fromWarehouseId": "<uuid>",
      "toWarehouseId": "<uuid>",
      "quantity": 0,
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/stock/transfers` to confirm the change.

##### POST `/api/v1/admin/inventory/supplier-stock`

- Purpose: Create supplier stock
- Example: An admin creates or submits supplier stock.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`SupplierStockRequest`)
  - Fields:
    - `supplierName` (string, yes) minLength=0; maxLength=160
    - `invoiceReference` (string, no)
    - `warehouseId` (string, no) format=uuid
    - `notes` (string, no)
    - `items` (array, yes) minItems=1
    - `items[].catalogProductId` (string, no) format=uuid
    - `items[].sku` (string, no)
    - `items[].deviceCategory` (string, yes) minLength=1
    - `items[].brand` (string, yes) minLength=1
    - `items[].model` (string, yes) minLength=1
    - `items[].variant` (string, no)
    - `items[].storage` (string, no)
    - `items[].purchaseYear` (integer, no) format=int32
    - `items[].conditionGrade` (string, no)
    - `items[].quantity` (integer, no) format=int32; minimum=1; maximum=500
    - `items[].unitCost` (number, no)
    - `items[].currency` (string, no)
    - `items[].serialNumbers` (array, no)
    - `items[].imeiNumbers` (array, no)
  - Sample request body:
    ```json
    {
      "supplierName": "<supplierName>",
      "invoiceReference": "<invoiceReference>",
      "warehouseId": "<uuid>",
      "notes": "<notes>",
      "items": [
        {
          "catalogProductId": "<uuid>",
          "sku": "<sku>",
          "deviceCategory": "<deviceCategory>",
          "brand": "<brand>",
          "model": "<model>",
          "variant": "<variant>",
          "storage": "<storage>",
          "purchaseYear": 0,
          "conditionGrade": "<conditionGrade>",
          "quantity": 1,
          "unitCost": 0.0,
          "currency": "<currency>",
          "serialNumbers": [
            "<serialNumbers>"
          ],
          "imeiNumbers": [
            "<imeiNumbers>"
          ]
        }
      ]
    }
    ```
- Responses:
  - `200`: OK (`SupplierReceiptResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "receiptReference": "<receiptReference>",
      "supplierName": "<supplierName>",
      "invoiceReference": "<invoiceReference>",
      "warehouseId": "<uuid>",
      "totalUnits": 0,
      "deviceIds": [
        "<uuid>"
      ],
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/supplier-stock` to confirm the change.

##### GET `/api/v1/admin/inventory/warehouses`

- Purpose: List warehouses
- Example: An admin views warehouses.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "code": "<code>",
        "name": "<name>",
        "address": "<address>",
        "active": false,
        "locationType": "<locationType>",
        "storeId": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/warehouses` to confirm the change.

##### POST `/api/v1/admin/inventory/warehouses`

- Purpose: Create warehouse
- Example: An admin creates or submits warehouses.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`WarehouseRequest`)
  - Fields:
    - `code` (string, yes) minLength=0; maxLength=32
    - `name` (string, yes) minLength=0; maxLength=120
    - `address` (string, no)
    - `locationType` (string, no)
    - `storeId` (string, no) format=uuid
  - Sample request body:
    ```json
    {
      "code": "<code>",
      "name": "<name>",
      "address": "<address>",
      "locationType": "<locationType>",
      "storeId": "<uuid>"
    }
    ```
- Responses:
  - `200`: OK (`WarehouseResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "name": "<name>",
      "address": "<address>",
      "active": false,
      "locationType": "<locationType>",
      "storeId": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/warehouses` to confirm the change.

##### POST `/api/v1/admin/inventory/warehouses/{id}/store-mapping`

- Purpose: Map store location
- Example: An admin creates or submits store mapping.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`StoreMappingRequest`)
  - Fields:
    - `storeId` (string, no) format=uuid
  - Sample request body:
    ```json
    {
      "storeId": "<uuid>"
    }
    ```
- Responses:
  - `200`: OK (`WarehouseResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "name": "<name>",
      "address": "<address>",
      "active": false,
      "locationType": "<locationType>",
      "storeId": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inventory/warehouses/{id}/store-mapping` or `/api/v1/admin/inventory/warehouses/{id}` to confirm the change.

#### 02 - Internal Inventory

##### POST `/internal/v1/inventory/acquired-devices`

- Purpose: Intake acquired device
- Example: An internal service creates or submits acquired devices.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json` (`AcquiredDeviceIntakeRequest`)
  - Fields:
    - `sellingRequestId` (string, yes) format=uuid
    - `sellingRequestReference` (string, no)
    - `deviceCategory` (string, no)
    - `brand` (string, yes) minLength=1
    - `model` (string, yes) minLength=1
    - `variant` (string, no)
    - `storage` (string, no)
    - `purchaseYear` (integer, no) format=int32
    - `imeiSerial` (string, no)
    - `imei` (string, no)
    - `serialNumber` (string, no)
    - `conditionChecklist` (object, no)
    - `conditionNotes` (string, no)
    - `inspectionResult` (string, no)
    - `inspectionTests` (object, no)
    - `acquisitionCost` (number, no)
    - `currency` (string, no)
    - `customerId` (string, no) format=uuid
    - `customerName` (string, no)
    - `customerPhone` (string, no)
    - `city` (string, no)
    - `state` (string, no)
  - Sample request body:
    ```json
    {
      "sellingRequestId": "<uuid>",
      "sellingRequestReference": "<sellingRequestReference>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "imei": "<imei>",
      "serialNumber": "<serialNumber>",
      "conditionChecklist": {},
      "conditionNotes": "<conditionNotes>",
      "inspectionResult": "<inspectionResult>",
      "inspectionTests": {},
      "acquisitionCost": 0.0,
      "currency": "<currency>",
      "customerId": "<uuid>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "city": "<city>",
      "state": "<state>"
    }
    ```
- Responses:
  - `200`: OK (`DeviceDetail`)
  - Example success body for `200`:
    ```json
    {
      "device": {
        "id": "<uuid>",
        "unitCode": "<unitCode>",
        "sourceType": "<sourceType>",
        "supplierReceiptId": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "customerCity": "<customerCity>",
        "customerState": "<customerState>",
        "catalogProductId": "<uuid>",
        "sku": "<sku>",
        "deviceCategory": "<deviceCategory>",
        "brand": "<brand>",
        "model": "<model>",
        "variant": "<variant>",
        "storage": "<storage>",
        "purchaseYear": 0,
        "imei": "<imei>",
        "serialNumber": "<serialNumber>",
        "acquisitionCost": 0.0,
        "currency": "<currency>",
        "conditionGrade": "<conditionGrade>",
        "inspectionResult": "<inspectionResult>",
        "inspectionFindings": "<inspectionFindings>",
        "inspectionTests": null,
        "conditionChecklist": null,
        "qualityStatus": "<qualityStatus>",
        "refurbishmentStatus": "<refurbishmentStatus>",
        "status": "<status>",
        "warehouse": {
          "id": "<uuid>",
          "code": "<code>",
          "name": "<name>"
        },
        "notes": "<notes>",
        "createdBy": "<uuid>",
        "updatedBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      },
      "qualityChecks": [
        {
          "id": "<uuid>",
          "checkType": "<checkType>",
          "result": "<result>",
          "notes": "<notes>",
          "checkedBy": "<uuid>",
          "checkedAt": "<date-time>"
        }
      ],
      "refurbishmentTasks": [
        {
          "id": "<uuid>",
          "taskType": "<taskType>",
          "status": "<status>",
          "assignedTo": "<uuid>",
          "notes": "<notes>",
          "startedAt": "<date-time>",
          "completedAt": "<date-time>",
          "completedBy": "<uuid>"
        }
      ],
      "movements": [
        {
          "id": "<uuid>",
          "movementType": "<movementType>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "fromWarehouseId": "<uuid>",
          "toWarehouseId": "<uuid>",
          "referenceType": "<referenceType>",
          "referenceId": "<uuid>",
          "details": "<details>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/internal/v1/inventory/acquired-devices` to confirm the change.

##### GET `/internal/v1/inventory/acquired-devices/{sellingRequestId}`

- Purpose: Get acquired device
- Example: An internal service views acquired devices.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `sellingRequestId` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`DeviceDetail`)
  - Example success body for `200`:
    ```json
    {
      "device": {
        "id": "<uuid>",
        "unitCode": "<unitCode>",
        "sourceType": "<sourceType>",
        "supplierReceiptId": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "customerCity": "<customerCity>",
        "customerState": "<customerState>",
        "catalogProductId": "<uuid>",
        "sku": "<sku>",
        "deviceCategory": "<deviceCategory>",
        "brand": "<brand>",
        "model": "<model>",
        "variant": "<variant>",
        "storage": "<storage>",
        "purchaseYear": 0,
        "imei": "<imei>",
        "serialNumber": "<serialNumber>",
        "acquisitionCost": 0.0,
        "currency": "<currency>",
        "conditionGrade": "<conditionGrade>",
        "inspectionResult": "<inspectionResult>",
        "inspectionFindings": "<inspectionFindings>",
        "inspectionTests": null,
        "conditionChecklist": null,
        "qualityStatus": "<qualityStatus>",
        "refurbishmentStatus": "<refurbishmentStatus>",
        "status": "<status>",
        "warehouse": {
          "id": "<uuid>",
          "code": "<code>",
          "name": "<name>"
        },
        "notes": "<notes>",
        "createdBy": "<uuid>",
        "updatedBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      },
      "qualityChecks": [
        {
          "id": "<uuid>",
          "checkType": "<checkType>",
          "result": "<result>",
          "notes": "<notes>",
          "checkedBy": "<uuid>",
          "checkedAt": "<date-time>"
        }
      ],
      "refurbishmentTasks": [
        {
          "id": "<uuid>",
          "taskType": "<taskType>",
          "status": "<status>",
          "assignedTo": "<uuid>",
          "notes": "<notes>",
          "startedAt": "<date-time>",
          "completedAt": "<date-time>",
          "completedBy": "<uuid>"
        }
      ],
      "movements": [
        {
          "id": "<uuid>",
          "movementType": "<movementType>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "fromWarehouseId": "<uuid>",
          "toWarehouseId": "<uuid>",
          "referenceType": "<referenceType>",
          "referenceId": "<uuid>",
          "details": "<details>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/internal/v1/inventory/acquired-devices/{sellingRequestId}` or `/internal/v1/inventory/acquired-devices` to confirm the change.

##### GET `/internal/v1/inventory/availability/{catalogProductId}`

- Purpose: Availability
- Example: An internal service views availability.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `catalogProductId` (string, required): ID from a previous response.
- Query parameters:
  - `storeId` (string, optional)
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`AvailabilityResponse`)
  - Example success body for `200`:
    ```json
    {
      "catalogProductId": "<uuid>",
      "storeId": "<uuid>",
      "availableUnits": 0,
      "reservedUnits": 0,
      "totalTrackedUnits": 0,
      "serializedAvailableUnits": 0,
      "serializedReservedUnits": 0,
      "quantityOnHandUnits": 0,
      "quantityReservedUnits": 0,
      "quantityAvailableUnits": 0,
      "inventoryModel": "<inventoryModel>",
      "purchasable": false
    }
    ```
- Verify: After the write, call GET `/internal/v1/inventory/availability/{catalogProductId}` or `/internal/v1/inventory/availability` to confirm the change.

##### POST `/internal/v1/inventory/reservations`

- Purpose: Reserve
- Example: An internal service creates or submits reservations.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json` (`ReservationRequest`)
  - Fields:
    - `reservationReference` (string, no) minLength=0; maxLength=64
    - `referenceType` (string, yes) minLength=1
    - `referenceId` (string, no) format=uuid
    - `customerId` (string, no) format=uuid
    - `storeId` (string, no) format=uuid
    - `expiresAt` (string, no) format=date-time
    - `items` (array, yes) minItems=1
    - `items[].catalogProductId` (string, yes) format=uuid
    - `items[].variantKey` (string, no)
    - `items[].quantity` (integer, yes) format=int32; minimum=1; maximum=10000
    - `items[].warehouseId` (string, no) format=uuid
  - Sample request body:
    ```json
    {
      "reservationReference": "<reservationReference>",
      "referenceType": "<referenceType>",
      "referenceId": "<uuid>",
      "customerId": "<uuid>",
      "storeId": "<uuid>",
      "expiresAt": "<date-time>",
      "items": [
        {
          "catalogProductId": "<uuid>",
          "variantKey": "<variantKey>",
          "quantity": 1,
          "warehouseId": "<uuid>"
        }
      ]
    }
    ```
- Responses:
  - `200`: OK (`ReservationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "reservationReference": "<reservationReference>",
      "referenceType": "<referenceType>",
      "referenceId": "<uuid>",
      "customerId": "<uuid>",
      "status": "<status>",
      "expiresAt": "<date-time>",
      "committedAt": "<date-time>",
      "releasedAt": "<date-time>",
      "releaseReason": "<releaseReason>",
      "items": [
        {
          "id": "<uuid>",
          "lineType": "<lineType>",
          "catalogProductId": "<uuid>",
          "inventoryDeviceId": "<uuid>",
          "stockItemId": "<uuid>",
          "warehouseId": "<uuid>",
          "quantity": 0
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/inventory/reservations` to confirm the change.

##### GET `/internal/v1/inventory/reservations/{reservationReference}`

- Purpose: Get reservation
- Example: An internal service views reservations.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `reservationReference` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`ReservationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "reservationReference": "<reservationReference>",
      "referenceType": "<referenceType>",
      "referenceId": "<uuid>",
      "customerId": "<uuid>",
      "status": "<status>",
      "expiresAt": "<date-time>",
      "committedAt": "<date-time>",
      "releasedAt": "<date-time>",
      "releaseReason": "<releaseReason>",
      "items": [
        {
          "id": "<uuid>",
          "lineType": "<lineType>",
          "catalogProductId": "<uuid>",
          "inventoryDeviceId": "<uuid>",
          "stockItemId": "<uuid>",
          "warehouseId": "<uuid>",
          "quantity": 0
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/inventory/reservations/{reservationReference}` or `/internal/v1/inventory/reservations` to confirm the change.

##### POST `/internal/v1/inventory/reservations/{reservationReference}/commit`

- Purpose: Commit reservation
- Example: An internal service creates or submits commit.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Path parameters:
  - `reservationReference` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json` (`ReservationActionRequest`)
  - Fields:
    - `reason` (string, no)
  - Sample request body:
    ```json
    {
      "reason": "<reason>"
    }
    ```
- Responses:
  - `200`: OK (`ReservationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "reservationReference": "<reservationReference>",
      "referenceType": "<referenceType>",
      "referenceId": "<uuid>",
      "customerId": "<uuid>",
      "status": "<status>",
      "expiresAt": "<date-time>",
      "committedAt": "<date-time>",
      "releasedAt": "<date-time>",
      "releaseReason": "<releaseReason>",
      "items": [
        {
          "id": "<uuid>",
          "lineType": "<lineType>",
          "catalogProductId": "<uuid>",
          "inventoryDeviceId": "<uuid>",
          "stockItemId": "<uuid>",
          "warehouseId": "<uuid>",
          "quantity": 0
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/inventory/reservations/{reservationReference}/commit` or `/internal/v1/inventory/reservations/{reservationReference}` to confirm the change.

##### POST `/internal/v1/inventory/reservations/{reservationReference}/release`

- Purpose: Release reservation
- Example: An internal service creates or submits release.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Path parameters:
  - `reservationReference` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json` (`ReservationActionRequest`)
  - Fields:
    - `reason` (string, no)
  - Sample request body:
    ```json
    {
      "reason": "<reason>"
    }
    ```
- Responses:
  - `200`: OK (`ReservationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "reservationReference": "<reservationReference>",
      "referenceType": "<referenceType>",
      "referenceId": "<uuid>",
      "customerId": "<uuid>",
      "status": "<status>",
      "expiresAt": "<date-time>",
      "committedAt": "<date-time>",
      "releasedAt": "<date-time>",
      "releaseReason": "<releaseReason>",
      "items": [
        {
          "id": "<uuid>",
          "lineType": "<lineType>",
          "catalogProductId": "<uuid>",
          "inventoryDeviceId": "<uuid>",
          "stockItemId": "<uuid>",
          "warehouseId": "<uuid>",
          "quantity": 0
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/inventory/reservations/{reservationReference}/release` or `/internal/v1/inventory/reservations/{reservationReference}` to confirm the change.

##### GET `/internal/v1/inventory/stats`

- Purpose: Stats
- Example: An internal service views statistics.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`InventoryStatsResponse`)
  - Example success body for `200`:
    ```json
    {
      "totalDevices": 0,
      "availableDevices": 0,
      "intakePendingDevices": 0,
      "inRefurbishmentDevices": 0,
      "qualityApprovalDevices": 0,
      "reservedDevices": 0,
      "soldDevices": 0,
      "scrappedDevices": 0,
      "supplierStockDevices": 0,
      "acquiredDevices": 0,
      "availableInventoryCostValue": 0.0,
      "acquiredInventoryCostValue": 0.0,
      "quantityStockOnHand": 0,
      "quantityStockReserved": 0,
      "quantityStockAvailable": 0,
      "lowStockItemCount": 0,
      "statusCounts": {
        "key": 0
      }
    }
    ```
- Verify: After the write, call GET `/internal/v1/inventory/stats` to confirm the change.

##### GET `/internal/v1/inventory/stock`

- Purpose: Stock
- Example: An internal service views stock.
- Auth: Public (no token needed at gateway).
- Read-only.
- Query parameters:
  - `catalogProductId` (string, optional)
  - `warehouseId` (string, optional)
  - `storeId` (string, optional)
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "catalogProductId": "<uuid>",
        "variantKey": "<variantKey>",
        "warehouseId": "<uuid>",
        "warehouseCode": "<warehouseCode>",
        "sku": "<sku>",
        "onHandQuantity": 0,
        "reservedQuantity": 0,
        "availableQuantity": 0,
        "lowStockThreshold": 0,
        "effectiveLowStockThreshold": 0,
        "lastUnitCost": 0.0,
        "currency": "<currency>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/internal/v1/inventory/stock` to confirm the change.

##### POST `/internal/v1/inventory/supplier-stock`

- Purpose: Create supplier stock
- Example: An internal service creates or submits supplier stock.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json` (`SupplierStockRequest`)
  - Fields:
    - `supplierName` (string, yes) minLength=0; maxLength=160
    - `invoiceReference` (string, no)
    - `warehouseId` (string, no) format=uuid
    - `notes` (string, no)
    - `items` (array, yes) minItems=1
    - `items[].catalogProductId` (string, no) format=uuid
    - `items[].sku` (string, no)
    - `items[].deviceCategory` (string, yes) minLength=1
    - `items[].brand` (string, yes) minLength=1
    - `items[].model` (string, yes) minLength=1
    - `items[].variant` (string, no)
    - `items[].storage` (string, no)
    - `items[].purchaseYear` (integer, no) format=int32
    - `items[].conditionGrade` (string, no)
    - `items[].quantity` (integer, no) format=int32; minimum=1; maximum=500
    - `items[].unitCost` (number, no)
    - `items[].currency` (string, no)
    - `items[].serialNumbers` (array, no)
    - `items[].imeiNumbers` (array, no)
  - Sample request body:
    ```json
    {
      "supplierName": "<supplierName>",
      "invoiceReference": "<invoiceReference>",
      "warehouseId": "<uuid>",
      "notes": "<notes>",
      "items": [
        {
          "catalogProductId": "<uuid>",
          "sku": "<sku>",
          "deviceCategory": "<deviceCategory>",
          "brand": "<brand>",
          "model": "<model>",
          "variant": "<variant>",
          "storage": "<storage>",
          "purchaseYear": 0,
          "conditionGrade": "<conditionGrade>",
          "quantity": 1,
          "unitCost": 0.0,
          "currency": "<currency>",
          "serialNumbers": [
            "<serialNumbers>"
          ],
          "imeiNumbers": [
            "<imeiNumbers>"
          ]
        }
      ]
    }
    ```
- Responses:
  - `200`: OK (`SupplierReceiptResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "receiptReference": "<receiptReference>",
      "supplierName": "<supplierName>",
      "invoiceReference": "<invoiceReference>",
      "warehouseId": "<uuid>",
      "totalUnits": 0,
      "deviceIds": [
        "<uuid>"
      ],
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/inventory/supplier-stock` to confirm the change.

#### 03 - Inventory Availability

##### GET `/api/v1/inventory/availability`

- Purpose: Availability for
- Example: A buyer views availability.
- Auth: Public (no token needed at gateway).
- Read-only.
- Query parameters:
  - `productIds` (array, required)
  - `storeId` (string, optional)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "catalogProductId": "<uuid>",
        "storeId": "<uuid>",
        "availableUnits": 0,
        "reservedUnits": 0,
        "totalTrackedUnits": 0,
        "serializedAvailableUnits": 0,
        "serializedReservedUnits": 0,
        "quantityOnHandUnits": 0,
        "quantityReservedUnits": 0,
        "quantityAvailableUnits": 0,
        "inventoryModel": "<inventoryModel>",
        "purchasable": false
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/inventory/availability` to confirm the change.

##### GET `/api/v1/inventory/availability/{catalogProductId}`

- Purpose: Availability
- Example: A buyer views availability.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `catalogProductId` (string, required): ID from a previous response.
- Query parameters:
  - `storeId` (string, optional)
- Responses:
  - `200`: OK (`AvailabilityResponse`)
  - Example success body for `200`:
    ```json
    {
      "catalogProductId": "<uuid>",
      "storeId": "<uuid>",
      "availableUnits": 0,
      "reservedUnits": 0,
      "totalTrackedUnits": 0,
      "serializedAvailableUnits": 0,
      "serializedReservedUnits": 0,
      "quantityOnHandUnits": 0,
      "quantityReservedUnits": 0,
      "quantityAvailableUnits": 0,
      "inventoryModel": "<inventoryModel>",
      "purchasable": false
    }
    ```
- Verify: After the write, call GET `/api/v1/inventory/availability/{catalogProductId}` or `/api/v1/inventory/availability` to confirm the change.

### Pricing, Promotions & Checkout Service (port 8085)

Base URL through the gateway: `http://localhost:8080`.
Direct service URL: `http://localhost:8085` (use this for `/internal/**` and webhooks).
Swagger UI: `http://localhost:8085/swagger-ui.html` or gateway group `pricing`.

#### 01 - Cart

##### DELETE `/api/v1/carts`

- Purpose: Clear cart
- Example: A buyer removes a cart item.
- Auth: Bearer JWT (Authorize). Protected.
- Destructive: yes. This deletes data.
- Responses:
  - `200`: OK (`CartResponse`)
  - Example success body for `200`:
    ```json
    {
      "cartId": "<uuid>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "brand": "<brand>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "currency": "<currency>",
          "quantity": 0,
          "lineTotal": 0.0
        }
      ],
      "itemCount": 0,
      "subtotal": 0.0,
      "currency": "<currency>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/carts` to confirm the change.

##### GET `/api/v1/carts`

- Purpose: Get cart
- Example: A buyer views the cart.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`CartResponse`)
  - Example success body for `200`:
    ```json
    {
      "cartId": "<uuid>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "brand": "<brand>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "currency": "<currency>",
          "quantity": 0,
          "lineTotal": 0.0
        }
      ],
      "itemCount": 0,
      "subtotal": 0.0,
      "currency": "<currency>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/carts` to confirm the change.

##### POST `/api/v1/carts/items`

- Purpose: Add item
- Example: A buyer creates a cart or adds an item.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`AddItemRequest`)
  - Fields:
    - `productId` (string, no) format=uuid
    - `quantity` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "productId": "<uuid>",
      "quantity": 0
    }
    ```
- Responses:
  - `200`: OK (`CartResponse`)
  - Example success body for `200`:
    ```json
    {
      "cartId": "<uuid>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "brand": "<brand>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "currency": "<currency>",
          "quantity": 0,
          "lineTotal": 0.0
        }
      ],
      "itemCount": 0,
      "subtotal": 0.0,
      "currency": "<currency>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/carts/items` to confirm the change.

##### DELETE `/api/v1/carts/items/{itemId}`

- Purpose: Remove item
- Example: A buyer removes a cart item.
- Auth: Bearer JWT (Authorize). Protected.
- Destructive: yes. This deletes data.
- Path parameters:
  - `itemId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`CartResponse`)
  - Example success body for `200`:
    ```json
    {
      "cartId": "<uuid>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "brand": "<brand>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "currency": "<currency>",
          "quantity": 0,
          "lineTotal": 0.0
        }
      ],
      "itemCount": 0,
      "subtotal": 0.0,
      "currency": "<currency>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/carts/items/{itemId}` or `/api/v1/carts/items` to confirm the change.

##### PATCH `/api/v1/carts/items/{itemId}`

- Purpose: Update item
- Example: A buyer updates the cart.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `itemId` (string, required): ID from a previous response.
- Request body: `application/json` (`UpdateItemRequest`)
  - Fields:
    - `quantity` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "quantity": 0
    }
    ```
- Responses:
  - `200`: OK (`CartResponse`)
  - Example success body for `200`:
    ```json
    {
      "cartId": "<uuid>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "brand": "<brand>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "currency": "<currency>",
          "quantity": 0,
          "lineTotal": 0.0
        }
      ],
      "itemCount": 0,
      "subtotal": 0.0,
      "currency": "<currency>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/carts/items/{itemId}` or `/api/v1/carts/items` to confirm the change.

##### POST `/api/v1/checkout/orders`

- Purpose: placeOrder
- Example: A buyer creates an order.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Header parameters:
  - `Idempotency-Key` (string) 
- Request body: `application/json` (`CheckoutRequest`)
  - Fields:
    - `shippingAddress` (ShippingAddress, no)
    - `shippingAddress.fullName` (string, no)
    - `shippingAddress.phone` (string, no)
    - `shippingAddress.line1` (string, no)
    - `shippingAddress.line2` (string, no)
    - `shippingAddress.city` (string, no)
    - `shippingAddress.state` (string, no)
    - `shippingAddress.pincode` (string, no)
    - `couponCode` (string, no)
    - `fulfillmentMode` (string, no)
    - `storeId` (string, no) format=uuid
    - `paymentMethod` (string, no)
    - `pickupContactName` (string, no)
    - `pickupContactPhone` (string, no)
  - Sample request body:
    ```json
    {
      "shippingAddress": {
        "fullName": "<fullName>",
        "phone": "<phone>",
        "line1": "<line1>",
        "line2": "<line2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>"
      },
      "couponCode": "<couponCode>",
      "fulfillmentMode": "<fulfillmentMode>",
      "storeId": "<uuid>",
      "paymentMethod": "<paymentMethod>",
      "pickupContactName": "<pickupContactName>",
      "pickupContactPhone": "<pickupContactPhone>"
    }
    ```
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/checkout/orders` to confirm the change.

##### GET `/api/v1/checkout/preview`

- Purpose: Preview
- Example: A buyer views preview.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `couponCode` (string, optional)
  - `fulfillmentMode` (string, optional)
  - `storeId` (string, optional)
  - `state` (string, optional)
  - `city` (string, optional)
  - `pincode` (string, optional)
- Responses:
  - `200`: OK (`CheckoutPreviewResponse`)
  - Example success body for `200`:
    ```json
    {
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "brand": "<brand>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "currency": "<currency>",
          "quantity": 0,
          "lineTotal": 0.0
        }
      ],
      "itemCount": 0,
      "subtotal": 0.0,
      "shippingFee": 0.0,
      "total": 0.0,
      "currency": "<currency>",
      "discountAmount": 0.0,
      "couponDiscountAmount": 0.0,
      "taxAmount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "couponCode": "<couponCode>",
      "fulfillmentMode": "<fulfillmentMode>",
      "shippingZoneName": "<shippingZoneName>",
      "etaMinDays": 0,
      "etaMaxDays": 0
    }
    ```
- Verify: After the write, call GET `/api/v1/checkout/preview` to confirm the change.

#### 02 - Internal Promotion

##### GET `/internal/v1/promotions/offers`

- Purpose: listOffers
- Example: An internal service views promotions.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {}
    ]
    ```
- Verify: After the write, call GET `/internal/v1/promotions/offers` to confirm the change.

##### POST `/internal/v1/promotions/offers/{id}/active`

- Purpose: setOfferActive
- Example: An internal service creates a promotion.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/promotions/offers/{id}/active` or `/internal/v1/promotions/offers/{id}` to confirm the change.

#### 03 - Pricing

##### GET `/api/v1/admin/pricing/gst-configuration`

- Purpose: Get gst
- Example: An admin views gst configuration.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`GstRegistrationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "legalBusinessName": "<legalBusinessName>",
      "businessAddress": "<businessAddress>",
      "gstin": "<gstin>",
      "state": "<state>",
      "stateCode": "<stateCode>",
      "invoiceSeriesPrefix": "<invoiceSeriesPrefix>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/pricing/gst-configuration` to confirm the change.

##### PUT `/api/v1/admin/pricing/gst-configuration`

- Purpose: Save gst
- Example: An admin updates gst configuration.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Request body: `application/json` (`GstRegistrationRequest`)
  - Fields:
    - `legalBusinessName` (string, no)
    - `businessAddress` (string, no)
    - `gstin` (string, no)
    - `state` (string, no)
    - `stateCode` (string, no)
    - `invoiceSeriesPrefix` (string, no)
  - Sample request body:
    ```json
    {
      "legalBusinessName": "<legalBusinessName>",
      "businessAddress": "<businessAddress>",
      "gstin": "<gstin>",
      "state": "<state>",
      "stateCode": "<stateCode>",
      "invoiceSeriesPrefix": "<invoiceSeriesPrefix>"
    }
    ```
- Responses:
  - `200`: OK (`GstRegistrationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "legalBusinessName": "<legalBusinessName>",
      "businessAddress": "<businessAddress>",
      "gstin": "<gstin>",
      "state": "<state>",
      "stateCode": "<stateCode>",
      "invoiceSeriesPrefix": "<invoiceSeriesPrefix>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/pricing/gst-configuration` to confirm the change.

##### GET `/api/v1/admin/pricing/shipping-rates`

- Purpose: List rates
- Example: An admin views shipping settings.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `zoneId` (string, optional)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "zoneId": "<uuid>",
        "rateType": "<rateType>",
        "courierProvider": "<courierProvider>",
        "baseRate": 0.0,
        "freeShippingThreshold": 0.0,
        "subsidyType": "<subsidyType>",
        "subsidyValue": 0.0,
        "etaMinDays": 0,
        "etaMaxDays": 0,
        "active": false,
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/pricing/shipping-rates` to confirm the change.

##### POST `/api/v1/admin/pricing/shipping-rates`

- Purpose: Create rate
- Example: An admin creates a shipping setting.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`ShippingRateRequest`)
  - Fields:
    - `zoneId` (string, no) format=uuid
    - `rateType` (string, no)
    - `courierProvider` (string, no)
    - `baseRate` (number, no)
    - `freeShippingThreshold` (number, no)
    - `subsidyType` (string, no)
    - `subsidyValue` (number, no)
    - `etaMinDays` (integer, no) format=int32
    - `etaMaxDays` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "zoneId": "<uuid>",
      "rateType": "<rateType>",
      "courierProvider": "<courierProvider>",
      "baseRate": 0.0,
      "freeShippingThreshold": 0.0,
      "subsidyType": "<subsidyType>",
      "subsidyValue": 0.0,
      "etaMinDays": 0,
      "etaMaxDays": 0
    }
    ```
- Responses:
  - `200`: OK (`ShippingRateResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "zoneId": "<uuid>",
      "rateType": "<rateType>",
      "courierProvider": "<courierProvider>",
      "baseRate": 0.0,
      "freeShippingThreshold": 0.0,
      "subsidyType": "<subsidyType>",
      "subsidyValue": 0.0,
      "etaMinDays": 0,
      "etaMaxDays": 0,
      "active": false,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/pricing/shipping-rates` to confirm the change.

##### GET `/api/v1/admin/pricing/shipping-zones`

- Purpose: List zones
- Example: An admin views shipping settings.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "name": "<name>",
        "country": "<country>",
        "state": "<state>",
        "city": "<city>",
        "pincodePrefix": "<pincodePrefix>",
        "active": false
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/pricing/shipping-zones` to confirm the change.

##### POST `/api/v1/admin/pricing/shipping-zones`

- Purpose: Create zone
- Example: An admin creates a shipping setting.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`ShippingZoneRequest`)
  - Fields:
    - `name` (string, no)
    - `country` (string, no)
    - `state` (string, no)
    - `city` (string, no)
    - `pincodePrefix` (string, no)
  - Sample request body:
    ```json
    {
      "name": "<name>",
      "country": "<country>",
      "state": "<state>",
      "city": "<city>",
      "pincodePrefix": "<pincodePrefix>"
    }
    ```
- Responses:
  - `200`: OK (`ShippingZoneResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "name": "<name>",
      "country": "<country>",
      "state": "<state>",
      "city": "<city>",
      "pincodePrefix": "<pincodePrefix>",
      "active": false
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/pricing/shipping-zones` to confirm the change.

##### GET `/api/v1/admin/pricing/tax-configurations`

- Purpose: List tax
- Example: An admin views tax configurations.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "categoryId": "<uuid>",
        "productId": "<uuid>",
        "hsnSac": "<hsnSac>",
        "gstRate": 0.0,
        "active": false,
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/pricing/tax-configurations` to confirm the change.

##### POST `/api/v1/admin/pricing/tax-configurations`

- Purpose: Save tax
- Example: An admin creates or submits tax configurations.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`TaxConfigurationRequest`)
  - Fields:
    - `categoryId` (string, no) format=uuid
    - `productId` (string, no) format=uuid
    - `hsnSac` (string, no)
    - `gstRate` (number, no)
  - Sample request body:
    ```json
    {
      "categoryId": "<uuid>",
      "productId": "<uuid>",
      "hsnSac": "<hsnSac>",
      "gstRate": 0.0
    }
    ```
- Responses:
  - `200`: OK (`TaxConfigurationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "productId": "<uuid>",
      "hsnSac": "<hsnSac>",
      "gstRate": 0.0,
      "active": false,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/pricing/tax-configurations` to confirm the change.

##### PATCH `/api/v1/admin/pricing/tax-configurations/{id}/active`

- Purpose: Set tax active
- Example: An admin updates active.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`TaxConfigurationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "productId": "<uuid>",
      "hsnSac": "<hsnSac>",
      "gstRate": 0.0,
      "active": false,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/pricing/tax-configurations/{id}/active` or `/api/v1/admin/pricing/tax-configurations/{id}` to confirm the change.

##### GET `/api/v1/admin/promotions/coupons`

- Purpose: List coupons
- Example: An admin views promotions.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "code": "<code>",
        "description": "<description>",
        "discountType": "<discountType>",
        "discountValue": 0.0,
        "minOrderAmount": 0.0,
        "maxDiscountAmount": 0.0,
        "applicableProductId": "<uuid>",
        "applicableCategoryId": "<uuid>",
        "startsAt": "<date-time>",
        "endsAt": "<date-time>",
        "usageLimit": 0,
        "perUserLimit": 0,
        "active": false,
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/promotions/coupons` to confirm the change.

##### POST `/api/v1/admin/promotions/coupons`

- Purpose: Create coupon
- Example: An admin creates a promotion.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`CouponRequest`)
  - Fields:
    - `code` (string, no)
    - `description` (string, no)
    - `discountType` (string, no)
    - `discountValue` (number, no)
    - `minOrderAmount` (number, no)
    - `maxDiscountAmount` (number, no)
    - `applicableProductId` (string, no) format=uuid
    - `applicableCategoryId` (string, no) format=uuid
    - `startsAt` (string, no)
    - `endsAt` (string, no)
    - `usageLimit` (integer, no) format=int32
    - `perUserLimit` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "code": "<code>",
      "description": "<description>",
      "discountType": "<discountType>",
      "discountValue": 0.0,
      "minOrderAmount": 0.0,
      "maxDiscountAmount": 0.0,
      "applicableProductId": "<uuid>",
      "applicableCategoryId": "<uuid>",
      "startsAt": "<startsAt>",
      "endsAt": "<endsAt>",
      "usageLimit": 0,
      "perUserLimit": 0
    }
    ```
- Responses:
  - `200`: OK (`CouponResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "description": "<description>",
      "discountType": "<discountType>",
      "discountValue": 0.0,
      "minOrderAmount": 0.0,
      "maxDiscountAmount": 0.0,
      "applicableProductId": "<uuid>",
      "applicableCategoryId": "<uuid>",
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "usageLimit": 0,
      "perUserLimit": 0,
      "active": false,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/promotions/coupons` to confirm the change.

##### PATCH `/api/v1/admin/promotions/coupons/{id}/active`

- Purpose: Set coupon active
- Example: An admin manages promotions.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`CouponResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "description": "<description>",
      "discountType": "<discountType>",
      "discountValue": 0.0,
      "minOrderAmount": 0.0,
      "maxDiscountAmount": 0.0,
      "applicableProductId": "<uuid>",
      "applicableCategoryId": "<uuid>",
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "usageLimit": 0,
      "perUserLimit": 0,
      "active": false,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/promotions/coupons/{id}/active` or `/api/v1/admin/promotions/coupons/{id}` to confirm the change.

##### GET `/api/v1/admin/promotions/rules`

- Purpose: List promotions
- Example: An admin views promotions.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "name": "<name>",
        "applicableProductId": "<uuid>",
        "applicableCategoryId": "<uuid>",
        "discountType": "<discountType>",
        "discountValue": 0.0,
        "minQuantity": 0,
        "maxDiscountAmount": 0.0,
        "startsAt": "<date-time>",
        "endsAt": "<date-time>",
        "priority": 0,
        "active": false,
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/promotions/rules` to confirm the change.

##### POST `/api/v1/admin/promotions/rules`

- Purpose: Create promotion
- Example: An admin creates a promotion.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`PromotionRequest`)
  - Fields:
    - `name` (string, no)
    - `applicableProductId` (string, no) format=uuid
    - `applicableCategoryId` (string, no) format=uuid
    - `discountType` (string, no)
    - `discountValue` (number, no)
    - `minQuantity` (integer, no) format=int32
    - `maxDiscountAmount` (number, no)
    - `startsAt` (string, no)
    - `endsAt` (string, no)
    - `priority` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "name": "<name>",
      "applicableProductId": "<uuid>",
      "applicableCategoryId": "<uuid>",
      "discountType": "<discountType>",
      "discountValue": 0.0,
      "minQuantity": 0,
      "maxDiscountAmount": 0.0,
      "startsAt": "<startsAt>",
      "endsAt": "<endsAt>",
      "priority": 0
    }
    ```
- Responses:
  - `200`: OK (`PromotionResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "name": "<name>",
      "applicableProductId": "<uuid>",
      "applicableCategoryId": "<uuid>",
      "discountType": "<discountType>",
      "discountValue": 0.0,
      "minQuantity": 0,
      "maxDiscountAmount": 0.0,
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "priority": 0,
      "active": false,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/promotions/rules` to confirm the change.

##### PATCH `/api/v1/admin/promotions/rules/{id}/active`

- Purpose: Set promotion active
- Example: An admin manages promotions.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`PromotionResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "name": "<name>",
      "applicableProductId": "<uuid>",
      "applicableCategoryId": "<uuid>",
      "discountType": "<discountType>",
      "discountValue": 0.0,
      "minQuantity": 0,
      "maxDiscountAmount": 0.0,
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "priority": 0,
      "active": false,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/promotions/rules/{id}/active` or `/api/v1/admin/promotions/rules/{id}` to confirm the change.

##### GET `/api/v1/internal/v1/pricing/gst-configuration`

- Purpose: Internal gst
- Example: A buyer views gst configuration.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`GstRegistrationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "legalBusinessName": "<legalBusinessName>",
      "businessAddress": "<businessAddress>",
      "gstin": "<gstin>",
      "state": "<state>",
      "stateCode": "<stateCode>",
      "invoiceSeriesPrefix": "<invoiceSeriesPrefix>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/internal/v1/pricing/gst-configuration` to confirm the change.

##### GET `/api/v1/internal/v1/pricing/tax-configurations`

- Purpose: Internal tax
- Example: A buyer views tax configurations.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "categoryId": "<uuid>",
        "productId": "<uuid>",
        "hsnSac": "<hsnSac>",
        "gstRate": 0.0,
        "active": false,
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/internal/v1/pricing/tax-configurations` to confirm the change.

##### GET `/api/v1/pricing/gst-configuration`

- Purpose: Public gst
- Example: A buyer views gst configuration.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`GstRegistrationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "legalBusinessName": "<legalBusinessName>",
      "businessAddress": "<businessAddress>",
      "gstin": "<gstin>",
      "state": "<state>",
      "stateCode": "<stateCode>",
      "invoiceSeriesPrefix": "<invoiceSeriesPrefix>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/pricing/gst-configuration` to confirm the change.

##### POST `/api/v1/pricing/shipping/quote`

- Purpose: quoteShipping
- Example: A buyer creates a shipping setting.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`ShippingQuoteRequest`)
  - Fields:
    - `pincode` (string, no)
    - `city` (string, no)
    - `state` (string, no)
    - `subtotal` (number, no)
  - Sample request body:
    ```json
    {
      "pincode": "<pincode>",
      "city": "<city>",
      "state": "<state>",
      "subtotal": 0.0
    }
    ```
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/pricing/shipping/quote` to confirm the change.

### Order Management & Fulfillment Service (port 8086)

Base URL through the gateway: `http://localhost:8080`.
Direct service URL: `http://localhost:8086` (use this for `/internal/**` and webhooks).
Swagger UI: `http://localhost:8086/swagger-ui.html` or gateway group `order`.

#### 01 - Admin Order

##### GET `/api/v1/admin/orders`

- Purpose: List
- Example: An admin views orders.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `query` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK (`PageResponseOrderSummary`)
- Verify: After the write, call GET `/api/v1/admin/orders` to confirm the change.

##### GET `/api/v1/admin/orders/{id}`

- Purpose: Get
- Example: An admin views orders.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`OrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "subtotal": 0.0,
      "shippingFee": 0.0,
      "total": 0.0,
      "currency": "<currency>",
      "reservationReference": "<reservationReference>",
      "shippingAddress": {
        "fullName": "<fullName>",
        "phone": "<phone>",
        "line1": "<line1>",
        "line2": "<line2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>"
      },
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "quantity": 0,
          "lineTotal": 0.0,
          "category": "<category>"
        }
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "note": "<note>",
          "occurredAt": "<date-time>"
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "discountAmount": 0.0,
      "couponDiscountAmount": 0.0,
      "taxAmount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "couponCode": "<couponCode>",
      "fulfillmentMode": "<fulfillmentMode>",
      "storeId": "<uuid>",
      "paymentStatus": "<paymentStatus>",
      "refundStatus": "<refundStatus>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/orders/{id}` or `/api/v1/admin/orders` to confirm the change.

##### POST `/api/v1/admin/orders/{id}/status`

- Purpose: Update status
- Example: An admin creates an order.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`UpdateStatusRequest`)
  - Fields:
    - `targetStatus` (string, no)
    - `note` (string, no)
  - Sample request body:
    ```json
    {
      "targetStatus": "<targetStatus>",
      "note": "<note>"
    }
    ```
- Responses:
  - `200`: OK (`OrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "subtotal": 0.0,
      "shippingFee": 0.0,
      "total": 0.0,
      "currency": "<currency>",
      "reservationReference": "<reservationReference>",
      "shippingAddress": {
        "fullName": "<fullName>",
        "phone": "<phone>",
        "line1": "<line1>",
        "line2": "<line2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>"
      },
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "quantity": 0,
          "lineTotal": 0.0,
          "category": "<category>"
        }
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "note": "<note>",
          "occurredAt": "<date-time>"
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "discountAmount": 0.0,
      "couponDiscountAmount": 0.0,
      "taxAmount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "couponCode": "<couponCode>",
      "fulfillmentMode": "<fulfillmentMode>",
      "storeId": "<uuid>",
      "paymentStatus": "<paymentStatus>",
      "refundStatus": "<refundStatus>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/orders/{id}/status` or `/api/v1/admin/orders/{id}` to confirm the change.

#### 02 - Fulfillment

##### GET `/api/v1/admin/gst/reports/summary`

- Purpose: gstReport
- Example: An admin views summary.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `from` (string, optional)
  - `to` (string, optional)
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/gst/reports/summary` to confirm the change.

##### GET `/api/v1/admin/invoices`

- Purpose: listInvoices
- Example: An admin downloads an invoice.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/invoices` to confirm the change.

##### GET `/api/v1/admin/invoices/{invoiceId}`

- Purpose: Get invoice
- Example: An admin downloads an invoice.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `invoiceId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`InvoiceResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "invoiceNumber": "<invoiceNumber>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "invoiceDate": "<date>",
      "status": "<status>",
      "legalBusinessName": "<legalBusinessName>",
      "businessAddress": "<businessAddress>",
      "gstin": "<gstin>",
      "sellerState": "<sellerState>",
      "buyerName": "<buyerName>",
      "buyerPhone": "<buyerPhone>",
      "deliveryLine1": "<deliveryLine1>",
      "deliveryLine2": "<deliveryLine2>",
      "deliveryCity": "<deliveryCity>",
      "deliveryState": "<deliveryState>",
      "deliveryPincode": "<deliveryPincode>",
      "subtotal": 0.0,
      "discountAmount": 0.0,
      "taxableValue": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "shippingFee": 0.0,
      "finalPayable": 0.0,
      "currency": "<currency>",
      "issuedBy": "<uuid>",
      "createdAt": "<date-time>",
      "cancelledAt": "<date-time>",
      "cancellationReason": "<cancellationReason>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/invoices/{invoiceId}` or `/api/v1/admin/invoices` to confirm the change.

##### POST `/api/v1/admin/invoices/{invoiceId}/cancel`

- Purpose: Cancel invoice
- Example: An admin downloads an invoice.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `invoiceId` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`InvoiceResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "invoiceNumber": "<invoiceNumber>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "invoiceDate": "<date>",
      "status": "<status>",
      "legalBusinessName": "<legalBusinessName>",
      "businessAddress": "<businessAddress>",
      "gstin": "<gstin>",
      "sellerState": "<sellerState>",
      "buyerName": "<buyerName>",
      "buyerPhone": "<buyerPhone>",
      "deliveryLine1": "<deliveryLine1>",
      "deliveryLine2": "<deliveryLine2>",
      "deliveryCity": "<deliveryCity>",
      "deliveryState": "<deliveryState>",
      "deliveryPincode": "<deliveryPincode>",
      "subtotal": 0.0,
      "discountAmount": 0.0,
      "taxableValue": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "shippingFee": 0.0,
      "finalPayable": 0.0,
      "currency": "<currency>",
      "issuedBy": "<uuid>",
      "createdAt": "<date-time>",
      "cancelledAt": "<date-time>",
      "cancellationReason": "<cancellationReason>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/invoices/{invoiceId}/cancel` or `/api/v1/admin/invoices/{invoiceId}` to confirm the change.

##### POST `/api/v1/admin/invoices/{invoiceId}/credit-notes`

- Purpose: creditNote
- Example: An admin downloads an invoice.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `invoiceId` (string, required): ID from a previous response.
- Request body: `application/json` (`NoteRequest`)
  - Fields:
    - `amount` (number, no)
    - `cgstAmount` (number, no)
    - `sgstAmount` (number, no)
    - `igstAmount` (number, no)
    - `reason` (string, no)
  - Sample request body:
    ```json
    {
      "amount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "reason": "<reason>"
    }
    ```
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/invoices/{invoiceId}/credit-notes` or `/api/v1/admin/invoices/{invoiceId}` to confirm the change.

##### POST `/api/v1/admin/invoices/{invoiceId}/debit-notes`

- Purpose: debitNote
- Example: An admin downloads an invoice.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `invoiceId` (string, required): ID from a previous response.
- Request body: `application/json` (`NoteRequest`)
  - Fields:
    - `amount` (number, no)
    - `cgstAmount` (number, no)
    - `sgstAmount` (number, no)
    - `igstAmount` (number, no)
    - `reason` (string, no)
  - Sample request body:
    ```json
    {
      "amount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "reason": "<reason>"
    }
    ```
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/invoices/{invoiceId}/debit-notes` or `/api/v1/admin/invoices/{invoiceId}` to confirm the change.

##### POST `/api/v1/admin/orders/cancellations/{cancellationId}/refund`

- Purpose: Retry refund
- Example: An admin creates an order.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `cancellationId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`CancellationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "cancellationReference": "<cancellationReference>",
      "orderId": "<uuid>",
      "cancellationType": "<cancellationType>",
      "reason": "<reason>",
      "refundAmount": 0.0,
      "status": "<status>",
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/orders/cancellations/{cancellationId}/refund` or `/api/v1/admin/orders/cancellations/{cancellationId}` to confirm the change.

##### POST `/api/v1/admin/orders/shipments/{shipmentId}/status`

- Purpose: Update shipment
- Example: An admin records a shipment.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `shipmentId` (string, required): ID from a previous response.
- Request body: `application/json` (`UpdateShipmentRequest`)
  - Fields:
    - `status` (string, no)
    - `courierProvider` (string, no)
    - `trackingNumber` (string, no)
    - `trackingUrl` (string, no)
    - `manualTrackingNote` (string, no)
  - Sample request body:
    ```json
    {
      "status": "<status>",
      "courierProvider": "<courierProvider>",
      "trackingNumber": "<trackingNumber>",
      "trackingUrl": "<trackingUrl>",
      "manualTrackingNote": "<manualTrackingNote>"
    }
    ```
- Responses:
  - `200`: OK (`ShipmentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "shipmentReference": "<shipmentReference>",
      "orderId": "<uuid>",
      "storeId": "<uuid>",
      "fulfillmentType": "<fulfillmentType>",
      "status": "<status>",
      "courierProvider": "<courierProvider>",
      "trackingNumber": "<trackingNumber>",
      "shippingFee": 0.0,
      "subsidyAmount": 0.0,
      "trackingUrl": "<trackingUrl>",
      "manualTrackingNote": "<manualTrackingNote>",
      "shippedAt": "<date-time>",
      "deliveredAt": "<date-time>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/orders/shipments/{shipmentId}/status` or `/api/v1/admin/orders/shipments/{shipmentId}` to confirm the change.

##### POST `/api/v1/admin/orders/{orderId}/cancel-items`

- Purpose: Cancel items admin
- Example: An admin creates an order.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `orderId` (string, required): ID from a previous response.
- Request body: `application/json` (`CancelItemsRequest`)
  - Fields:
    - `reason` (string, no)
    - `items` (array, no)
    - `items[].orderItemId` (string, no) format=uuid
    - `items[].quantity` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "reason": "<reason>",
      "items": [
        {
          "orderItemId": "<uuid>",
          "quantity": 0
        }
      ]
    }
    ```
- Responses:
  - `200`: OK (`CancellationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "cancellationReference": "<cancellationReference>",
      "orderId": "<uuid>",
      "cancellationType": "<cancellationType>",
      "reason": "<reason>",
      "refundAmount": 0.0,
      "status": "<status>",
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/orders/{orderId}/cancel-items` or `/api/v1/admin/orders/{orderId}` to confirm the change.

##### GET `/api/v1/admin/orders/{orderId}/cancellations`

- Purpose: Cancellations
- Example: An admin views orders.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `orderId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "cancellationReference": "<cancellationReference>",
        "orderId": "<uuid>",
        "cancellationType": "<cancellationType>",
        "reason": "<reason>",
        "refundAmount": 0.0,
        "status": "<status>",
        "createdBy": "<uuid>",
        "createdAt": "<date-time>",
        "items": [
          {}
        ]
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/orders/{orderId}/cancellations` or `/api/v1/admin/orders/{orderId}` to confirm the change.

##### GET `/api/v1/admin/orders/{orderId}/invoice`

- Purpose: Admin invoice
- Example: An admin downloads an invoice.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `orderId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`InvoiceResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "invoiceNumber": "<invoiceNumber>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "invoiceDate": "<date>",
      "status": "<status>",
      "legalBusinessName": "<legalBusinessName>",
      "businessAddress": "<businessAddress>",
      "gstin": "<gstin>",
      "sellerState": "<sellerState>",
      "buyerName": "<buyerName>",
      "buyerPhone": "<buyerPhone>",
      "deliveryLine1": "<deliveryLine1>",
      "deliveryLine2": "<deliveryLine2>",
      "deliveryCity": "<deliveryCity>",
      "deliveryState": "<deliveryState>",
      "deliveryPincode": "<deliveryPincode>",
      "subtotal": 0.0,
      "discountAmount": 0.0,
      "taxableValue": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "shippingFee": 0.0,
      "finalPayable": 0.0,
      "currency": "<currency>",
      "issuedBy": "<uuid>",
      "createdAt": "<date-time>",
      "cancelledAt": "<date-time>",
      "cancellationReason": "<cancellationReason>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/orders/{orderId}/invoice` or `/api/v1/admin/orders/{orderId}` to confirm the change.

##### POST `/api/v1/admin/orders/{orderId}/invoice`

- Purpose: Issue invoice
- Example: An admin downloads an invoice.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `orderId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`InvoiceResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "invoiceNumber": "<invoiceNumber>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "invoiceDate": "<date>",
      "status": "<status>",
      "legalBusinessName": "<legalBusinessName>",
      "businessAddress": "<businessAddress>",
      "gstin": "<gstin>",
      "sellerState": "<sellerState>",
      "buyerName": "<buyerName>",
      "buyerPhone": "<buyerPhone>",
      "deliveryLine1": "<deliveryLine1>",
      "deliveryLine2": "<deliveryLine2>",
      "deliveryCity": "<deliveryCity>",
      "deliveryState": "<deliveryState>",
      "deliveryPincode": "<deliveryPincode>",
      "subtotal": 0.0,
      "discountAmount": 0.0,
      "taxableValue": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "shippingFee": 0.0,
      "finalPayable": 0.0,
      "currency": "<currency>",
      "issuedBy": "<uuid>",
      "createdAt": "<date-time>",
      "cancelledAt": "<date-time>",
      "cancellationReason": "<cancellationReason>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/orders/{orderId}/invoice` or `/api/v1/admin/orders/{orderId}` to confirm the change.

##### GET `/api/v1/admin/orders/{orderId}/shipments`

- Purpose: Admin shipments
- Example: An admin views shipments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `orderId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "shipmentReference": "<shipmentReference>",
        "orderId": "<uuid>",
        "storeId": "<uuid>",
        "fulfillmentType": "<fulfillmentType>",
        "status": "<status>",
        "courierProvider": "<courierProvider>",
        "trackingNumber": "<trackingNumber>",
        "shippingFee": 0.0,
        "subsidyAmount": 0.0,
        "trackingUrl": "<trackingUrl>",
        "manualTrackingNote": "<manualTrackingNote>",
        "shippedAt": "<date-time>",
        "deliveredAt": "<date-time>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "items": [
          {}
        ]
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/orders/{orderId}/shipments` or `/api/v1/admin/orders/{orderId}` to confirm the change.

##### POST `/api/v1/admin/orders/{orderId}/shipments`

- Purpose: Create shipment
- Example: An admin records a shipment.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `orderId` (string, required): ID from a previous response.
- Request body: `application/json` (`CreateShipmentRequest`)
  - Fields:
    - `storeId` (string, no) format=uuid
    - `fulfillmentType` (string, no)
    - `courierProvider` (string, no)
    - `trackingNumber` (string, no)
    - `shippingFee` (number, no)
    - `subsidyAmount` (number, no)
    - `items` (array, no)
    - `items[].orderItemId` (string, no) format=uuid
    - `items[].quantity` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "storeId": "<uuid>",
      "fulfillmentType": "<fulfillmentType>",
      "courierProvider": "<courierProvider>",
      "trackingNumber": "<trackingNumber>",
      "shippingFee": 0.0,
      "subsidyAmount": 0.0,
      "items": [
        {
          "orderItemId": "<uuid>",
          "quantity": 0
        }
      ]
    }
    ```
- Responses:
  - `200`: OK (`ShipmentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "shipmentReference": "<shipmentReference>",
      "orderId": "<uuid>",
      "storeId": "<uuid>",
      "fulfillmentType": "<fulfillmentType>",
      "status": "<status>",
      "courierProvider": "<courierProvider>",
      "trackingNumber": "<trackingNumber>",
      "shippingFee": 0.0,
      "subsidyAmount": 0.0,
      "trackingUrl": "<trackingUrl>",
      "manualTrackingNote": "<manualTrackingNote>",
      "shippedAt": "<date-time>",
      "deliveredAt": "<date-time>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/orders/{orderId}/shipments` or `/api/v1/admin/orders/{orderId}` to confirm the change.

##### POST `/api/v1/orders/{orderId}/cancel-items`

- Purpose: Cancel items own
- Example: A buyer creates an order.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `orderId` (string, required): ID from a previous response.
- Request body: `application/json` (`CancelItemsRequest`)
  - Fields:
    - `reason` (string, no)
    - `items` (array, no)
    - `items[].orderItemId` (string, no) format=uuid
    - `items[].quantity` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "reason": "<reason>",
      "items": [
        {
          "orderItemId": "<uuid>",
          "quantity": 0
        }
      ]
    }
    ```
- Responses:
  - `200`: OK (`CancellationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "cancellationReference": "<cancellationReference>",
      "orderId": "<uuid>",
      "cancellationType": "<cancellationType>",
      "reason": "<reason>",
      "refundAmount": 0.0,
      "status": "<status>",
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/orders/{orderId}/cancel-items` or `/api/v1/orders/{orderId}` to confirm the change.

##### GET `/api/v1/orders/{orderId}/invoice`

- Purpose: Own invoice
- Example: A buyer downloads an invoice.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `orderId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`InvoiceResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "invoiceNumber": "<invoiceNumber>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "invoiceDate": "<date>",
      "status": "<status>",
      "legalBusinessName": "<legalBusinessName>",
      "businessAddress": "<businessAddress>",
      "gstin": "<gstin>",
      "sellerState": "<sellerState>",
      "buyerName": "<buyerName>",
      "buyerPhone": "<buyerPhone>",
      "deliveryLine1": "<deliveryLine1>",
      "deliveryLine2": "<deliveryLine2>",
      "deliveryCity": "<deliveryCity>",
      "deliveryState": "<deliveryState>",
      "deliveryPincode": "<deliveryPincode>",
      "subtotal": 0.0,
      "discountAmount": 0.0,
      "taxableValue": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "shippingFee": 0.0,
      "finalPayable": 0.0,
      "currency": "<currency>",
      "issuedBy": "<uuid>",
      "createdAt": "<date-time>",
      "cancelledAt": "<date-time>",
      "cancellationReason": "<cancellationReason>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/orders/{orderId}/invoice` or `/api/v1/orders/{orderId}` to confirm the change.

##### GET `/api/v1/orders/{orderId}/shipments`

- Purpose: Own shipments
- Example: A buyer views shipments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `orderId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "shipmentReference": "<shipmentReference>",
        "orderId": "<uuid>",
        "storeId": "<uuid>",
        "fulfillmentType": "<fulfillmentType>",
        "status": "<status>",
        "courierProvider": "<courierProvider>",
        "trackingNumber": "<trackingNumber>",
        "shippingFee": 0.0,
        "subsidyAmount": 0.0,
        "trackingUrl": "<trackingUrl>",
        "manualTrackingNote": "<manualTrackingNote>",
        "shippedAt": "<date-time>",
        "deliveredAt": "<date-time>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "items": [
          {}
        ]
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/orders/{orderId}/shipments` or `/api/v1/orders/{orderId}` to confirm the change.

#### 03 - Internal Gst Report

##### GET `/internal/v1/gst/reports/summary`

- Purpose: summary
- Example: An internal service views summary.
- Auth: Public (no token needed at gateway).
- Read-only.
- Query parameters:
  - `from` (string, optional)
  - `to` (string, optional)
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/gst/reports/summary` to confirm the change.

#### 04 - Internal Order

##### POST `/internal/v1/orders`

- Purpose: Create
- Example: An internal service creates an order.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Header parameters:
  - `X-Internal-Token` (string) 
  - `Idempotency-Key` (string) 
- Request body: `application/json` (`CreateOrderRequest`)
  - Fields:
    - `userId` (string, no) format=uuid
    - `reservationReference` (string, no)
    - `items` (array, no)
    - `items[].productId` (string, no) format=uuid
    - `items[].sku` (string, no)
    - `items[].name` (string, no)
    - `items[].imageUrl` (string, no)
    - `items[].productType` (string, no)
    - `items[].unitPrice` (number, no)
    - `items[].quantity` (integer, no) format=int32
    - `items[].lineTotal` (number, no)
    - `items[].hsnSac` (string, no)
    - `items[].gstRate` (number, no)
    - `items[].category` (string, no)
    - `subtotal` (number, no)
    - `shippingFee` (number, no)
    - `total` (number, no)
    - `currency` (string, no)
    - `shippingAddress` (ShippingAddress, no)
    - `shippingAddress.fullName` (string, no)
    - `shippingAddress.phone` (string, no)
    - `shippingAddress.line1` (string, no)
    - `shippingAddress.line2` (string, no)
    - `shippingAddress.city` (string, no)
    - `shippingAddress.state` (string, no)
    - `shippingAddress.pincode` (string, no)
    - `discountAmount` (number, no)
    - `couponDiscountAmount` (number, no)
    - `taxAmount` (number, no)
    - `cgstAmount` (number, no)
    - `sgstAmount` (number, no)
    - `igstAmount` (number, no)
    - `couponCode` (string, no)
    - `fulfillmentMode` (string, no)
    - `storeId` (string, no) format=uuid
  - Sample request body:
    ```json
    {
      "userId": "<uuid>",
      "reservationReference": "<reservationReference>",
      "items": [
        {
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "quantity": 0,
          "lineTotal": 0.0,
          "hsnSac": "<hsnSac>",
          "gstRate": 0.0,
          "category": "<category>"
        }
      ],
      "subtotal": 0.0,
      "shippingFee": 0.0,
      "total": 0.0,
      "currency": "<currency>",
      "shippingAddress": {
        "fullName": "<fullName>",
        "phone": "<phone>",
        "line1": "<line1>",
        "line2": "<line2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>"
      },
      "discountAmount": 0.0,
      "couponDiscountAmount": 0.0,
      "taxAmount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "couponCode": "<couponCode>",
      "fulfillmentMode": "<fulfillmentMode>",
      "storeId": "<uuid>"
    }
    ```
- Responses:
  - `200`: OK (`OrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "subtotal": 0.0,
      "shippingFee": 0.0,
      "total": 0.0,
      "currency": "<currency>",
      "reservationReference": "<reservationReference>",
      "shippingAddress": {
        "fullName": "<fullName>",
        "phone": "<phone>",
        "line1": "<line1>",
        "line2": "<line2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>"
      },
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "quantity": 0,
          "lineTotal": 0.0,
          "category": "<category>"
        }
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "note": "<note>",
          "occurredAt": "<date-time>"
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "discountAmount": 0.0,
      "couponDiscountAmount": 0.0,
      "taxAmount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "couponCode": "<couponCode>",
      "fulfillmentMode": "<fulfillmentMode>",
      "storeId": "<uuid>",
      "paymentStatus": "<paymentStatus>",
      "refundStatus": "<refundStatus>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/orders` to confirm the change.

##### GET `/internal/v1/orders/stats`

- Purpose: stats
- Example: An internal service views statistics.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/orders/stats` to confirm the change.

##### GET `/internal/v1/orders/{id}`

- Purpose: Get
- Example: An internal service views orders.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`OrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "subtotal": 0.0,
      "shippingFee": 0.0,
      "total": 0.0,
      "currency": "<currency>",
      "reservationReference": "<reservationReference>",
      "shippingAddress": {
        "fullName": "<fullName>",
        "phone": "<phone>",
        "line1": "<line1>",
        "line2": "<line2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>"
      },
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "quantity": 0,
          "lineTotal": 0.0,
          "category": "<category>"
        }
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "note": "<note>",
          "occurredAt": "<date-time>"
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "discountAmount": 0.0,
      "couponDiscountAmount": 0.0,
      "taxAmount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "couponCode": "<couponCode>",
      "fulfillmentMode": "<fulfillmentMode>",
      "storeId": "<uuid>",
      "paymentStatus": "<paymentStatus>",
      "refundStatus": "<refundStatus>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/orders/{id}` or `/internal/v1/orders` to confirm the change.

##### POST `/internal/v1/orders/{id}/cancel`

- Purpose: Cancel
- Example: An internal service creates an order.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json`
  - Sample request body:
    ```json
    {
      "key": "<key>"
    }
    ```
- Responses:
  - `200`: OK (`OrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "subtotal": 0.0,
      "shippingFee": 0.0,
      "total": 0.0,
      "currency": "<currency>",
      "reservationReference": "<reservationReference>",
      "shippingAddress": {
        "fullName": "<fullName>",
        "phone": "<phone>",
        "line1": "<line1>",
        "line2": "<line2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>"
      },
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "quantity": 0,
          "lineTotal": 0.0,
          "category": "<category>"
        }
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "note": "<note>",
          "occurredAt": "<date-time>"
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "discountAmount": 0.0,
      "couponDiscountAmount": 0.0,
      "taxAmount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "couponCode": "<couponCode>",
      "fulfillmentMode": "<fulfillmentMode>",
      "storeId": "<uuid>",
      "paymentStatus": "<paymentStatus>",
      "refundStatus": "<refundStatus>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/orders/{id}/cancel` or `/internal/v1/orders/{id}` to confirm the change.

##### POST `/internal/v1/orders/{id}/payment-confirmed`

- Purpose: Payment confirmed
- Example: An internal service creates an order.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json` (`PaymentConfirmationRequest`)
  - Fields:
    - `actorId` (string, no) format=uuid
    - `paymentId` (string, no)
    - `paymentReference` (string, no)
  - Sample request body:
    ```json
    {
      "actorId": "<uuid>",
      "paymentId": "<paymentId>",
      "paymentReference": "<paymentReference>"
    }
    ```
- Responses:
  - `200`: OK (`OrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "subtotal": 0.0,
      "shippingFee": 0.0,
      "total": 0.0,
      "currency": "<currency>",
      "reservationReference": "<reservationReference>",
      "shippingAddress": {
        "fullName": "<fullName>",
        "phone": "<phone>",
        "line1": "<line1>",
        "line2": "<line2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>"
      },
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "quantity": 0,
          "lineTotal": 0.0,
          "category": "<category>"
        }
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "note": "<note>",
          "occurredAt": "<date-time>"
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "discountAmount": 0.0,
      "couponDiscountAmount": 0.0,
      "taxAmount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "couponCode": "<couponCode>",
      "fulfillmentMode": "<fulfillmentMode>",
      "storeId": "<uuid>",
      "paymentStatus": "<paymentStatus>",
      "refundStatus": "<refundStatus>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/orders/{id}/payment-confirmed` or `/internal/v1/orders/{id}` to confirm the change.

#### 05 - Order

##### GET `/api/v1/orders`

- Purpose: List own
- Example: A buyer views orders.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `query` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 10
- Responses:
  - `200`: OK (`PageResponseOrderSummary`)
- Verify: After the write, call GET `/api/v1/orders` to confirm the change.

##### GET `/api/v1/orders/{id}`

- Purpose: Get own
- Example: A buyer views orders.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`OrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "subtotal": 0.0,
      "shippingFee": 0.0,
      "total": 0.0,
      "currency": "<currency>",
      "reservationReference": "<reservationReference>",
      "shippingAddress": {
        "fullName": "<fullName>",
        "phone": "<phone>",
        "line1": "<line1>",
        "line2": "<line2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>"
      },
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "quantity": 0,
          "lineTotal": 0.0,
          "category": "<category>"
        }
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "note": "<note>",
          "occurredAt": "<date-time>"
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "discountAmount": 0.0,
      "couponDiscountAmount": 0.0,
      "taxAmount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "couponCode": "<couponCode>",
      "fulfillmentMode": "<fulfillmentMode>",
      "storeId": "<uuid>",
      "paymentStatus": "<paymentStatus>",
      "refundStatus": "<refundStatus>"
    }
    ```
- Verify: After the write, call GET `/api/v1/orders/{id}` or `/api/v1/orders` to confirm the change.

##### POST `/api/v1/orders/{id}/cancel`

- Purpose: Cancel own
- Example: A buyer creates an order.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`OrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "subtotal": 0.0,
      "shippingFee": 0.0,
      "total": 0.0,
      "currency": "<currency>",
      "reservationReference": "<reservationReference>",
      "shippingAddress": {
        "fullName": "<fullName>",
        "phone": "<phone>",
        "line1": "<line1>",
        "line2": "<line2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>"
      },
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "name": "<name>",
          "imageUrl": "<imageUrl>",
          "productType": "<productType>",
          "unitPrice": 0.0,
          "quantity": 0,
          "lineTotal": 0.0,
          "category": "<category>"
        }
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "note": "<note>",
          "occurredAt": "<date-time>"
        }
      ],
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "discountAmount": 0.0,
      "couponDiscountAmount": 0.0,
      "taxAmount": 0.0,
      "cgstAmount": 0.0,
      "sgstAmount": 0.0,
      "igstAmount": 0.0,
      "couponCode": "<couponCode>",
      "fulfillmentMode": "<fulfillmentMode>",
      "storeId": "<uuid>",
      "paymentStatus": "<paymentStatus>",
      "refundStatus": "<refundStatus>"
    }
    ```
- Verify: After the write, call GET `/api/v1/orders/{id}/cancel` or `/api/v1/orders/{id}` to confirm the change.

### Payment & Settlement Service (port 8087)

Base URL through the gateway: `http://localhost:8080`.
Direct service URL: `http://localhost:8087` (use this for `/internal/**` and webhooks).
Swagger UI: `http://localhost:8087/swagger-ui.html` or gateway group `payment`.

#### 01 - Admin Payment

##### GET `/api/v1/admin/payments`

- Purpose: List
- Example: An admin views payments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `type` (string, optional)
  - `status` (string, optional)
  - `query` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK (`PageResponseAdminPaymentRow`)
- Verify: After the write, call GET `/api/v1/admin/payments` to confirm the change.

##### GET `/api/v1/admin/payments/audit`

- Purpose: Audit
- Example: An admin views payments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `paymentId` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 50
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "paymentId": "<uuid>",
        "refundId": "<uuid>",
        "action": "<action>",
        "actorId": "<uuid>",
        "details": "<details>",
        "createdAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/payments/audit` to confirm the change.

##### GET `/api/v1/admin/payments/reconciliation`

- Purpose: reconciliation
- Example: An admin views payments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `from` (string, optional)
  - `to` (string, optional)
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/payments/reconciliation` to confirm the change.

##### GET `/api/v1/admin/payments/refunds`

- Purpose: List refunds
- Example: An admin views payments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `paymentId` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK (`PageResponseRefundResponse`)
- Verify: After the write, call GET `/api/v1/admin/payments/refunds` to confirm the change.

##### PATCH `/api/v1/admin/payments/refunds/{refundId}/status`

- Purpose: Update refund status
- Example: An admin updates a payment.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `refundId` (string, required): ID from a previous response.
- Request body: `application/json` (`UpdateRefundStatusRequest`)
  - Fields:
    - `status` (string, no)
    - `failureReason` (string, no)
    - `note` (string, no)
  - Sample request body:
    ```json
    {
      "status": "<status>",
      "failureReason": "<failureReason>",
      "note": "<note>"
    }
    ```
- Responses:
  - `200`: OK (`RefundResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "refundReference": "<refundReference>",
      "paymentId": "<uuid>",
      "orderId": "<uuid>",
      "userId": "<uuid>",
      "amount": 0.0,
      "currency": "<currency>",
      "reason": "<reason>",
      "status": "<status>",
      "gatewayRefundId": "<gatewayRefundId>",
      "failureReason": "<failureReason>",
      "createdAt": "<date-time>",
      "completedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/payments/refunds/{refundId}/status` or `/api/v1/admin/payments/refunds/{refundId}` to confirm the change.

##### POST `/api/v1/admin/payments/{paymentId}/refunds`

- Purpose: Create refund
- Example: An admin creates a payment.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `paymentId` (string, required): ID from a previous response.
- Header parameters:
  - `Idempotency-Key` (string) 
- Request body: `application/json` (`CreateRefundRequest`)
  - Fields:
    - `amount` (number, no)
    - `reason` (string, no)
    - `idempotencyKey` (string, no)
  - Sample request body:
    ```json
    {
      "amount": 0.0,
      "reason": "<reason>",
      "idempotencyKey": "<idempotencyKey>"
    }
    ```
- Responses:
  - `200`: OK (`RefundResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "refundReference": "<refundReference>",
      "paymentId": "<uuid>",
      "orderId": "<uuid>",
      "userId": "<uuid>",
      "amount": 0.0,
      "currency": "<currency>",
      "reason": "<reason>",
      "status": "<status>",
      "gatewayRefundId": "<gatewayRefundId>",
      "failureReason": "<failureReason>",
      "createdAt": "<date-time>",
      "completedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/payments/{paymentId}/refunds` or `/api/v1/admin/payments/{paymentId}` to confirm the change.

#### 02 - Internal Payment

##### GET `/internal/v1/payments/order-status`

- Purpose: paymentStatusByOrder
- Example: An internal service views payments.
- Auth: Public (no token needed at gateway).
- Read-only.
- Query parameters:
  - `orderId` (string, required)
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/payments/order-status` to confirm the change.

##### GET `/internal/v1/payments/stats`

- Purpose: stats
- Example: An internal service views statistics.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/payments/stats` to confirm the change.

##### GET `/internal/v1/selling-payments`

- Purpose: List selling payments
- Example: An internal service views selling payments.
- Auth: Public (no token needed at gateway).
- Read-only.
- Query parameters:
  - `requestId` (string, required)
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "paymentReference": "<paymentReference>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "amount": 0.0,
        "currency": "<currency>",
        "method": "<method>",
        "status": "<status>",
        "providerReference": "<providerReference>",
        "failureReason": "<failureReason>",
        "createdAt": "<date-time>",
        "completedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/internal/v1/selling-payments` to confirm the change.

##### POST `/internal/v1/selling-payments`

- Purpose: Record selling payment
- Example: An internal service creates or submits selling payments.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json` (`SellingPaymentRecordRequest`)
  - Fields:
    - `sellingRequestId` (string, no) format=uuid
    - `sellingRequestReference` (string, no)
    - `customerId` (string, no) format=uuid
    - `amount` (number, no)
    - `currency` (string, no)
    - `method` (string, no)
    - `reference` (string, no)
    - `outcome` (string, no)
    - `failureReason` (string, no)
    - `recordedBy` (string, no) format=uuid
  - Sample request body:
    ```json
    {
      "sellingRequestId": "<uuid>",
      "sellingRequestReference": "<sellingRequestReference>",
      "customerId": "<uuid>",
      "amount": 0.0,
      "currency": "<currency>",
      "method": "<method>",
      "reference": "<reference>",
      "outcome": "<outcome>",
      "failureReason": "<failureReason>",
      "recordedBy": "<uuid>"
    }
    ```
- Responses:
  - `200`: OK (`SellingPaymentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "paymentReference": "<paymentReference>",
      "sellingRequestId": "<uuid>",
      "sellingRequestReference": "<sellingRequestReference>",
      "customerId": "<uuid>",
      "amount": 0.0,
      "currency": "<currency>",
      "method": "<method>",
      "status": "<status>",
      "providerReference": "<providerReference>",
      "failureReason": "<failureReason>",
      "createdAt": "<date-time>",
      "completedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/selling-payments` to confirm the change.

#### 03 - Internal Refund

##### POST `/internal/v1/payments/refunds`

- Purpose: Create refund
- Example: An internal service creates a payment.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json` (`InternalRefundRequest`)
  - Fields:
    - `paymentId` (string, no) format=uuid
    - `orderId` (string, no) format=uuid
    - `amount` (number, no)
    - `reason` (string, no)
    - `idempotencyKey` (string, no)
    - `actorId` (string, no) format=uuid
  - Sample request body:
    ```json
    {
      "paymentId": "<uuid>",
      "orderId": "<uuid>",
      "amount": 0.0,
      "reason": "<reason>",
      "idempotencyKey": "<idempotencyKey>",
      "actorId": "<uuid>"
    }
    ```
- Responses:
  - `200`: OK (`RefundResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "refundReference": "<refundReference>",
      "paymentId": "<uuid>",
      "orderId": "<uuid>",
      "userId": "<uuid>",
      "amount": 0.0,
      "currency": "<currency>",
      "reason": "<reason>",
      "status": "<status>",
      "gatewayRefundId": "<gatewayRefundId>",
      "failureReason": "<failureReason>",
      "createdAt": "<date-time>",
      "completedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/payments/refunds` to confirm the change.

#### 04 - Payment

##### GET `/api/v1/payments`

- Purpose: List purchase
- Example: A buyer views payments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 10
- Responses:
  - `200`: OK (`PageResponsePurchasePaymentResponse`)
- Verify: After the write, call GET `/api/v1/payments` to confirm the change.

##### POST `/api/v1/payments`

- Purpose: Create purchase
- Example: A buyer creates a payment.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Header parameters:
  - `Idempotency-Key` (string) 
- Request body: `application/json` (`CreatePaymentRequest`)
  - Fields:
    - `orderId` (string, no) format=uuid
    - `method` (string, no)
  - Sample request body:
    ```json
    {
      "orderId": "<uuid>",
      "method": "<method>"
    }
    ```
- Responses:
  - `200`: OK (`PurchasePaymentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "paymentReference": "<paymentReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "amount": 0.0,
      "currency": "<currency>",
      "method": "<method>",
      "status": "<status>",
      "gatewayReference": "<gatewayReference>",
      "failureReason": "<failureReason>",
      "createdAt": "<date-time>",
      "completedAt": "<date-time>",
      "gatewayOrderId": "<gatewayOrderId>",
      "gatewayPaymentId": "<gatewayPaymentId>",
      "razorpayKeyId": "<razorpayKeyId>"
    }
    ```
- Verify: After the write, call GET `/api/v1/payments` to confirm the change.

##### GET `/api/v1/payments/{id}`

- Purpose: Get purchase
- Example: A buyer views payments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`PurchasePaymentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "paymentReference": "<paymentReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "amount": 0.0,
      "currency": "<currency>",
      "method": "<method>",
      "status": "<status>",
      "gatewayReference": "<gatewayReference>",
      "failureReason": "<failureReason>",
      "createdAt": "<date-time>",
      "completedAt": "<date-time>",
      "gatewayOrderId": "<gatewayOrderId>",
      "gatewayPaymentId": "<gatewayPaymentId>",
      "razorpayKeyId": "<razorpayKeyId>"
    }
    ```
- Verify: After the write, call GET `/api/v1/payments/{id}` or `/api/v1/payments` to confirm the change.

##### GET `/api/v1/payments/{id}/refunds`

- Purpose: List refunds
- Example: A buyer views payments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "refundReference": "<refundReference>",
        "paymentId": "<uuid>",
        "orderId": "<uuid>",
        "userId": "<uuid>",
        "amount": 0.0,
        "currency": "<currency>",
        "reason": "<reason>",
        "status": "<status>",
        "gatewayRefundId": "<gatewayRefundId>",
        "failureReason": "<failureReason>",
        "createdAt": "<date-time>",
        "completedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/payments/{id}/refunds` or `/api/v1/payments/{id}` to confirm the change.

##### POST `/api/v1/payments/{id}/verify`

- Purpose: Verify purchase
- Example: A buyer creates a payment.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`VerifyPaymentRequest`)
  - Fields:
    - `razorpayOrderId` (string, no)
    - `razorpayPaymentId` (string, no)
    - `razorpaySignature` (string, no)
  - Sample request body:
    ```json
    {
      "razorpayOrderId": "<razorpayOrderId>",
      "razorpayPaymentId": "<razorpayPaymentId>",
      "razorpaySignature": "<razorpaySignature>"
    }
    ```
- Responses:
  - `200`: OK (`PurchasePaymentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "paymentReference": "<paymentReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "amount": 0.0,
      "currency": "<currency>",
      "method": "<method>",
      "status": "<status>",
      "gatewayReference": "<gatewayReference>",
      "failureReason": "<failureReason>",
      "createdAt": "<date-time>",
      "completedAt": "<date-time>",
      "gatewayOrderId": "<gatewayOrderId>",
      "gatewayPaymentId": "<gatewayPaymentId>",
      "razorpayKeyId": "<razorpayKeyId>"
    }
    ```
- Verify: After the write, call GET `/api/v1/payments/{id}/verify` or `/api/v1/payments/{id}` to confirm the change.

##### GET `/api/v1/selling-payments`

- Purpose: List selling
- Example: A seller views selling payments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `requestId` (string, optional)
  - `status` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 10
- Responses:
  - `200`: OK (`PageResponseSellingPaymentResponse`)
- Verify: After the write, call GET `/api/v1/selling-payments` to confirm the change.

#### 05 - Payment Webhook

##### POST `/api/v1/webhooks/payments/razorpay`

- Purpose: razorpay
- Example: A buyer creates a payment.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Header parameters:
  - `X-Razorpay-Signature` (string) 
- Request body: `application/json` (`string`)
  - Sample request body:
    ```json
    "<string>"
    ```
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/webhooks/payments/razorpay` to confirm the change.
- Note: Requires provider signature or token. Do not call from Swagger without a valid provider payload.

### Repair, Store & Workforce Operations Service (port 8088)

Base URL through the gateway: `http://localhost:8080`.
Direct service URL: `http://localhost:8088` (use this for `/internal/**` and webhooks).
Swagger UI: `http://localhost:8088/swagger-ui.html` or gateway group `operations`.

#### 01 - Admin Appointment

##### GET `/api/v1/admin/appointments`

- Purpose: List
- Example: An admin views an appointment.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `storeId` (string, optional)
  - `from` (string, optional)
  - `to` (string, optional)
  - `query` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK (`PageResponseAppointmentSummary`)
- Verify: After the write, call GET `/api/v1/admin/appointments` to confirm the change.

##### GET `/api/v1/admin/appointments/{id}`

- Purpose: Get
- Example: An admin views an appointment.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`AppointmentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sellingRequestId": "<uuid>",
      "sellingRequestReference": "<sellingRequestReference>",
      "customerId": "<uuid>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "storeId": "<uuid>",
      "storeName": "<storeName>",
      "storeCity": "<storeCity>",
      "storeAddress": "<storeAddress>",
      "storePhone": "<storePhone>",
      "visitType": "<visitType>",
      "status": "<status>",
      "scheduledStart": "<date-time>",
      "scheduledEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "notes": "<notes>",
      "rescheduleCount": 0,
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "history": [
        {
          "id": "<uuid>",
          "event": "<event>",
          "previousStart": "<date-time>",
          "newStart": "<date-time>",
          "previousStoreId": "<uuid>",
          "newStoreId": "<uuid>",
          "reason": "<reason>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/appointments/{id}` or `/api/v1/admin/appointments` to confirm the change.

##### PATCH `/api/v1/admin/appointments/{id}/reschedule`

- Purpose: Reschedule
- Example: An admin updates reschedule.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`RescheduleBody`)
  - Fields:
    - `scheduledStart` (string, no) format=date-time
    - `scheduledEnd` (string, no) format=date-time
    - `storeId` (string, no) format=uuid
    - `notes` (string, no)
    - `reason` (string, no)
  - Sample request body:
    ```json
    {
      "scheduledStart": "<date-time>",
      "scheduledEnd": "<date-time>",
      "storeId": "<uuid>",
      "notes": "<notes>",
      "reason": "<reason>"
    }
    ```
- Responses:
  - `200`: OK (`AppointmentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sellingRequestId": "<uuid>",
      "sellingRequestReference": "<sellingRequestReference>",
      "customerId": "<uuid>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "storeId": "<uuid>",
      "storeName": "<storeName>",
      "storeCity": "<storeCity>",
      "storeAddress": "<storeAddress>",
      "storePhone": "<storePhone>",
      "visitType": "<visitType>",
      "status": "<status>",
      "scheduledStart": "<date-time>",
      "scheduledEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "notes": "<notes>",
      "rescheduleCount": 0,
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "history": [
        {
          "id": "<uuid>",
          "event": "<event>",
          "previousStart": "<date-time>",
          "newStart": "<date-time>",
          "previousStoreId": "<uuid>",
          "newStoreId": "<uuid>",
          "reason": "<reason>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/appointments/{id}/reschedule` or `/api/v1/admin/appointments/{id}` to confirm the change.

##### PATCH `/api/v1/admin/appointments/{id}/status`

- Purpose: Update status
- Example: An admin updates status.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`UpdateStatusRequest`)
  - Fields:
    - `status` (string, no)
    - `reason` (string, no)
  - Sample request body:
    ```json
    {
      "status": "<status>",
      "reason": "<reason>"
    }
    ```
- Responses:
  - `200`: OK (`AppointmentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sellingRequestId": "<uuid>",
      "sellingRequestReference": "<sellingRequestReference>",
      "customerId": "<uuid>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "storeId": "<uuid>",
      "storeName": "<storeName>",
      "storeCity": "<storeCity>",
      "storeAddress": "<storeAddress>",
      "storePhone": "<storePhone>",
      "visitType": "<visitType>",
      "status": "<status>",
      "scheduledStart": "<date-time>",
      "scheduledEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "notes": "<notes>",
      "rescheduleCount": 0,
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "history": [
        {
          "id": "<uuid>",
          "event": "<event>",
          "previousStart": "<date-time>",
          "newStart": "<date-time>",
          "previousStoreId": "<uuid>",
          "newStoreId": "<uuid>",
          "reason": "<reason>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/appointments/{id}/status` or `/api/v1/admin/appointments/{id}` to confirm the change.

#### 02 - Admin Marketplace

##### GET `/api/v1/admin/marketplace`

- Purpose: adminData
- Example: An admin views marketplace.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/marketplace` to confirm the change.

##### POST `/api/v1/admin/marketplace/offers/{id}`

- Purpose: updateOffer
- Example: An admin creates or submits an offer.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/marketplace/offers/{id}` or `/api/v1/admin/marketplace/offers` to confirm the change.

##### POST `/api/v1/admin/marketplace/repairs/{id}`

- Purpose: Advance repair
- Example: An admin creates or submits repairs.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`RepairBookingResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "device": "<device>",
      "issue": "<issue>",
      "estimate": 0.0,
      "status": "<status>",
      "date": "<date>",
      "slot": "<slot>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/marketplace/repairs/{id}` or `/api/v1/admin/marketplace/repairs` to confirm the change.

##### POST `/api/v1/admin/marketplace/stores/{id}`

- Purpose: updateStore
- Example: An admin creates a store.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/marketplace/stores/{id}` or `/api/v1/admin/marketplace/stores` to confirm the change.

#### 03 - Admin Selling Request

##### GET `/api/v1/admin/selling-requests`

- Purpose: List
- Example: An admin views a selling request.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `visitType` (string, optional)
  - `query` (string, optional)
  - `from` (string, optional)
  - `to` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK (`PageResponseAdminSummary`)
- Verify: After the write, call GET `/api/v1/admin/selling-requests` to confirm the change.

##### GET `/api/v1/admin/selling-requests/reports/acquisition`

- Purpose: Acquisition report
- Example: An admin views acquisition.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `from` (string, optional)
  - `to` (string, optional)
  - `status` (string, optional)
  - `format` (string, optional); default: pdf
- Responses:
  - `200`: OK (`string`)
  - Example success body for `200`:
    ```json
    "<string>"
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/reports/acquisition` to confirm the change.

##### GET `/api/v1/admin/selling-requests/{id}`

- Purpose: Get
- Example: An admin views a selling request.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}` or `/api/v1/admin/selling-requests` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/attachments`

- Purpose: Upload attachment
- Example: An admin creates or submits attachments.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Query parameters:
  - `attachmentType` (string, optional)
- Request body: `multipart/form-data`
  - Use the Swagger file picker for file fields. Do not type a JSON body.
- Responses:
  - `200`: OK (`AttachmentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "attachmentType": "<attachmentType>",
      "originalFilename": "<originalFilename>",
      "contentType": "<contentType>",
      "sizeBytes": 0,
      "createdAt": "<date-time>",
      "downloadUrl": "<downloadUrl>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/attachments` or `/api/v1/admin/selling-requests/{id}` to confirm the change.

##### DELETE `/api/v1/admin/selling-requests/{id}/attachments/{attachmentId}`

- Purpose: Delete attachment
- Example: An admin removes attachments.
- Auth: Bearer JWT (Authorize). Protected.
- Destructive: yes. This deletes data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
  - `attachmentId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/attachments/{attachmentId}` or `/api/v1/admin/selling-requests/{id}/attachments` to confirm the change.

##### GET `/api/v1/admin/selling-requests/{id}/attachments/{attachmentId}/download`

- Purpose: Download attachment
- Example: An admin views download.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
  - `attachmentId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`string`)
  - Example success body for `200`:
    ```json
    "<string>"
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/attachments/{attachmentId}/download` or `/api/v1/admin/selling-requests/{id}/attachments/{attachmentId}` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/collect`

- Purpose: Collect
- Example: An admin creates or submits collect.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`CollectRequest`)
  - Fields:
    - `receiptReference` (string, no)
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "receiptReference": "<receiptReference>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/collect` or `/api/v1/admin/selling-requests/{id}` to confirm the change.

##### GET `/api/v1/admin/selling-requests/{id}/corrections`

- Purpose: Acquisition report
- Example: An admin views a correction.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {}
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/corrections` or `/api/v1/admin/selling-requests/{id}` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/corrections`

- Purpose: recordCorrection
- Example: An admin creates or submits a correction.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/corrections` or `/api/v1/admin/selling-requests/{id}` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/inspection/complete`

- Purpose: Complete inspection
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`CompleteInspectionRequest`)
  - Fields:
    - `result` (string, no)
    - `findings` (string, no)
    - `tests` (object, no)
    - `photos` (array, no)
    - `customerVisibleMessage` (string, no)
    - `internalNotes` (string, no)
  - Sample request body:
    ```json
    {
      "result": "<result>",
      "findings": "<findings>",
      "tests": {},
      "photos": [
        "<photos>"
      ],
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>"
    }
    ```
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/inspection/complete` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/inspection/start`

- Purpose: Start inspection
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`StartInspectionRequest`)
  - Fields:
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/inspection/start` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/inventory-intake`

- Purpose: Create inventory intake
- Example: An admin creates or submits inventory intake.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/inventory-intake` or `/api/v1/admin/selling-requests/{id}` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/messages`

- Purpose: Add message
- Example: An admin creates or submits messages.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`MessageRequest`)
  - Fields:
    - `message` (string, no)
    - `visibility` (string, no)
  - Sample request body:
    ```json
    {
      "message": "<message>",
      "visibility": "<visibility>"
    }
    ```
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/messages` or `/api/v1/admin/selling-requests/{id}` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/notes`

- Purpose: Update notes
- Example: An admin creates or submits notes.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`NotesRequest`)
  - Fields:
    - `internalNotes` (string, no)
    - `customerVisibleMessage` (string, no)
  - Sample request body:
    ```json
    {
      "internalNotes": "<internalNotes>",
      "customerVisibleMessage": "<customerVisibleMessage>"
    }
    ```
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/notes` or `/api/v1/admin/selling-requests/{id}` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/payment/initiate`

- Purpose: Initiate payment
- Example: An admin creates or submits initiate.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/payment/initiate` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/payment/record`

- Purpose: Record payment
- Example: An admin creates or submits record.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`RecordPaymentRequest`)
  - Fields:
    - `outcome` (string, no)
    - `method` (string, no)
    - `reference` (string, no)
    - `failureReason` (string, no)
  - Sample request body:
    ```json
    {
      "outcome": "<outcome>",
      "method": "<method>",
      "reference": "<reference>",
      "failureReason": "<failureReason>"
    }
    ```
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/payment/record` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/schedule`

- Purpose: Schedule
- Example: An admin creates or submits schedule.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`ScheduleRequest`)
  - Fields:
    - `scheduledStart` (string, no) format=date-time
    - `scheduledEnd` (string, no) format=date-time
    - `storeId` (string, no) format=uuid
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "scheduledStart": "<date-time>",
      "scheduledEnd": "<date-time>",
      "storeId": "<uuid>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/schedule` or `/api/v1/admin/selling-requests/{id}` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/status`

- Purpose: Update status
- Example: An admin creates or submits status.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`StatusUpdateRequest`)
  - Fields:
    - `status` (string, no)
    - `note` (string, no)
    - `customerVisibleMessage` (string, no)
    - `internalNote` (string, no)
  - Sample request body:
    ```json
    {
      "status": "<status>",
      "note": "<note>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNote": "<internalNote>"
    }
    ```
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/status` or `/api/v1/admin/selling-requests/{id}` to confirm the change.

#### 04 - Admin Store

##### GET `/api/v1/admin/stores`

- Purpose: List
- Example: An admin views stores.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "code": "<code>",
        "name": "<name>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "phone": "<phone>",
        "email": "<email>",
        "workingDays": "<workingDays>",
        "openTime": "<openTime>",
        "closeTime": "<closeTime>",
        "slotDurationMinutes": 0,
        "maxBookingsPerSlot": 0,
        "latitude": 0.0,
        "longitude": 0.0,
        "active": false
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/stores` to confirm the change.

##### POST `/api/v1/admin/stores`

- Purpose: Create
- Example: An admin creates a store.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`StoreRequest`)
  - Fields:
    - `code` (string, no)
    - `name` (string, no)
    - `addressLine1` (string, no)
    - `addressLine2` (string, no)
    - `city` (string, no)
    - `state` (string, no)
    - `pincode` (string, no)
    - `phone` (string, no)
    - `email` (string, no)
    - `workingDays` (string, no)
    - `openTime` (string, no) format=time-local
    - `closeTime` (string, no) format=time-local
    - `slotDurationMinutes` (integer, no) format=int32
    - `maxBookingsPerSlot` (integer, no) format=int32
    - `latitude` (number, no)
    - `longitude` (number, no)
    - `active` (boolean, no)
  - Sample request body:
    ```json
    {
      "code": "<code>",
      "name": "<name>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "phone": "<phone>",
      "email": "<email>",
      "workingDays": "<workingDays>",
      "openTime": "<openTime>",
      "closeTime": "<closeTime>",
      "slotDurationMinutes": 0,
      "maxBookingsPerSlot": 0,
      "latitude": 0.0,
      "longitude": 0.0,
      "active": false
    }
    ```
- Responses:
  - `200`: OK (`StoreResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "name": "<name>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "phone": "<phone>",
      "email": "<email>",
      "workingDays": "<workingDays>",
      "openTime": "<openTime>",
      "closeTime": "<closeTime>",
      "slotDurationMinutes": 0,
      "maxBookingsPerSlot": 0,
      "latitude": 0.0,
      "longitude": 0.0,
      "active": false
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/stores` to confirm the change.

##### GET `/api/v1/admin/stores/{id}`

- Purpose: Get
- Example: An admin views stores.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`StoreResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "name": "<name>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "phone": "<phone>",
      "email": "<email>",
      "workingDays": "<workingDays>",
      "openTime": "<openTime>",
      "closeTime": "<closeTime>",
      "slotDurationMinutes": 0,
      "maxBookingsPerSlot": 0,
      "latitude": 0.0,
      "longitude": 0.0,
      "active": false
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/stores/{id}` or `/api/v1/admin/stores` to confirm the change.

##### PUT `/api/v1/admin/stores/{id}`

- Purpose: Update
- Example: An admin updates a store.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`StoreRequest`)
  - Fields:
    - `code` (string, no)
    - `name` (string, no)
    - `addressLine1` (string, no)
    - `addressLine2` (string, no)
    - `city` (string, no)
    - `state` (string, no)
    - `pincode` (string, no)
    - `phone` (string, no)
    - `email` (string, no)
    - `workingDays` (string, no)
    - `openTime` (string, no) format=time-local
    - `closeTime` (string, no) format=time-local
    - `slotDurationMinutes` (integer, no) format=int32
    - `maxBookingsPerSlot` (integer, no) format=int32
    - `latitude` (number, no)
    - `longitude` (number, no)
    - `active` (boolean, no)
  - Sample request body:
    ```json
    {
      "code": "<code>",
      "name": "<name>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "phone": "<phone>",
      "email": "<email>",
      "workingDays": "<workingDays>",
      "openTime": "<openTime>",
      "closeTime": "<closeTime>",
      "slotDurationMinutes": 0,
      "maxBookingsPerSlot": 0,
      "latitude": 0.0,
      "longitude": 0.0,
      "active": false
    }
    ```
- Responses:
  - `200`: OK (`StoreResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "name": "<name>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "phone": "<phone>",
      "email": "<email>",
      "workingDays": "<workingDays>",
      "openTime": "<openTime>",
      "closeTime": "<closeTime>",
      "slotDurationMinutes": 0,
      "maxBookingsPerSlot": 0,
      "latitude": 0.0,
      "longitude": 0.0,
      "active": false
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/stores/{id}` or `/api/v1/admin/stores` to confirm the change.

#### 05 - Courier

##### GET `/api/v1/admin/shipping/courier-regions`

- Purpose: List all regions
- Example: An admin views shipping settings.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "courierId": "<uuid>",
        "state": "<state>",
        "city": "<city>",
        "pincodePrefix": "<pincodePrefix>",
        "baseCost": 0.0,
        "etaMinDays": 0,
        "etaMaxDays": 0,
        "active": false
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/courier-regions` to confirm the change.

##### PATCH `/api/v1/admin/shipping/courier-regions/{regionId}/active`

- Purpose: Set region active
- Example: An admin manages shipping.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `regionId` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`CourierRegionResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "courierId": "<uuid>",
      "state": "<state>",
      "city": "<city>",
      "pincodePrefix": "<pincodePrefix>",
      "baseCost": 0.0,
      "etaMinDays": 0,
      "etaMaxDays": 0,
      "active": false
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/courier-regions/{regionId}/active` or `/api/v1/admin/shipping/courier-regions/{regionId}` to confirm the change.

##### GET `/api/v1/admin/shipping/couriers`

- Purpose: List providers
- Example: An admin views shipping settings.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "code": "<code>",
        "name": "<name>",
        "trackingUrlTemplate": "<trackingUrlTemplate>",
        "apiBaseUrl": "<apiBaseUrl>",
        "apiKeyConfigRef": "<apiKeyConfigRef>",
        "manualSelectionAllowed": false,
        "automaticSelection": false,
        "active": false,
        "createdBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/couriers` to confirm the change.

##### POST `/api/v1/admin/shipping/couriers`

- Purpose: Create provider
- Example: An admin creates a shipping setting.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`CourierProviderRequest`)
  - Fields:
    - `code` (string, no)
    - `name` (string, no)
    - `trackingUrlTemplate` (string, no)
    - `apiBaseUrl` (string, no)
    - `apiKeyConfigRef` (string, no)
    - `manualSelectionAllowed` (boolean, no)
    - `automaticSelection` (boolean, no)
  - Sample request body:
    ```json
    {
      "code": "<code>",
      "name": "<name>",
      "trackingUrlTemplate": "<trackingUrlTemplate>",
      "apiBaseUrl": "<apiBaseUrl>",
      "apiKeyConfigRef": "<apiKeyConfigRef>",
      "manualSelectionAllowed": false,
      "automaticSelection": false
    }
    ```
- Responses:
  - `200`: OK (`CourierProviderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "name": "<name>",
      "trackingUrlTemplate": "<trackingUrlTemplate>",
      "apiBaseUrl": "<apiBaseUrl>",
      "apiKeyConfigRef": "<apiKeyConfigRef>",
      "manualSelectionAllowed": false,
      "automaticSelection": false,
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/couriers` to confirm the change.

##### POST `/api/v1/admin/shipping/couriers/select`

- Purpose: Select
- Example: An admin creates a shipping setting.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`CourierSelectionRequest`)
  - Fields:
    - `state` (string, no)
    - `city` (string, no)
    - `pincode` (string, no)
    - `preferredProviderCode` (string, no)
    - `overrideProviderCode` (string, no)
    - `includeManual` (boolean, no)
  - Sample request body:
    ```json
    {
      "state": "<state>",
      "city": "<city>",
      "pincode": "<pincode>",
      "preferredProviderCode": "<preferredProviderCode>",
      "overrideProviderCode": "<overrideProviderCode>",
      "includeManual": false
    }
    ```
- Responses:
  - `200`: OK (`CourierSelectionResponse`)
  - Example success body for `200`:
    ```json
    {
      "provider": {
        "id": "<uuid>",
        "code": "<code>",
        "name": "<name>",
        "trackingUrlTemplate": "<trackingUrlTemplate>",
        "apiBaseUrl": "<apiBaseUrl>",
        "apiKeyConfigRef": "<apiKeyConfigRef>",
        "manualSelectionAllowed": false,
        "automaticSelection": false,
        "active": false,
        "createdBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      },
      "region": {
        "id": "<uuid>",
        "courierId": "<uuid>",
        "state": "<state>",
        "city": "<city>",
        "pincodePrefix": "<pincodePrefix>",
        "baseCost": 0.0,
        "etaMinDays": 0,
        "etaMaxDays": 0,
        "active": false
      },
      "cost": 0.0,
      "etaMinDays": 0,
      "etaMaxDays": 0,
      "rule": "<rule>",
      "evaluatedProviderCodes": [
        "<evaluatedProviderCodes>"
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/couriers/select` to confirm the change.

##### GET `/api/v1/admin/shipping/couriers/{id}`

- Purpose: Get provider
- Example: An admin views shipping settings.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`CourierProviderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "name": "<name>",
      "trackingUrlTemplate": "<trackingUrlTemplate>",
      "apiBaseUrl": "<apiBaseUrl>",
      "apiKeyConfigRef": "<apiKeyConfigRef>",
      "manualSelectionAllowed": false,
      "automaticSelection": false,
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/couriers/{id}` or `/api/v1/admin/shipping/couriers` to confirm the change.

##### PUT `/api/v1/admin/shipping/couriers/{id}`

- Purpose: Update provider
- Example: An admin updates a shipping setting.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`CourierProviderRequest`)
  - Fields:
    - `code` (string, no)
    - `name` (string, no)
    - `trackingUrlTemplate` (string, no)
    - `apiBaseUrl` (string, no)
    - `apiKeyConfigRef` (string, no)
    - `manualSelectionAllowed` (boolean, no)
    - `automaticSelection` (boolean, no)
  - Sample request body:
    ```json
    {
      "code": "<code>",
      "name": "<name>",
      "trackingUrlTemplate": "<trackingUrlTemplate>",
      "apiBaseUrl": "<apiBaseUrl>",
      "apiKeyConfigRef": "<apiKeyConfigRef>",
      "manualSelectionAllowed": false,
      "automaticSelection": false
    }
    ```
- Responses:
  - `200`: OK (`CourierProviderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "name": "<name>",
      "trackingUrlTemplate": "<trackingUrlTemplate>",
      "apiBaseUrl": "<apiBaseUrl>",
      "apiKeyConfigRef": "<apiKeyConfigRef>",
      "manualSelectionAllowed": false,
      "automaticSelection": false,
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/couriers/{id}` or `/api/v1/admin/shipping/couriers` to confirm the change.

##### PATCH `/api/v1/admin/shipping/couriers/{id}/active`

- Purpose: Set provider active
- Example: An admin manages shipping.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`CourierProviderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "name": "<name>",
      "trackingUrlTemplate": "<trackingUrlTemplate>",
      "apiBaseUrl": "<apiBaseUrl>",
      "apiKeyConfigRef": "<apiKeyConfigRef>",
      "manualSelectionAllowed": false,
      "automaticSelection": false,
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/couriers/{id}/active` or `/api/v1/admin/shipping/couriers/{id}` to confirm the change.

##### GET `/api/v1/admin/shipping/couriers/{id}/regions`

- Purpose: List regions
- Example: An admin views shipping settings.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "courierId": "<uuid>",
        "state": "<state>",
        "city": "<city>",
        "pincodePrefix": "<pincodePrefix>",
        "baseCost": 0.0,
        "etaMinDays": 0,
        "etaMaxDays": 0,
        "active": false
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/couriers/{id}/regions` or `/api/v1/admin/shipping/couriers/{id}` to confirm the change.

##### POST `/api/v1/admin/shipping/couriers/{id}/regions`

- Purpose: Add region
- Example: An admin creates a shipping setting.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`CourierRegionRequest`)
  - Fields:
    - `state` (string, no)
    - `city` (string, no)
    - `pincodePrefix` (string, no)
    - `baseCost` (number, no)
    - `etaMinDays` (integer, no) format=int32
    - `etaMaxDays` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "state": "<state>",
      "city": "<city>",
      "pincodePrefix": "<pincodePrefix>",
      "baseCost": 0.0,
      "etaMinDays": 0,
      "etaMaxDays": 0
    }
    ```
- Responses:
  - `200`: OK (`CourierRegionResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "courierId": "<uuid>",
      "state": "<state>",
      "city": "<city>",
      "pincodePrefix": "<pincodePrefix>",
      "baseCost": 0.0,
      "etaMinDays": 0,
      "etaMaxDays": 0,
      "active": false
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/couriers/{id}/regions` or `/api/v1/admin/shipping/couriers/{id}` to confirm the change.

##### GET `/api/v1/admin/shipping/tracking`

- Purpose: Tracking history
- Example: An admin records tracking information.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `shipmentId` (string, required)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "shipmentId": "<uuid>",
        "courierCode": "<courierCode>",
        "trackingNumber": "<trackingNumber>",
        "status": "<status>",
        "location": "<location>",
        "remarks": "<remarks>",
        "source": "<source>",
        "eventTime": "<date-time>",
        "recordedBy": "<uuid>",
        "trackingUrl": "<trackingUrl>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/tracking` to confirm the change.

##### POST `/api/v1/admin/shipping/tracking`

- Purpose: Record tracking
- Example: An admin records tracking information.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`TrackingUpdateRequest`)
  - Fields:
    - `shipmentId` (string, no) format=uuid
    - `courierCode` (string, no)
    - `trackingNumber` (string, no)
    - `status` (string, no)
    - `location` (string, no)
    - `remarks` (string, no)
    - `eventTime` (string, no) format=date-time
  - Sample request body:
    ```json
    {
      "shipmentId": "<uuid>",
      "courierCode": "<courierCode>",
      "trackingNumber": "<trackingNumber>",
      "status": "<status>",
      "location": "<location>",
      "remarks": "<remarks>",
      "eventTime": "<date-time>"
    }
    ```
- Responses:
  - `200`: OK (`TrackingEventResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "shipmentId": "<uuid>",
      "courierCode": "<courierCode>",
      "trackingNumber": "<trackingNumber>",
      "status": "<status>",
      "location": "<location>",
      "remarks": "<remarks>",
      "source": "<source>",
      "eventTime": "<date-time>",
      "recordedBy": "<uuid>",
      "trackingUrl": "<trackingUrl>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/shipping/tracking` to confirm the change.

##### POST `/api/v1/webhooks/shipping/{providerCode}`

- Purpose: Provider webhook
- Example: A buyer creates a shipping setting.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Path parameters:
  - `providerCode` (string, required): ID from a previous response.
- Header parameters:
  - `X-Webhook-Token` (string) 
- Request body: `application/json` (`TrackingUpdateRequest`)
  - Fields:
    - `shipmentId` (string, no) format=uuid
    - `courierCode` (string, no)
    - `trackingNumber` (string, no)
    - `status` (string, no)
    - `location` (string, no)
    - `remarks` (string, no)
    - `eventTime` (string, no) format=date-time
  - Sample request body:
    ```json
    {
      "shipmentId": "<uuid>",
      "courierCode": "<courierCode>",
      "trackingNumber": "<trackingNumber>",
      "status": "<status>",
      "location": "<location>",
      "remarks": "<remarks>",
      "eventTime": "<date-time>"
    }
    ```
- Responses:
  - `200`: OK (`TrackingEventResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "shipmentId": "<uuid>",
      "courierCode": "<courierCode>",
      "trackingNumber": "<trackingNumber>",
      "status": "<status>",
      "location": "<location>",
      "remarks": "<remarks>",
      "source": "<source>",
      "eventTime": "<date-time>",
      "recordedBy": "<uuid>",
      "trackingUrl": "<trackingUrl>"
    }
    ```
- Verify: After the write, call GET `/api/v1/webhooks/shipping/{providerCode}` or `/api/v1/webhooks/shipping` to confirm the change.
- Note: Requires provider signature or token. Do not call from Swagger without a valid provider payload.

#### 06 - Inspection Checklist

##### GET `/api/v1/admin/inspection-checklists`

- Purpose: List
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `categoryId` (string, optional)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "categoryId": "<uuid>",
        "version": 0,
        "name": "<name>",
        "active": false,
        "createdBy": "<uuid>",
        "createdAt": "<date-time>",
        "items": [
          {
            "id": "<uuid>",
            "itemKey": "<itemKey>",
            "label": "<label>",
            "description": "<description>",
            "responseType": "<responseType>",
            "options": [
              "<options>"
            ],
            "required": false,
            "displayOrder": 0
          }
        ]
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/inspection-checklists` to confirm the change.

##### POST `/api/v1/admin/inspection-checklists`

- Purpose: Create
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`ChecklistRequest`)
  - Fields:
    - `categoryId` (string, no) format=uuid
    - `name` (string, no)
    - `items` (array, no)
    - `items[].itemKey` (string, no)
    - `items[].label` (string, no)
    - `items[].description` (string, no)
    - `items[].responseType` (string, no)
    - `items[].options` (array, no)
    - `items[].required` (boolean, no)
    - `items[].displayOrder` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "categoryId": "<uuid>",
      "name": "<name>",
      "items": [
        {
          "itemKey": "<itemKey>",
          "label": "<label>",
          "description": "<description>",
          "responseType": "<responseType>",
          "options": [
            "<options>"
          ],
          "required": false,
          "displayOrder": 0
        }
      ]
    }
    ```
- Responses:
  - `200`: OK (`ChecklistResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "version": 0,
      "name": "<name>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "itemKey": "<itemKey>",
          "label": "<label>",
          "description": "<description>",
          "responseType": "<responseType>",
          "options": [
            "<options>"
          ],
          "required": false,
          "displayOrder": 0
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inspection-checklists` to confirm the change.

##### GET `/api/v1/admin/inspection-checklists/active`

- Purpose: Active
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `categoryId` (string, required)
- Responses:
  - `200`: OK (`ChecklistResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "version": 0,
      "name": "<name>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "itemKey": "<itemKey>",
          "label": "<label>",
          "description": "<description>",
          "responseType": "<responseType>",
          "options": [
            "<options>"
          ],
          "required": false,
          "displayOrder": 0
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inspection-checklists/active` to confirm the change.

##### GET `/api/v1/admin/inspection-checklists/{id}`

- Purpose: Get
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ChecklistResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "version": 0,
      "name": "<name>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "itemKey": "<itemKey>",
          "label": "<label>",
          "description": "<description>",
          "responseType": "<responseType>",
          "options": [
            "<options>"
          ],
          "required": false,
          "displayOrder": 0
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inspection-checklists/{id}` or `/api/v1/admin/inspection-checklists` to confirm the change.

##### PATCH `/api/v1/admin/inspection-checklists/{id}/active`

- Purpose: Set active
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`ChecklistResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "version": 0,
      "name": "<name>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "itemKey": "<itemKey>",
          "label": "<label>",
          "description": "<description>",
          "responseType": "<responseType>",
          "options": [
            "<options>"
          ],
          "required": false,
          "displayOrder": 0
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/inspection-checklists/{id}/active` or `/api/v1/admin/inspection-checklists/{id}` to confirm the change.

##### GET `/api/v1/admin/selling-requests/{id}/inspections`

- Purpose: List inspections
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "checklistId": "<uuid>",
        "checklistVersion": 0,
        "outcome": "<outcome>",
        "findings": "<findings>",
        "responses": {},
        "inspectorId": "<uuid>",
        "createdAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/inspections` or `/api/v1/admin/selling-requests/{id}` to confirm the change.

##### POST `/api/v1/admin/selling-requests/{id}/inspections`

- Purpose: Record inspection
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`InspectionSubmission`)
  - Fields:
    - `checklistId` (string, no) format=uuid
    - `outcome` (string, no)
    - `findings` (string, no)
    - `responses` (object, no)
  - Sample request body:
    ```json
    {
      "checklistId": "<uuid>",
      "outcome": "<outcome>",
      "findings": "<findings>",
      "responses": {}
    }
    ```
- Responses:
  - `200`: OK (`InspectionResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sellingRequestId": "<uuid>",
      "checklistId": "<uuid>",
      "checklistVersion": 0,
      "outcome": "<outcome>",
      "findings": "<findings>",
      "responses": {},
      "inspectorId": "<uuid>",
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/selling-requests/{id}/inspections` or `/api/v1/admin/selling-requests/{id}` to confirm the change.

#### 07 - Internal Appointment

##### POST `/internal/v1/appointments`

- Purpose: Upsert
- Example: An internal service creates or submits an appointment.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json` (`UpsertAppointmentRequest`)
  - Fields:
    - `sellingRequestId` (string, no) format=uuid
    - `sellingRequestReference` (string, no)
    - `customerId` (string, no) format=uuid
    - `customerName` (string, no)
    - `customerPhone` (string, no)
    - `visitType` (string, no)
    - `scheduledStart` (string, no) format=date-time
    - `scheduledEnd` (string, no) format=date-time
    - `storeId` (string, no) format=uuid
    - `addressLine1` (string, no)
    - `addressLine2` (string, no)
    - `city` (string, no)
    - `state` (string, no)
    - `pincode` (string, no)
    - `notes` (string, no)
    - `reason` (string, no)
    - `actorId` (string, no) format=uuid
    - `actorRole` (string, no)
  - Sample request body:
    ```json
    {
      "sellingRequestId": "<uuid>",
      "sellingRequestReference": "<sellingRequestReference>",
      "customerId": "<uuid>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "visitType": "<visitType>",
      "scheduledStart": "<date-time>",
      "scheduledEnd": "<date-time>",
      "storeId": "<uuid>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "notes": "<notes>",
      "reason": "<reason>",
      "actorId": "<uuid>",
      "actorRole": "<actorRole>"
    }
    ```
- Responses:
  - `200`: OK (`AppointmentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sellingRequestId": "<uuid>",
      "sellingRequestReference": "<sellingRequestReference>",
      "customerId": "<uuid>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "storeId": "<uuid>",
      "storeName": "<storeName>",
      "storeCity": "<storeCity>",
      "storeAddress": "<storeAddress>",
      "storePhone": "<storePhone>",
      "visitType": "<visitType>",
      "status": "<status>",
      "scheduledStart": "<date-time>",
      "scheduledEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "notes": "<notes>",
      "rescheduleCount": 0,
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "history": [
        {
          "id": "<uuid>",
          "event": "<event>",
          "previousStart": "<date-time>",
          "newStart": "<date-time>",
          "previousStoreId": "<uuid>",
          "newStoreId": "<uuid>",
          "reason": "<reason>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/internal/v1/appointments` to confirm the change.

##### GET `/internal/v1/appointments/by-request/{sellingRequestId}`

- Purpose: By request
- Example: An internal service views by request.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `sellingRequestId` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`AppointmentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sellingRequestId": "<uuid>",
      "sellingRequestReference": "<sellingRequestReference>",
      "customerId": "<uuid>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "storeId": "<uuid>",
      "storeName": "<storeName>",
      "storeCity": "<storeCity>",
      "storeAddress": "<storeAddress>",
      "storePhone": "<storePhone>",
      "visitType": "<visitType>",
      "status": "<status>",
      "scheduledStart": "<date-time>",
      "scheduledEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "notes": "<notes>",
      "rescheduleCount": 0,
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "history": [
        {
          "id": "<uuid>",
          "event": "<event>",
          "previousStart": "<date-time>",
          "newStart": "<date-time>",
          "previousStoreId": "<uuid>",
          "newStoreId": "<uuid>",
          "reason": "<reason>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/internal/v1/appointments/by-request/{sellingRequestId}` or `/internal/v1/appointments/by-request` to confirm the change.

##### GET `/internal/v1/appointments/stats`

- Purpose: stats_1
- Example: An internal service views statistics.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/appointments/stats` to confirm the change.

##### GET `/internal/v1/stores/{id}`

- Purpose: Store
- Example: An internal service views stores.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`StoreResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "name": "<name>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "phone": "<phone>",
      "email": "<email>",
      "workingDays": "<workingDays>",
      "openTime": "<openTime>",
      "closeTime": "<closeTime>",
      "slotDurationMinutes": 0,
      "maxBookingsPerSlot": 0,
      "latitude": 0.0,
      "longitude": 0.0,
      "active": false
    }
    ```
- Verify: After the write, call GET `/internal/v1/stores/{id}` or `/internal/v1/stores` to confirm the change.

##### GET `/internal/v1/stores/{id}/slots`

- Purpose: Slots
- Example: An internal service views stores.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Query parameters:
  - `date` (string, required)
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "start": "<date-time>",
        "end": "<date-time>",
        "available": false,
        "remaining": 0
      }
    ]
    ```
- Verify: After the write, call GET `/internal/v1/stores/{id}/slots` or `/internal/v1/stores/{id}` to confirm the change.

#### 08 - Internal Selling Request

##### GET `/internal/v1/selling-requests/stats`

- Purpose: stats
- Example: An internal service views statistics.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/selling-requests/stats` to confirm the change.

##### GET `/internal/v1/selling-requests/{id}`

- Purpose: Get
- Example: An internal service views a selling request.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK (`AdminDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "internalNotes": "<internalNotes>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "offerMadeBy": "<uuid>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "offerVersion": 0,
      "inspectionStartedAt": "<date-time>",
      "inspectionCompletedAt": "<date-time>",
      "inspectedBy": "<uuid>",
      "inspectionResult": "<inspectionResult>",
      "inspectionFindings": "<inspectionFindings>",
      "inspectionTests": {},
      "inspectionPhotos": [
        "<inspectionPhotos>"
      ],
      "collectedBy": "<uuid>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "allowedTransitions": [
        "<allowedTransitions>"
      ],
      "genericTransitions": [
        "<genericTransitions>"
      ],
      "timeline": [
        {
          "id": "<uuid>",
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "internalNote": "<internalNote>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "audit": [
        {
          "id": "<uuid>",
          "action": "<action>",
          "actorId": "<uuid>",
          "actorRole": "<actorRole>",
          "details": "<details>",
          "createdAt": "<date-time>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/internal/v1/selling-requests/{id}` or `/internal/v1/selling-requests` to confirm the change.

#### 09 - Media Content

##### GET `/api/v1/admin/homepage/banners`

- Purpose: Admin banners
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "title": "<title>",
        "imageMediaId": "<uuid>",
        "imageUrl": "<imageUrl>",
        "targetUrl": "<targetUrl>",
        "startsAt": "<date-time>",
        "endsAt": "<date-time>",
        "displayOrder": 0,
        "active": false,
        "createdBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/banners` to confirm the change.

##### POST `/api/v1/admin/homepage/banners`

- Purpose: Create banner
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`BannerRequest`)
  - Fields:
    - `title` (string, no)
    - `imageMediaId` (string, no) format=uuid
    - `targetUrl` (string, no)
    - `startsAt` (string, no)
    - `endsAt` (string, no)
    - `displayOrder` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "title": "<title>",
      "imageMediaId": "<uuid>",
      "targetUrl": "<targetUrl>",
      "startsAt": "<startsAt>",
      "endsAt": "<endsAt>",
      "displayOrder": 0
    }
    ```
- Responses:
  - `200`: OK (`BannerResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "title": "<title>",
      "imageMediaId": "<uuid>",
      "imageUrl": "<imageUrl>",
      "targetUrl": "<targetUrl>",
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "displayOrder": 0,
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/banners` to confirm the change.

##### PUT `/api/v1/admin/homepage/banners/{id}`

- Purpose: Update banner
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`BannerRequest`)
  - Fields:
    - `title` (string, no)
    - `imageMediaId` (string, no) format=uuid
    - `targetUrl` (string, no)
    - `startsAt` (string, no)
    - `endsAt` (string, no)
    - `displayOrder` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "title": "<title>",
      "imageMediaId": "<uuid>",
      "targetUrl": "<targetUrl>",
      "startsAt": "<startsAt>",
      "endsAt": "<endsAt>",
      "displayOrder": 0
    }
    ```
- Responses:
  - `200`: OK (`BannerResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "title": "<title>",
      "imageMediaId": "<uuid>",
      "imageUrl": "<imageUrl>",
      "targetUrl": "<targetUrl>",
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "displayOrder": 0,
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/banners/{id}` or `/api/v1/admin/homepage/banners` to confirm the change.

##### PATCH `/api/v1/admin/homepage/banners/{id}/active`

- Purpose: Set banner active
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`BannerResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "title": "<title>",
      "imageMediaId": "<uuid>",
      "imageUrl": "<imageUrl>",
      "targetUrl": "<targetUrl>",
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "displayOrder": 0,
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/banners/{id}/active` or `/api/v1/admin/homepage/banners/{id}` to confirm the change.

##### GET `/api/v1/admin/homepage/campaigns`

- Purpose: Admin campaigns
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "name": "<name>",
        "description": "<description>",
        "startsAt": "<date-time>",
        "endsAt": "<date-time>",
        "active": false,
        "createdBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/campaigns` to confirm the change.

##### POST `/api/v1/admin/homepage/campaigns`

- Purpose: Create campaign
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`CampaignRequest`)
  - Fields:
    - `name` (string, no)
    - `description` (string, no)
    - `startsAt` (string, no)
    - `endsAt` (string, no)
  - Sample request body:
    ```json
    {
      "name": "<name>",
      "description": "<description>",
      "startsAt": "<startsAt>",
      "endsAt": "<endsAt>"
    }
    ```
- Responses:
  - `200`: OK (`CampaignResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "name": "<name>",
      "description": "<description>",
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/campaigns` to confirm the change.

##### PUT `/api/v1/admin/homepage/campaigns/{id}`

- Purpose: Update campaign
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`CampaignRequest`)
  - Fields:
    - `name` (string, no)
    - `description` (string, no)
    - `startsAt` (string, no)
    - `endsAt` (string, no)
  - Sample request body:
    ```json
    {
      "name": "<name>",
      "description": "<description>",
      "startsAt": "<startsAt>",
      "endsAt": "<endsAt>"
    }
    ```
- Responses:
  - `200`: OK (`CampaignResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "name": "<name>",
      "description": "<description>",
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/campaigns/{id}` or `/api/v1/admin/homepage/campaigns` to confirm the change.

##### PATCH `/api/v1/admin/homepage/campaigns/{id}/active`

- Purpose: Set campaign active
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`CampaignResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "name": "<name>",
      "description": "<description>",
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/campaigns/{id}/active` or `/api/v1/admin/homepage/campaigns/{id}` to confirm the change.

##### GET `/api/v1/admin/homepage/sections`

- Purpose: Admin sections
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "sectionKey": "<sectionKey>",
        "title": "<title>",
        "sectionType": "<sectionType>",
        "displayOrder": 0,
        "startsAt": "<date-time>",
        "endsAt": "<date-time>",
        "active": false,
        "createdBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "items": [
          {
            "id": "<uuid>",
            "productId": "<uuid>",
            "categoryId": "<uuid>",
            "bannerId": "<uuid>",
            "campaignId": "<uuid>",
            "mediaId": "<uuid>",
            "displayOrder": 0,
            "active": false
          }
        ]
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/sections` to confirm the change.

##### POST `/api/v1/admin/homepage/sections`

- Purpose: Create section
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`SectionRequest`)
  - Fields:
    - `sectionKey` (string, no)
    - `title` (string, no)
    - `sectionType` (string, no)
    - `displayOrder` (integer, no) format=int32
    - `startsAt` (string, no)
    - `endsAt` (string, no)
  - Sample request body:
    ```json
    {
      "sectionKey": "<sectionKey>",
      "title": "<title>",
      "sectionType": "<sectionType>",
      "displayOrder": 0,
      "startsAt": "<startsAt>",
      "endsAt": "<endsAt>"
    }
    ```
- Responses:
  - `200`: OK (`SectionResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sectionKey": "<sectionKey>",
      "title": "<title>",
      "sectionType": "<sectionType>",
      "displayOrder": 0,
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "bannerId": "<uuid>",
          "campaignId": "<uuid>",
          "mediaId": "<uuid>",
          "displayOrder": 0,
          "active": false
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/sections` to confirm the change.

##### PUT `/api/v1/admin/homepage/sections/{id}`

- Purpose: Update section
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`SectionRequest`)
  - Fields:
    - `sectionKey` (string, no)
    - `title` (string, no)
    - `sectionType` (string, no)
    - `displayOrder` (integer, no) format=int32
    - `startsAt` (string, no)
    - `endsAt` (string, no)
  - Sample request body:
    ```json
    {
      "sectionKey": "<sectionKey>",
      "title": "<title>",
      "sectionType": "<sectionType>",
      "displayOrder": 0,
      "startsAt": "<startsAt>",
      "endsAt": "<endsAt>"
    }
    ```
- Responses:
  - `200`: OK (`SectionResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sectionKey": "<sectionKey>",
      "title": "<title>",
      "sectionType": "<sectionType>",
      "displayOrder": 0,
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "bannerId": "<uuid>",
          "campaignId": "<uuid>",
          "mediaId": "<uuid>",
          "displayOrder": 0,
          "active": false
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/sections/{id}` or `/api/v1/admin/homepage/sections` to confirm the change.

##### PATCH `/api/v1/admin/homepage/sections/{id}/active`

- Purpose: Set section active
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`SectionResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sectionKey": "<sectionKey>",
      "title": "<title>",
      "sectionType": "<sectionType>",
      "displayOrder": 0,
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "bannerId": "<uuid>",
          "campaignId": "<uuid>",
          "mediaId": "<uuid>",
          "displayOrder": 0,
          "active": false
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/sections/{id}/active` or `/api/v1/admin/homepage/sections/{id}` to confirm the change.

##### POST `/api/v1/admin/homepage/sections/{id}/items`

- Purpose: Add item
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`SectionItemRequest`)
  - Fields:
    - `productId` (string, no) format=uuid
    - `categoryId` (string, no) format=uuid
    - `bannerId` (string, no) format=uuid
    - `campaignId` (string, no) format=uuid
    - `mediaId` (string, no) format=uuid
    - `displayOrder` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "productId": "<uuid>",
      "categoryId": "<uuid>",
      "bannerId": "<uuid>",
      "campaignId": "<uuid>",
      "mediaId": "<uuid>",
      "displayOrder": 0
    }
    ```
- Responses:
  - `200`: OK (`SectionResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sectionKey": "<sectionKey>",
      "title": "<title>",
      "sectionType": "<sectionType>",
      "displayOrder": 0,
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "bannerId": "<uuid>",
          "campaignId": "<uuid>",
          "mediaId": "<uuid>",
          "displayOrder": 0,
          "active": false
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/sections/{id}/items` or `/api/v1/admin/homepage/sections/{id}` to confirm the change.

##### DELETE `/api/v1/admin/homepage/sections/{sectionId}/items/{itemId}`

- Purpose: Remove item
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Destructive: yes. This deletes data.
- Path parameters:
  - `sectionId` (string, required): ID from a previous response.
  - `itemId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`SectionResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sectionKey": "<sectionKey>",
      "title": "<title>",
      "sectionType": "<sectionType>",
      "displayOrder": 0,
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "bannerId": "<uuid>",
          "campaignId": "<uuid>",
          "mediaId": "<uuid>",
          "displayOrder": 0,
          "active": false
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/sections/{sectionId}/items/{itemId}` or `/api/v1/admin/homepage/sections/{sectionId}/items` to confirm the change.

##### PATCH `/api/v1/admin/homepage/sections/{sectionId}/items/{itemId}/active`

- Purpose: Set item active
- Example: An admin loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `sectionId` (string, required): ID from a previous response.
  - `itemId` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`SectionResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "sectionKey": "<sectionKey>",
      "title": "<title>",
      "sectionType": "<sectionType>",
      "displayOrder": 0,
      "startsAt": "<date-time>",
      "endsAt": "<date-time>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "bannerId": "<uuid>",
          "campaignId": "<uuid>",
          "mediaId": "<uuid>",
          "displayOrder": 0,
          "active": false
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/homepage/sections/{sectionId}/items/{itemId}/active` or `/api/v1/admin/homepage/sections/{sectionId}/items/{itemId}` to confirm the change.

##### GET `/api/v1/admin/media`

- Purpose: list_2
- Example: An admin views media.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `query` (string, optional)
  - `visibility` (string, optional)
  - `category` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/media` to confirm the change.

##### POST `/api/v1/admin/media`

- Purpose: Upload
- Example: An admin manages media.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Query parameters:
  - `title` (string, optional)
  - `altText` (string, optional)
  - `category` (string, optional)
  - `visibility` (string, optional); default: PUBLIC
- Request body: `multipart/form-data`
  - Use the Swagger file picker for file fields. Do not type a JSON body.
- Responses:
  - `200`: OK (`MediaResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "storageKey": "<storageKey>",
      "originalFilename": "<originalFilename>",
      "contentType": "<contentType>",
      "sizeBytes": 0,
      "title": "<title>",
      "altText": "<altText>",
      "category": "<category>",
      "visibility": "<visibility>",
      "metadata": "<metadata>",
      "active": false,
      "uploadedBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "referenceCount": 0,
      "contentUrl": "<contentUrl>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/media` to confirm the change.

##### DELETE `/api/v1/admin/media/{id}`

- Purpose: Delete
- Example: An admin manages media.
- Auth: Bearer JWT (Authorize). Protected.
- Destructive: yes. This deletes data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/media/{id}` or `/api/v1/admin/media` to confirm the change.

##### GET `/api/v1/admin/media/{id}`

- Purpose: Get
- Example: An admin views media.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`MediaResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "storageKey": "<storageKey>",
      "originalFilename": "<originalFilename>",
      "contentType": "<contentType>",
      "sizeBytes": 0,
      "title": "<title>",
      "altText": "<altText>",
      "category": "<category>",
      "visibility": "<visibility>",
      "metadata": "<metadata>",
      "active": false,
      "uploadedBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "referenceCount": 0,
      "contentUrl": "<contentUrl>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/media/{id}` or `/api/v1/admin/media` to confirm the change.

##### PUT `/api/v1/admin/media/{id}`

- Purpose: Update metadata
- Example: An admin manages media.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`MediaMetadataRequest`)
  - Fields:
    - `title` (string, no)
    - `altText` (string, no)
    - `category` (string, no)
    - `metadata` (object, no)
  - Sample request body:
    ```json
    {
      "title": "<title>",
      "altText": "<altText>",
      "category": "<category>",
      "metadata": {}
    }
    ```
- Responses:
  - `200`: OK (`MediaResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "storageKey": "<storageKey>",
      "originalFilename": "<originalFilename>",
      "contentType": "<contentType>",
      "sizeBytes": 0,
      "title": "<title>",
      "altText": "<altText>",
      "category": "<category>",
      "visibility": "<visibility>",
      "metadata": "<metadata>",
      "active": false,
      "uploadedBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "referenceCount": 0,
      "contentUrl": "<contentUrl>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/media/{id}` or `/api/v1/admin/media` to confirm the change.

##### PATCH `/api/v1/admin/media/{id}/active`

- Purpose: Set active
- Example: An admin manages media.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`MediaResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "storageKey": "<storageKey>",
      "originalFilename": "<originalFilename>",
      "contentType": "<contentType>",
      "sizeBytes": 0,
      "title": "<title>",
      "altText": "<altText>",
      "category": "<category>",
      "visibility": "<visibility>",
      "metadata": "<metadata>",
      "active": false,
      "uploadedBy": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "referenceCount": 0,
      "contentUrl": "<contentUrl>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/media/{id}/active` or `/api/v1/admin/media/{id}` to confirm the change.

##### GET `/api/v1/homepage`

- Purpose: Public homepage
- Example: A buyer loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "sectionKey": "<sectionKey>",
        "title": "<title>",
        "sectionType": "<sectionType>",
        "displayOrder": 0,
        "startsAt": "<date-time>",
        "endsAt": "<date-time>",
        "active": false,
        "createdBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "items": [
          {
            "id": "<uuid>",
            "productId": "<uuid>",
            "categoryId": "<uuid>",
            "bannerId": "<uuid>",
            "campaignId": "<uuid>",
            "mediaId": "<uuid>",
            "displayOrder": 0,
            "active": false
          }
        ]
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/homepage` to confirm the change.

##### GET `/api/v1/homepage/banners`

- Purpose: Public banners
- Example: A buyer loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "title": "<title>",
        "imageMediaId": "<uuid>",
        "imageUrl": "<imageUrl>",
        "targetUrl": "<targetUrl>",
        "startsAt": "<date-time>",
        "endsAt": "<date-time>",
        "displayOrder": 0,
        "active": false,
        "createdBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/homepage/banners` to confirm the change.

##### GET `/api/v1/homepage/campaigns`

- Purpose: Public campaigns
- Example: A buyer loads homepage data.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "name": "<name>",
        "description": "<description>",
        "startsAt": "<date-time>",
        "endsAt": "<date-time>",
        "active": false,
        "createdBy": "<uuid>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/homepage/campaigns` to confirm the change.

##### GET `/api/v1/media/{id}/content`

- Purpose: Content
- Example: A buyer downloads file content.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`string`)
  - Example success body for `200`:
    ```json
    "<string>"
    ```
- Verify: After the write, call GET `/api/v1/media/{id}/content` or `/api/v1/media/{id}` to confirm the change.

#### 10 - Repair

##### POST `/api/v1/repairs`

- Purpose: Book
- Example: A buyer creates or submits repairs.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`RepairBookingRequest`)
  - Fields:
    - `device` (string, no)
    - `issue` (string, no)
    - `storeId` (string, no) format=uuid
    - `date` (string, no) format=date
    - `slot` (string, no)
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "device": "<device>",
      "issue": "<issue>",
      "storeId": "<uuid>",
      "date": "<date>",
      "slot": "<slot>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`RepairBookingResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "device": "<device>",
      "issue": "<issue>",
      "estimate": 0.0,
      "status": "<status>",
      "date": "<date>",
      "slot": "<slot>"
    }
    ```
- Verify: After the write, call GET `/api/v1/repairs` to confirm the change.

##### GET `/api/v1/repairs/mine`

- Purpose: Mine
- Example: A buyer views the current user data.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "device": "<device>",
        "issue": "<issue>",
        "estimate": 0.0,
        "status": "<status>",
        "date": "<date>",
        "slot": "<slot>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/repairs/mine` to confirm the change.

##### POST `/api/v1/repairs/{id}/estimate`

- Purpose: Estimate
- Example: A buyer creates or submits estimate.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`RepairEstimateRequest`)
  - Fields:
    - `approved` (boolean, no)
  - Sample request body:
    ```json
    {
      "approved": false
    }
    ```
- Responses:
  - `200`: OK (`RepairBookingResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "device": "<device>",
      "issue": "<issue>",
      "estimate": 0.0,
      "status": "<status>",
      "date": "<date>",
      "slot": "<slot>"
    }
    ```
- Verify: After the write, call GET `/api/v1/repairs/{id}/estimate` or `/api/v1/repairs/{id}` to confirm the change.

#### 11 - Selling Request

##### GET `/api/v1/selling-requests`

- Purpose: List
- Example: A seller views a selling request.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `query` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 10
- Responses:
  - `200`: OK (`PageResponseCustomerSummary`)
- Verify: After the write, call GET `/api/v1/selling-requests` to confirm the change.

##### POST `/api/v1/selling-requests`

- Purpose: Create
- Example: A seller creates or submits a selling request.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`CreateSellingRequest`)
  - Fields:
    - `deviceCategory` (string, no)
    - `brand` (string, no)
    - `model` (string, no)
    - `variant` (string, no)
    - `storage` (string, no)
    - `purchaseYear` (integer, no) format=int32
    - `imeiSerial` (string, no)
    - `conditionChecklist` (object, no)
    - `accessories` (array, no)
    - `customerNotes` (string, no)
    - `visitType` (string, no)
    - `preferredStoreId` (string, no) format=uuid
    - `preferredStart` (string, no) format=date-time
    - `preferredEnd` (string, no) format=date-time
    - `addressLine1` (string, no)
    - `addressLine2` (string, no)
    - `city` (string, no)
    - `state` (string, no)
    - `pincode` (string, no)
    - `customerName` (string, no)
    - `customerPhone` (string, no)
    - `customerEmail` (string, no)
  - Sample request body:
    ```json
    {
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiSerial": "<imeiSerial>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>"
    }
    ```
- Responses:
  - `200`: OK (`CustomerDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiMasked": "<imeiMasked>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "inspectionCompletedAt": "<date-time>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "canAcceptOffer": false,
      "canDeclineOffer": false,
      "canCancel": false,
      "timeline": [
        {
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/selling-requests` to confirm the change.

##### GET `/api/v1/selling-requests/{id}`

- Purpose: Get
- Example: A seller views a selling request.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`CustomerDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiMasked": "<imeiMasked>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "inspectionCompletedAt": "<date-time>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "canAcceptOffer": false,
      "canDeclineOffer": false,
      "canCancel": false,
      "timeline": [
        {
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/selling-requests/{id}` or `/api/v1/selling-requests` to confirm the change.

##### POST `/api/v1/selling-requests/{id}/attachments`

- Purpose: Upload attachment
- Example: A seller creates or submits attachments.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Query parameters:
  - `attachmentType` (string, optional)
- Request body: `multipart/form-data`
  - Use the Swagger file picker for file fields. Do not type a JSON body.
- Responses:
  - `200`: OK (`AttachmentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "attachmentType": "<attachmentType>",
      "originalFilename": "<originalFilename>",
      "contentType": "<contentType>",
      "sizeBytes": 0,
      "createdAt": "<date-time>",
      "downloadUrl": "<downloadUrl>"
    }
    ```
- Verify: After the write, call GET `/api/v1/selling-requests/{id}/attachments` or `/api/v1/selling-requests/{id}` to confirm the change.

##### DELETE `/api/v1/selling-requests/{id}/attachments/{attachmentId}`

- Purpose: Delete attachment
- Example: A seller removes attachments.
- Auth: Bearer JWT (Authorize). Protected.
- Destructive: yes. This deletes data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
  - `attachmentId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/selling-requests/{id}/attachments/{attachmentId}` or `/api/v1/selling-requests/{id}/attachments` to confirm the change.

##### GET `/api/v1/selling-requests/{id}/attachments/{attachmentId}/download`

- Purpose: Download attachment
- Example: A seller views download.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
  - `attachmentId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`string`)
  - Example success body for `200`:
    ```json
    "<string>"
    ```
- Verify: After the write, call GET `/api/v1/selling-requests/{id}/attachments/{attachmentId}/download` or `/api/v1/selling-requests/{id}/attachments/{attachmentId}` to confirm the change.

##### POST `/api/v1/selling-requests/{id}/cancel`

- Purpose: Cancel
- Example: A seller creates or submits cancel.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`CancelRequest`)
  - Fields:
    - `reason` (string, no)
  - Sample request body:
    ```json
    {
      "reason": "<reason>"
    }
    ```
- Responses:
  - `200`: OK (`CustomerDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "requestReference": "<requestReference>",
      "customerId": "<uuid>",
      "status": "<status>",
      "deviceCategory": "<deviceCategory>",
      "brand": "<brand>",
      "model": "<model>",
      "variant": "<variant>",
      "storage": "<storage>",
      "purchaseYear": 0,
      "imeiMasked": "<imeiMasked>",
      "conditionChecklist": {},
      "accessories": [
        "<accessories>"
      ],
      "customerNotes": "<customerNotes>",
      "visitType": "<visitType>",
      "preferredStoreId": "<uuid>",
      "preferredStart": "<date-time>",
      "preferredEnd": "<date-time>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "customerName": "<customerName>",
      "customerPhone": "<customerPhone>",
      "customerEmail": "<customerEmail>",
      "customerVisibleMessage": "<customerVisibleMessage>",
      "offerAmount": 0.0,
      "offerCurrency": "<offerCurrency>",
      "offerNotes": "<offerNotes>",
      "offerMadeAt": "<date-time>",
      "customerDecision": "<customerDecision>",
      "customerDecisionAt": "<date-time>",
      "customerDecisionNote": "<customerDecisionNote>",
      "inspectionCompletedAt": "<date-time>",
      "collectedAt": "<date-time>",
      "collectionReceipt": "<collectionReceipt>",
      "rejectionReason": "<rejectionReason>",
      "cancellationReason": "<cancellationReason>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "canAcceptOffer": false,
      "canDeclineOffer": false,
      "canCancel": false,
      "timeline": [
        {
          "fromStatus": "<fromStatus>",
          "toStatus": "<toStatus>",
          "description": "<description>",
          "occurredAt": "<date-time>"
        }
      ],
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "visibility": "<visibility>",
          "message": "<message>",
          "createdAt": "<date-time>"
        }
      ],
      "attachments": [
        {
          "id": "<uuid>",
          "attachmentType": "<attachmentType>",
          "originalFilename": "<originalFilename>",
          "contentType": "<contentType>",
          "sizeBytes": 0,
          "createdAt": "<date-time>",
          "downloadUrl": "<downloadUrl>"
        }
      ],
      "appointment": {
        "id": "<uuid>",
        "sellingRequestId": "<uuid>",
        "sellingRequestReference": "<sellingRequestReference>",
        "customerId": "<uuid>",
        "customerName": "<customerName>",
        "customerPhone": "<customerPhone>",
        "storeId": "<uuid>",
        "storeName": "<storeName>",
        "storeCity": "<storeCity>",
        "storeAddress": "<storeAddress>",
        "storePhone": "<storePhone>",
        "visitType": "<visitType>",
        "status": "<status>",
        "scheduledStart": "<date-time>",
        "scheduledEnd": "<date-time>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "notes": "<notes>",
        "rescheduleCount": 0,
        "cancellationReason": "<cancellationReason>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>",
        "history": [
          {
            "id": "<uuid>",
            "event": "<event>",
            "previousStart": "<date-time>",
            "newStart": "<date-time>",
            "previousStoreId": "<uuid>",
            "newStoreId": "<uuid>",
            "reason": "<reason>",
            "actorId": "<uuid>",
            "actorRole": "<actorRole>",
            "occurredAt": "<date-time>"
          }
        ]
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/selling-requests/{id}/cancel` or `/api/v1/selling-requests/{id}` to confirm the change.

#### 12 - Store

##### GET `/api/v1/stores`

- Purpose: List
- Example: A buyer views stores.
- Auth: Public (no token needed at gateway).
- Read-only.
- Query parameters:
  - `city` (string, optional)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "code": "<code>",
        "name": "<name>",
        "addressLine1": "<addressLine1>",
        "addressLine2": "<addressLine2>",
        "city": "<city>",
        "state": "<state>",
        "pincode": "<pincode>",
        "phone": "<phone>",
        "email": "<email>",
        "workingDays": "<workingDays>",
        "openTime": "<openTime>",
        "closeTime": "<closeTime>",
        "slotDurationMinutes": 0,
        "maxBookingsPerSlot": 0,
        "latitude": 0.0,
        "longitude": 0.0,
        "active": false
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/stores` to confirm the change.

##### GET `/api/v1/stores/{id}`

- Purpose: Get
- Example: A buyer views stores.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`StoreResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "code": "<code>",
      "name": "<name>",
      "addressLine1": "<addressLine1>",
      "addressLine2": "<addressLine2>",
      "city": "<city>",
      "state": "<state>",
      "pincode": "<pincode>",
      "phone": "<phone>",
      "email": "<email>",
      "workingDays": "<workingDays>",
      "openTime": "<openTime>",
      "closeTime": "<closeTime>",
      "slotDurationMinutes": 0,
      "maxBookingsPerSlot": 0,
      "latitude": 0.0,
      "longitude": 0.0,
      "active": false
    }
    ```
- Verify: After the write, call GET `/api/v1/stores/{id}` or `/api/v1/stores` to confirm the change.

##### GET `/api/v1/stores/{id}/slots`

- Purpose: Slots
- Example: A buyer views stores.
- Auth: Public (no token needed at gateway).
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Query parameters:
  - `date` (string, required)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "start": "<date-time>",
        "end": "<date-time>",
        "available": false,
        "remaining": 0
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/stores/{id}/slots` or `/api/v1/stores/{id}` to confirm the change.

#### 13 - Supplier Procurement

##### GET `/api/v1/admin/procurement/reports`

- Purpose: report
- Example: An admin views a report.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `from` (string, optional)
  - `to` (string, optional)
  - `supplierId` (string, optional)
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/procurement/reports` to confirm the change.

##### GET `/api/v1/admin/purchase-order-receipts/{receiptId}`

- Purpose: Get receipt
- Example: An admin views purchase order receipts.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `receiptId` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ReceiptResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "receiptReference": "<receiptReference>",
      "purchaseOrderId": "<uuid>",
      "idempotencyKey": "<idempotencyKey>",
      "status": "<status>",
      "failureReason": "<failureReason>",
      "receivedBy": "<uuid>",
      "receivedAt": "<date-time>",
      "notes": "<notes>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/purchase-order-receipts/{receiptId}` or `/api/v1/admin/purchase-order-receipts` to confirm the change.

##### GET `/api/v1/admin/purchase-orders`

- Purpose: listPurchaseOrders
- Example: An admin views a purchase order.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `supplierId` (string, optional)
  - `status` (string, optional)
  - `poId` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/purchase-orders` to confirm the change.

##### POST `/api/v1/admin/purchase-orders`

- Purpose: Create purchase order
- Example: An admin creates or submits a purchase order.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`PurchaseOrderRequest`)
  - Fields:
    - `supplierId` (string, no) format=uuid
    - `currency` (string, no)
    - `shippingAmount` (number, no)
    - `expectedDelivery` (string, no)
    - `warehouseId` (string, no) format=uuid
    - `notes` (string, no)
    - `items` (array, no)
    - `items[].productId` (string, no) format=uuid
    - `items[].sku` (string, no)
    - `items[].description` (string, no)
    - `items[].deviceCategory` (string, no)
    - `items[].brand` (string, no)
    - `items[].model` (string, no)
    - `items[].conditionGrade` (string, no)
    - `items[].serialNumbers` (array, no)
    - `items[].imeiNumbers` (array, no)
    - `items[].quantityOrdered` (integer, no) format=int32
    - `items[].unitCost` (number, no)
    - `items[].taxRate` (number, no)
  - Sample request body:
    ```json
    {
      "supplierId": "<uuid>",
      "currency": "<currency>",
      "shippingAmount": 0.0,
      "expectedDelivery": "<expectedDelivery>",
      "warehouseId": "<uuid>",
      "notes": "<notes>",
      "items": [
        {
          "productId": "<uuid>",
          "sku": "<sku>",
          "description": "<description>",
          "deviceCategory": "<deviceCategory>",
          "brand": "<brand>",
          "model": "<model>",
          "conditionGrade": "<conditionGrade>",
          "serialNumbers": [
            "<serialNumbers>"
          ],
          "imeiNumbers": [
            "<imeiNumbers>"
          ],
          "quantityOrdered": 0,
          "unitCost": 0.0,
          "taxRate": 0.0
        }
      ]
    }
    ```
- Responses:
  - `200`: OK (`PurchaseOrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "poNumber": "<poNumber>",
      "supplierId": "<uuid>",
      "status": "<status>",
      "currency": "<currency>",
      "subtotal": 0.0,
      "taxAmount": 0.0,
      "shippingAmount": 0.0,
      "totalAmount": 0.0,
      "expectedDelivery": "<date>",
      "warehouseId": "<uuid>",
      "notes": "<notes>",
      "createdBy": "<uuid>",
      "approvedBy": "<uuid>",
      "approvedAt": "<date-time>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "description": "<description>",
          "deviceCategory": "<deviceCategory>",
          "brand": "<brand>",
          "model": "<model>",
          "conditionGrade": "<conditionGrade>",
          "quantityOrdered": 0,
          "quantityReceived": 0,
          "unitCost": 0.0,
          "taxRate": 0.0,
          "lineTotal": 0.0
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/purchase-orders` to confirm the change.

##### GET `/api/v1/admin/purchase-orders/{id}`

- Purpose: Get purchase order
- Example: An admin views a purchase order.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`PurchaseOrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "poNumber": "<poNumber>",
      "supplierId": "<uuid>",
      "status": "<status>",
      "currency": "<currency>",
      "subtotal": 0.0,
      "taxAmount": 0.0,
      "shippingAmount": 0.0,
      "totalAmount": 0.0,
      "expectedDelivery": "<date>",
      "warehouseId": "<uuid>",
      "notes": "<notes>",
      "createdBy": "<uuid>",
      "approvedBy": "<uuid>",
      "approvedAt": "<date-time>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "description": "<description>",
          "deviceCategory": "<deviceCategory>",
          "brand": "<brand>",
          "model": "<model>",
          "conditionGrade": "<conditionGrade>",
          "quantityOrdered": 0,
          "quantityReceived": 0,
          "unitCost": 0.0,
          "taxRate": 0.0,
          "lineTotal": 0.0
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/purchase-orders/{id}` or `/api/v1/admin/purchase-orders` to confirm the change.

##### POST `/api/v1/admin/purchase-orders/{id}/approve`

- Purpose: Approve
- Example: An admin approves a device.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`PurchaseOrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "poNumber": "<poNumber>",
      "supplierId": "<uuid>",
      "status": "<status>",
      "currency": "<currency>",
      "subtotal": 0.0,
      "taxAmount": 0.0,
      "shippingAmount": 0.0,
      "totalAmount": 0.0,
      "expectedDelivery": "<date>",
      "warehouseId": "<uuid>",
      "notes": "<notes>",
      "createdBy": "<uuid>",
      "approvedBy": "<uuid>",
      "approvedAt": "<date-time>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "description": "<description>",
          "deviceCategory": "<deviceCategory>",
          "brand": "<brand>",
          "model": "<model>",
          "conditionGrade": "<conditionGrade>",
          "quantityOrdered": 0,
          "quantityReceived": 0,
          "unitCost": 0.0,
          "taxRate": 0.0,
          "lineTotal": 0.0
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/purchase-orders/{id}/approve` or `/api/v1/admin/purchase-orders/{id}` to confirm the change.

##### POST `/api/v1/admin/purchase-orders/{id}/cancel`

- Purpose: Cancel
- Example: An admin creates or submits cancel.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`PurchaseOrderResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "poNumber": "<poNumber>",
      "supplierId": "<uuid>",
      "status": "<status>",
      "currency": "<currency>",
      "subtotal": 0.0,
      "taxAmount": 0.0,
      "shippingAmount": 0.0,
      "totalAmount": 0.0,
      "expectedDelivery": "<date>",
      "warehouseId": "<uuid>",
      "notes": "<notes>",
      "createdBy": "<uuid>",
      "approvedBy": "<uuid>",
      "approvedAt": "<date-time>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "productId": "<uuid>",
          "sku": "<sku>",
          "description": "<description>",
          "deviceCategory": "<deviceCategory>",
          "brand": "<brand>",
          "model": "<model>",
          "conditionGrade": "<conditionGrade>",
          "quantityOrdered": 0,
          "quantityReceived": 0,
          "unitCost": 0.0,
          "taxRate": 0.0,
          "lineTotal": 0.0
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/purchase-orders/{id}/cancel` or `/api/v1/admin/purchase-orders/{id}` to confirm the change.

##### GET `/api/v1/admin/purchase-orders/{id}/receipts`

- Purpose: List receipts
- Example: An admin views receipts.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "receiptReference": "<receiptReference>",
        "purchaseOrderId": "<uuid>",
        "idempotencyKey": "<idempotencyKey>",
        "status": "<status>",
        "failureReason": "<failureReason>",
        "receivedBy": "<uuid>",
        "receivedAt": "<date-time>",
        "notes": "<notes>",
        "items": [
          {}
        ]
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/purchase-orders/{id}/receipts` or `/api/v1/admin/purchase-orders/{id}` to confirm the change.

##### POST `/api/v1/admin/purchase-orders/{id}/receipts`

- Purpose: Receive
- Example: An admin records a receipt.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`ReceiveRequest`)
  - Fields:
    - `idempotencyKey` (string, no)
    - `notes` (string, no)
    - `items` (array, no)
    - `items[].purchaseOrderItemId` (string, no) format=uuid
    - `items[].quantityReceived` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "idempotencyKey": "<idempotencyKey>",
      "notes": "<notes>",
      "items": [
        {
          "purchaseOrderItemId": "<uuid>",
          "quantityReceived": 0
        }
      ]
    }
    ```
- Responses:
  - `200`: OK (`ReceiptResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "receiptReference": "<receiptReference>",
      "purchaseOrderId": "<uuid>",
      "idempotencyKey": "<idempotencyKey>",
      "status": "<status>",
      "failureReason": "<failureReason>",
      "receivedBy": "<uuid>",
      "receivedAt": "<date-time>",
      "notes": "<notes>",
      "items": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/purchase-orders/{id}/receipts` or `/api/v1/admin/purchase-orders/{id}` to confirm the change.

##### GET `/api/v1/admin/supplier-payments`

- Purpose: List payments
- Example: An admin views supplier payments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `supplierId` (string, optional)
  - `purchaseOrderId` (string, optional)
  - `status` (string, optional)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "paymentReference": "<paymentReference>",
        "supplierId": "<uuid>",
        "purchaseOrderId": "<uuid>",
        "amount": 0.0,
        "currency": "<currency>",
        "method": "<method>",
        "providerReference": "<providerReference>",
        "status": "<status>",
        "paidAt": "<date-time>",
        "reconciledBy": "<uuid>",
        "reconciledAt": "<date-time>",
        "notes": "<notes>",
        "createdAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/supplier-payments` to confirm the change.

##### POST `/api/v1/admin/supplier-payments`

- Purpose: Record payment
- Example: An admin creates or submits supplier payments.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`SupplierPaymentRequest`)
  - Fields:
    - `supplierId` (string, no) format=uuid
    - `purchaseOrderId` (string, no) format=uuid
    - `amount` (number, no)
    - `currency` (string, no)
    - `method` (string, no)
    - `providerReference` (string, no)
    - `paidAt` (string, no) format=date-time
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "supplierId": "<uuid>",
      "purchaseOrderId": "<uuid>",
      "amount": 0.0,
      "currency": "<currency>",
      "method": "<method>",
      "providerReference": "<providerReference>",
      "paidAt": "<date-time>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`SupplierPaymentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "paymentReference": "<paymentReference>",
      "supplierId": "<uuid>",
      "purchaseOrderId": "<uuid>",
      "amount": 0.0,
      "currency": "<currency>",
      "method": "<method>",
      "providerReference": "<providerReference>",
      "status": "<status>",
      "paidAt": "<date-time>",
      "reconciledBy": "<uuid>",
      "reconciledAt": "<date-time>",
      "notes": "<notes>",
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/supplier-payments` to confirm the change.

##### POST `/api/v1/admin/supplier-payments/{id}/reconcile`

- Purpose: Reconcile payment
- Example: An admin creates or submits reconcile.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`SupplierPaymentResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "paymentReference": "<paymentReference>",
      "supplierId": "<uuid>",
      "purchaseOrderId": "<uuid>",
      "amount": 0.0,
      "currency": "<currency>",
      "method": "<method>",
      "providerReference": "<providerReference>",
      "status": "<status>",
      "paidAt": "<date-time>",
      "reconciledBy": "<uuid>",
      "reconciledAt": "<date-time>",
      "notes": "<notes>",
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/supplier-payments/{id}/reconcile` or `/api/v1/admin/supplier-payments/{id}` to confirm the change.

##### GET `/api/v1/admin/suppliers`

- Purpose: List suppliers
- Example: An admin views suppliers.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `query` (string, optional)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "supplierCode": "<supplierCode>",
        "name": "<name>",
        "contactPerson": "<contactPerson>",
        "email": "<email>",
        "phone": "<phone>",
        "address": "<address>",
        "gstin": "<gstin>",
        "paymentTerms": "<paymentTerms>",
        "active": false,
        "notes": "<notes>",
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/suppliers` to confirm the change.

##### POST `/api/v1/admin/suppliers`

- Purpose: Create supplier
- Example: An admin creates a supplier.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`SupplierRequest`)
  - Fields:
    - `supplierCode` (string, no)
    - `name` (string, no)
    - `contactPerson` (string, no)
    - `email` (string, no)
    - `phone` (string, no)
    - `address` (string, no)
    - `gstin` (string, no)
    - `paymentTerms` (string, no)
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "supplierCode": "<supplierCode>",
      "name": "<name>",
      "contactPerson": "<contactPerson>",
      "email": "<email>",
      "phone": "<phone>",
      "address": "<address>",
      "gstin": "<gstin>",
      "paymentTerms": "<paymentTerms>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`SupplierResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "supplierCode": "<supplierCode>",
      "name": "<name>",
      "contactPerson": "<contactPerson>",
      "email": "<email>",
      "phone": "<phone>",
      "address": "<address>",
      "gstin": "<gstin>",
      "paymentTerms": "<paymentTerms>",
      "active": false,
      "notes": "<notes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/suppliers` to confirm the change.

##### GET `/api/v1/admin/suppliers/{id}`

- Purpose: Get supplier
- Example: An admin views suppliers.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`SupplierResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "supplierCode": "<supplierCode>",
      "name": "<name>",
      "contactPerson": "<contactPerson>",
      "email": "<email>",
      "phone": "<phone>",
      "address": "<address>",
      "gstin": "<gstin>",
      "paymentTerms": "<paymentTerms>",
      "active": false,
      "notes": "<notes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/suppliers/{id}` or `/api/v1/admin/suppliers` to confirm the change.

##### PUT `/api/v1/admin/suppliers/{id}`

- Purpose: Update supplier
- Example: An admin updates a supplier.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`SupplierRequest`)
  - Fields:
    - `supplierCode` (string, no)
    - `name` (string, no)
    - `contactPerson` (string, no)
    - `email` (string, no)
    - `phone` (string, no)
    - `address` (string, no)
    - `gstin` (string, no)
    - `paymentTerms` (string, no)
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "supplierCode": "<supplierCode>",
      "name": "<name>",
      "contactPerson": "<contactPerson>",
      "email": "<email>",
      "phone": "<phone>",
      "address": "<address>",
      "gstin": "<gstin>",
      "paymentTerms": "<paymentTerms>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`SupplierResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "supplierCode": "<supplierCode>",
      "name": "<name>",
      "contactPerson": "<contactPerson>",
      "email": "<email>",
      "phone": "<phone>",
      "address": "<address>",
      "gstin": "<gstin>",
      "paymentTerms": "<paymentTerms>",
      "active": false,
      "notes": "<notes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/suppliers/{id}` or `/api/v1/admin/suppliers` to confirm the change.

##### PATCH `/api/v1/admin/suppliers/{id}/active`

- Purpose: Set supplier active
- Example: An admin manages a supplier.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`SupplierResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "supplierCode": "<supplierCode>",
      "name": "<name>",
      "contactPerson": "<contactPerson>",
      "email": "<email>",
      "phone": "<phone>",
      "address": "<address>",
      "gstin": "<gstin>",
      "paymentTerms": "<paymentTerms>",
      "active": false,
      "notes": "<notes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/suppliers/{id}/active` or `/api/v1/admin/suppliers/{id}` to confirm the change.

##### GET `/api/v1/admin/suppliers/{id}/history`

- Purpose: supplierHistory
- Example: An admin views suppliers.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/suppliers/{id}/history` or `/api/v1/admin/suppliers/{id}` to confirm the change.

##### GET `/internal/v1/procurement/stats`

- Purpose: internalStats
- Example: An internal service views statistics.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/procurement/stats` to confirm the change.

### Customer Support & Notification Service (port 8089)

Base URL through the gateway: `http://localhost:8080`.
Direct service URL: `http://localhost:8089` (use this for `/internal/**` and webhooks).
Swagger UI: `http://localhost:8089/swagger-ui.html` or gateway group `support`.

#### 01 - Admin Support

##### GET `/api/v1/admin/support/tickets`

- Purpose: List
- Example: An admin views support tickets.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `query` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK (`PageResponseTicketSummary`)
- Verify: After the write, call GET `/api/v1/admin/support/tickets` to confirm the change.

##### GET `/api/v1/admin/support/tickets/{id}`

- Purpose: Get
- Example: An admin views support tickets.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`TicketDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "ticketReference": "<ticketReference>",
      "userId": "<uuid>",
      "subject": "<subject>",
      "category": "<category>",
      "description": "<description>",
      "status": "<status>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "resolvedAt": "<date-time>",
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "message": "<message>",
          "internal": false,
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/support/tickets/{id}` or `/api/v1/admin/support/tickets` to confirm the change.

##### POST `/api/v1/admin/support/tickets/{id}/messages`

- Purpose: Add message
- Example: An admin creates a support ticket.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`AddMessageRequest`)
  - Fields:
    - `message` (string, no)
    - `internal` (boolean, no)
  - Sample request body:
    ```json
    {
      "message": "<message>",
      "internal": false
    }
    ```
- Responses:
  - `200`: OK (`TicketDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "ticketReference": "<ticketReference>",
      "userId": "<uuid>",
      "subject": "<subject>",
      "category": "<category>",
      "description": "<description>",
      "status": "<status>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "resolvedAt": "<date-time>",
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "message": "<message>",
          "internal": false,
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/support/tickets/{id}/messages` or `/api/v1/admin/support/tickets/{id}` to confirm the change.

##### PATCH `/api/v1/admin/support/tickets/{id}/status`

- Purpose: Update status
- Example: An admin updates a support ticket.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`UpdateStatusRequest`)
  - Fields:
    - `status` (string, no)
    - `note` (string, no)
  - Sample request body:
    ```json
    {
      "status": "<status>",
      "note": "<note>"
    }
    ```
- Responses:
  - `200`: OK (`TicketDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "ticketReference": "<ticketReference>",
      "userId": "<uuid>",
      "subject": "<subject>",
      "category": "<category>",
      "description": "<description>",
      "status": "<status>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "resolvedAt": "<date-time>",
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "message": "<message>",
          "internal": false,
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/support/tickets/{id}/status` or `/api/v1/admin/support/tickets/{id}` to confirm the change.

#### 02 - Internal Support

##### POST `/internal/v1/notifications`

- Purpose: Create notification
- Example: An internal service sends or creates a notification.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json` (`CreateNotificationRequest`)
  - Fields:
    - `userId` (string, no) format=uuid
    - `type` (string, no)
    - `title` (string, no)
    - `message` (string, no)
    - `relatedEntityType` (string, no)
    - `relatedEntityId` (string, no) format=uuid
    - `recipientEmail` (string, no)
    - `recipientMobile` (string, no)
    - `critical` (boolean, no)
  - Sample request body:
    ```json
    {
      "userId": "<uuid>",
      "type": "<type>",
      "title": "<title>",
      "message": "<message>",
      "relatedEntityType": "<relatedEntityType>",
      "relatedEntityId": "<uuid>",
      "recipientEmail": "<recipientEmail>",
      "recipientMobile": "<recipientMobile>",
      "critical": false
    }
    ```
- Responses:
  - `200`: OK (`NotificationResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "userId": "<uuid>",
      "type": "<type>",
      "title": "<title>",
      "message": "<message>",
      "relatedEntityType": "<relatedEntityType>",
      "relatedEntityId": "<uuid>",
      "accepted": false,
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/notifications` to confirm the change.

##### GET `/internal/v1/notifications/stats`

- Purpose: notificationStats
- Example: An internal service views statistics.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/notifications/stats` to confirm the change.

##### GET `/internal/v1/support/stats`

- Purpose: supportStats
- Example: An internal service views statistics.
- Auth: Public (no token needed at gateway).
- Read-only.
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/support/stats` to confirm the change.

#### 03 - Notification Admin

##### GET `/api/v1/admin/notification-delivery-logs`

- Purpose: List logs
- Example: An admin views notification delivery logs.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `channel` (string, optional)
  - `category` (string, optional)
  - `userId` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK (`PageResponseDeliveryResponse`)
- Verify: After the write, call GET `/api/v1/admin/notification-delivery-logs` to confirm the change.

##### GET `/api/v1/admin/notification-delivery-logs/{id}`

- Purpose: Get log
- Example: An admin views notification delivery logs.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`DeliveryResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "deliveryReference": "<deliveryReference>",
      "templateKey": "<templateKey>",
      "eventCategory": "<eventCategory>",
      "notificationType": "<notificationType>",
      "critical": false,
      "userId": "<uuid>",
      "recipientAddress": "<recipientAddress>",
      "channel": "<channel>",
      "subject": "<subject>",
      "body": "<body>",
      "status": "<status>",
      "attemptCount": 0,
      "maxRetries": 0,
      "retryIntervalSeconds": 0,
      "nextRetryAt": "<date-time>",
      "lastFailureReason": "<lastFailureReason>",
      "escalationLevel": 0,
      "escalatedAt": "<date-time>",
      "dedupeKey": "<dedupeKey>",
      "relatedEntityType": "<relatedEntityType>",
      "relatedEntityId": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "sentAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/notification-delivery-logs/{id}` or `/api/v1/admin/notification-delivery-logs` to confirm the change.

##### POST `/api/v1/admin/notification-delivery-logs/{id}/retry`

- Purpose: Retry
- Example: An admin creates or submits retry.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`DeliveryResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "deliveryReference": "<deliveryReference>",
      "templateKey": "<templateKey>",
      "eventCategory": "<eventCategory>",
      "notificationType": "<notificationType>",
      "critical": false,
      "userId": "<uuid>",
      "recipientAddress": "<recipientAddress>",
      "channel": "<channel>",
      "subject": "<subject>",
      "body": "<body>",
      "status": "<status>",
      "attemptCount": 0,
      "maxRetries": 0,
      "retryIntervalSeconds": 0,
      "nextRetryAt": "<date-time>",
      "lastFailureReason": "<lastFailureReason>",
      "escalationLevel": 0,
      "escalatedAt": "<date-time>",
      "dedupeKey": "<dedupeKey>",
      "relatedEntityType": "<relatedEntityType>",
      "relatedEntityId": "<uuid>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "sentAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/notification-delivery-logs/{id}/retry` or `/api/v1/admin/notification-delivery-logs/{id}` to confirm the change.

##### GET `/api/v1/admin/notifications/recipients`

- Purpose: List recipients
- Example: An admin views notifications.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "adminId": "<uuid>",
        "eventCategory": "<eventCategory>",
        "email": "<email>",
        "mobile": "<mobile>",
        "active": false
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/notifications/recipients` to confirm the change.

##### PUT `/api/v1/admin/notifications/recipients`

- Purpose: Save recipient
- Example: An admin updates notifications.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Request body: `application/json` (`AdminRecipientRequest`)
  - Fields:
    - `eventCategory` (string, no)
    - `email` (string, no)
    - `mobile` (string, no)
  - Sample request body:
    ```json
    {
      "eventCategory": "<eventCategory>",
      "email": "<email>",
      "mobile": "<mobile>"
    }
    ```
- Responses:
  - `200`: OK (`AdminRecipientResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "adminId": "<uuid>",
      "eventCategory": "<eventCategory>",
      "email": "<email>",
      "mobile": "<mobile>",
      "active": false
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/notifications/recipients` to confirm the change.

##### GET `/api/v1/admin/notifications/templates`

- Purpose: List templates
- Example: An admin views notifications.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "templateKey": "<templateKey>",
        "name": "<name>",
        "channel": "<channel>",
        "eventCategory": "<eventCategory>",
        "subjectTemplate": "<subjectTemplate>",
        "bodyTemplate": "<bodyTemplate>",
        "critical": false,
        "active": false,
        "currentVersion": 0,
        "createdAt": "<date-time>",
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/notifications/templates` to confirm the change.

##### POST `/api/v1/admin/notifications/templates`

- Purpose: Create template
- Example: An admin sends or creates a notification.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`TemplateRequest`)
  - Fields:
    - `templateKey` (string, no)
    - `name` (string, no)
    - `channel` (string, no)
    - `eventCategory` (string, no)
    - `subjectTemplate` (string, no)
    - `bodyTemplate` (string, no)
    - `critical` (boolean, no)
    - `active` (boolean, no)
    - `changeNote` (string, no)
  - Sample request body:
    ```json
    {
      "templateKey": "<templateKey>",
      "name": "<name>",
      "channel": "<channel>",
      "eventCategory": "<eventCategory>",
      "subjectTemplate": "<subjectTemplate>",
      "bodyTemplate": "<bodyTemplate>",
      "critical": false,
      "active": false,
      "changeNote": "<changeNote>"
    }
    ```
- Responses:
  - `200`: OK (`TemplateResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "templateKey": "<templateKey>",
      "name": "<name>",
      "channel": "<channel>",
      "eventCategory": "<eventCategory>",
      "subjectTemplate": "<subjectTemplate>",
      "bodyTemplate": "<bodyTemplate>",
      "critical": false,
      "active": false,
      "currentVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/notifications/templates` to confirm the change.

##### GET `/api/v1/admin/notifications/templates/{id}`

- Purpose: Get template
- Example: An admin views notifications.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`TemplateResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "templateKey": "<templateKey>",
      "name": "<name>",
      "channel": "<channel>",
      "eventCategory": "<eventCategory>",
      "subjectTemplate": "<subjectTemplate>",
      "bodyTemplate": "<bodyTemplate>",
      "critical": false,
      "active": false,
      "currentVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/notifications/templates/{id}` or `/api/v1/admin/notifications/templates` to confirm the change.

##### PUT `/api/v1/admin/notifications/templates/{id}`

- Purpose: Update template
- Example: An admin updates notifications.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`TemplateRequest`)
  - Fields:
    - `templateKey` (string, no)
    - `name` (string, no)
    - `channel` (string, no)
    - `eventCategory` (string, no)
    - `subjectTemplate` (string, no)
    - `bodyTemplate` (string, no)
    - `critical` (boolean, no)
    - `active` (boolean, no)
    - `changeNote` (string, no)
  - Sample request body:
    ```json
    {
      "templateKey": "<templateKey>",
      "name": "<name>",
      "channel": "<channel>",
      "eventCategory": "<eventCategory>",
      "subjectTemplate": "<subjectTemplate>",
      "bodyTemplate": "<bodyTemplate>",
      "critical": false,
      "active": false,
      "changeNote": "<changeNote>"
    }
    ```
- Responses:
  - `200`: OK (`TemplateResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "templateKey": "<templateKey>",
      "name": "<name>",
      "channel": "<channel>",
      "eventCategory": "<eventCategory>",
      "subjectTemplate": "<subjectTemplate>",
      "bodyTemplate": "<bodyTemplate>",
      "critical": false,
      "active": false,
      "currentVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/notifications/templates/{id}` or `/api/v1/admin/notifications/templates` to confirm the change.

##### PATCH `/api/v1/admin/notifications/templates/{id}/active`

- Purpose: Set active
- Example: An admin updates notifications.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`TemplateResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "templateKey": "<templateKey>",
      "name": "<name>",
      "channel": "<channel>",
      "eventCategory": "<eventCategory>",
      "subjectTemplate": "<subjectTemplate>",
      "bodyTemplate": "<bodyTemplate>",
      "critical": false,
      "active": false,
      "currentVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/notifications/templates/{id}/active` or `/api/v1/admin/notifications/templates/{id}` to confirm the change.

##### GET `/api/v1/admin/notifications/templates/{id}/audit`

- Purpose: Save recipient
- Example: An admin views notifications.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {}
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/notifications/templates/{id}/audit` or `/api/v1/admin/notifications/templates/{id}` to confirm the change.

##### GET `/api/v1/admin/notifications/templates/{id}/versions`

- Purpose: versions
- Example: An admin views notifications.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {}
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/notifications/templates/{id}/versions` or `/api/v1/admin/notifications/templates/{id}` to confirm the change.

##### GET `/api/v1/notifications/preferences`

- Purpose: List own preferences
- Example: A buyer views notifications.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "principalId": "<uuid>",
        "principalType": "<principalType>",
        "eventCategory": "<eventCategory>",
        "channel": "<channel>",
        "enabled": false,
        "updatedAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/notifications/preferences` to confirm the change.

##### PUT `/api/v1/notifications/preferences`

- Purpose: Save own preference
- Example: A buyer updates notifications.
- Auth: Bearer JWT (Authorize). Protected.
- Modifies data.
- Request body: `application/json` (`PreferenceRequest`)
  - Fields:
    - `eventCategory` (string, no)
    - `channel` (string, no)
    - `enabled` (boolean, no)
  - Sample request body:
    ```json
    {
      "eventCategory": "<eventCategory>",
      "channel": "<channel>",
      "enabled": false
    }
    ```
- Responses:
  - `200`: OK (`PreferenceResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "principalId": "<uuid>",
      "principalType": "<principalType>",
      "eventCategory": "<eventCategory>",
      "channel": "<channel>",
      "enabled": false,
      "updatedAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/notifications/preferences` to confirm the change.

#### 04 - Returns

##### GET `/api/v1/admin/return-policies`

- Purpose: List policies
- Example: An admin views return policies.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `categoryId` (string, optional)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "categoryId": "<uuid>",
        "version": 0,
        "effectiveFrom": "<date>",
        "effectiveTo": "<date>",
        "returnWindowDays": 0,
        "fullRefundAllowed": false,
        "partialRefundAllowed": false,
        "restockingFeePercent": 0.0,
        "policyText": "<policyText>",
        "active": false,
        "createdBy": "<uuid>",
        "createdAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/return-policies` to confirm the change.

##### POST `/api/v1/admin/return-policies`

- Purpose: Create policy
- Example: An admin creates or submits return policies.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`ReturnPolicyRequest`)
  - Fields:
    - `categoryId` (string, no) format=uuid
    - `effectiveFrom` (string, no)
    - `effectiveTo` (string, no)
    - `returnWindowDays` (integer, no) format=int32
    - `fullRefundAllowed` (boolean, no)
    - `partialRefundAllowed` (boolean, no)
    - `restockingFeePercent` (number, no)
    - `policyText` (string, no)
  - Sample request body:
    ```json
    {
      "categoryId": "<uuid>",
      "effectiveFrom": "<effectiveFrom>",
      "effectiveTo": "<effectiveTo>",
      "returnWindowDays": 0,
      "fullRefundAllowed": false,
      "partialRefundAllowed": false,
      "restockingFeePercent": 0.0,
      "policyText": "<policyText>"
    }
    ```
- Responses:
  - `200`: OK (`ReturnPolicyResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "version": 0,
      "effectiveFrom": "<date>",
      "effectiveTo": "<date>",
      "returnWindowDays": 0,
      "fullRefundAllowed": false,
      "partialRefundAllowed": false,
      "restockingFeePercent": 0.0,
      "policyText": "<policyText>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/return-policies` to confirm the change.

##### POST `/api/v1/admin/return-policies/{id}/active`

- Purpose: Set policy active
- Example: An admin creates or submits active.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`ReturnPolicyResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "version": 0,
      "effectiveFrom": "<date>",
      "effectiveTo": "<date>",
      "returnWindowDays": 0,
      "fullRefundAllowed": false,
      "partialRefundAllowed": false,
      "restockingFeePercent": 0.0,
      "policyText": "<policyText>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/return-policies/{id}/active` or `/api/v1/admin/return-policies/{id}` to confirm the change.

##### GET `/api/v1/admin/returns`

- Purpose: listAdmin
- Example: An admin views returns.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `orderId` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/returns` to confirm the change.

##### GET `/api/v1/admin/returns/{id}`

- Purpose: Get admin
- Example: An admin views returns.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ReturnDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "returnReference": "<returnReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "returnMethod": "<returnMethod>",
      "pickupAddress": "<pickupAddress>",
      "pickupScheduledAt": "<date-time>",
      "reason": "<reason>",
      "policyId": "<uuid>",
      "policyVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "orderItemId": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "quantity": 0,
          "orderQuantity": 0,
          "lineTotal": 0.0,
          "policyId": "<uuid>",
          "policyVersion": 0,
          "inspectionResult": "<inspectionResult>",
          "inspectionNote": "<inspectionNote>",
          "refundAmount": 0.0
        }
      ],
      "inspections": [
        {
          "id": "<uuid>",
          "inspectorId": "<uuid>",
          "outcome": "<outcome>",
          "notes": "<notes>",
          "inspectedAt": "<date-time>"
        }
      ],
      "refund": {}
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/returns/{id}` or `/api/v1/admin/returns` to confirm the change.

##### POST `/api/v1/admin/returns/{id}/decision`

- Purpose: Decide
- Example: An admin creates a return request.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`DecisionRequest`)
  - Fields:
    - `decision` (string, no)
    - `note` (string, no)
  - Sample request body:
    ```json
    {
      "decision": "<decision>",
      "note": "<note>"
    }
    ```
- Responses:
  - `200`: OK (`ReturnDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "returnReference": "<returnReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "returnMethod": "<returnMethod>",
      "pickupAddress": "<pickupAddress>",
      "pickupScheduledAt": "<date-time>",
      "reason": "<reason>",
      "policyId": "<uuid>",
      "policyVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "orderItemId": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "quantity": 0,
          "orderQuantity": 0,
          "lineTotal": 0.0,
          "policyId": "<uuid>",
          "policyVersion": 0,
          "inspectionResult": "<inspectionResult>",
          "inspectionNote": "<inspectionNote>",
          "refundAmount": 0.0
        }
      ],
      "inspections": [
        {
          "id": "<uuid>",
          "inspectorId": "<uuid>",
          "outcome": "<outcome>",
          "notes": "<notes>",
          "inspectedAt": "<date-time>"
        }
      ],
      "refund": {}
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/returns/{id}/decision` or `/api/v1/admin/returns/{id}` to confirm the change.

##### POST `/api/v1/admin/returns/{id}/inspections`

- Purpose: Inspect
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`InspectionRequest`)
  - Fields:
    - `outcome` (string, no)
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "outcome": "<outcome>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`ReturnDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "returnReference": "<returnReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "returnMethod": "<returnMethod>",
      "pickupAddress": "<pickupAddress>",
      "pickupScheduledAt": "<date-time>",
      "reason": "<reason>",
      "policyId": "<uuid>",
      "policyVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "orderItemId": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "quantity": 0,
          "orderQuantity": 0,
          "lineTotal": 0.0,
          "policyId": "<uuid>",
          "policyVersion": 0,
          "inspectionResult": "<inspectionResult>",
          "inspectionNote": "<inspectionNote>",
          "refundAmount": 0.0
        }
      ],
      "inspections": [
        {
          "id": "<uuid>",
          "inspectorId": "<uuid>",
          "outcome": "<outcome>",
          "notes": "<notes>",
          "inspectedAt": "<date-time>"
        }
      ],
      "refund": {}
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/returns/{id}/inspections` or `/api/v1/admin/returns/{id}` to confirm the change.

##### POST `/api/v1/admin/returns/{id}/pickup`

- Purpose: Schedule pickup
- Example: An admin creates a return request.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`SchedulePickupRequest`)
  - Fields:
    - `pickupScheduledAt` (string, no) format=date-time
    - `pickupAddress` (string, no)
  - Sample request body:
    ```json
    {
      "pickupScheduledAt": "<date-time>",
      "pickupAddress": "<pickupAddress>"
    }
    ```
- Responses:
  - `200`: OK (`ReturnDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "returnReference": "<returnReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "returnMethod": "<returnMethod>",
      "pickupAddress": "<pickupAddress>",
      "pickupScheduledAt": "<date-time>",
      "reason": "<reason>",
      "policyId": "<uuid>",
      "policyVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "orderItemId": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "quantity": 0,
          "orderQuantity": 0,
          "lineTotal": 0.0,
          "policyId": "<uuid>",
          "policyVersion": 0,
          "inspectionResult": "<inspectionResult>",
          "inspectionNote": "<inspectionNote>",
          "refundAmount": 0.0
        }
      ],
      "inspections": [
        {
          "id": "<uuid>",
          "inspectorId": "<uuid>",
          "outcome": "<outcome>",
          "notes": "<notes>",
          "inspectedAt": "<date-time>"
        }
      ],
      "refund": {}
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/returns/{id}/pickup` or `/api/v1/admin/returns/{id}` to confirm the change.

##### POST `/api/v1/admin/returns/{id}/received`

- Purpose: Mark received
- Example: An admin creates a return request.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`ReturnDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "returnReference": "<returnReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "returnMethod": "<returnMethod>",
      "pickupAddress": "<pickupAddress>",
      "pickupScheduledAt": "<date-time>",
      "reason": "<reason>",
      "policyId": "<uuid>",
      "policyVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "orderItemId": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "quantity": 0,
          "orderQuantity": 0,
          "lineTotal": 0.0,
          "policyId": "<uuid>",
          "policyVersion": 0,
          "inspectionResult": "<inspectionResult>",
          "inspectionNote": "<inspectionNote>",
          "refundAmount": 0.0
        }
      ],
      "inspections": [
        {
          "id": "<uuid>",
          "inspectorId": "<uuid>",
          "outcome": "<outcome>",
          "notes": "<notes>",
          "inspectedAt": "<date-time>"
        }
      ],
      "refund": {}
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/returns/{id}/received` or `/api/v1/admin/returns/{id}` to confirm the change.

##### POST `/api/v1/admin/returns/{id}/refund`

- Purpose: Process refund
- Example: An admin creates a return request.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ReturnDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "returnReference": "<returnReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "returnMethod": "<returnMethod>",
      "pickupAddress": "<pickupAddress>",
      "pickupScheduledAt": "<date-time>",
      "reason": "<reason>",
      "policyId": "<uuid>",
      "policyVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "orderItemId": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "quantity": 0,
          "orderQuantity": 0,
          "lineTotal": 0.0,
          "policyId": "<uuid>",
          "policyVersion": 0,
          "inspectionResult": "<inspectionResult>",
          "inspectionNote": "<inspectionNote>",
          "refundAmount": 0.0
        }
      ],
      "inspections": [
        {
          "id": "<uuid>",
          "inspectorId": "<uuid>",
          "outcome": "<outcome>",
          "notes": "<notes>",
          "inspectedAt": "<date-time>"
        }
      ],
      "refund": {}
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/returns/{id}/refund` or `/api/v1/admin/returns/{id}` to confirm the change.

##### GET `/api/v1/return-policies/effective`

- Purpose: Effective policy
- Example: A buyer retrieves the effective policy.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `categoryId` (string, required)
  - `date` (string, optional)
- Responses:
  - `200`: OK (`ReturnPolicyResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "version": 0,
      "effectiveFrom": "<date>",
      "effectiveTo": "<date>",
      "returnWindowDays": 0,
      "fullRefundAllowed": false,
      "partialRefundAllowed": false,
      "restockingFeePercent": 0.0,
      "policyText": "<policyText>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/return-policies/effective` to confirm the change.
- Note: Protected at the gateway.

##### GET `/api/v1/returns`

- Purpose: listOwn
- Example: A buyer views returns.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/returns` to confirm the change.

##### POST `/api/v1/returns`

- Purpose: Create
- Example: A buyer creates a return request.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`CreateReturnRequest`)
  - Fields:
    - `orderId` (string, no) format=uuid
    - `returnMethod` (string, no)
    - `pickupAddress` (string, no)
    - `reason` (string, no)
    - `items` (array, no)
    - `items[].orderItemId` (string, no) format=uuid
    - `items[].productId` (string, no) format=uuid
    - `items[].categoryId` (string, no) format=uuid
    - `items[].quantity` (integer, no) format=int32
  - Sample request body:
    ```json
    {
      "orderId": "<uuid>",
      "returnMethod": "<returnMethod>",
      "pickupAddress": "<pickupAddress>",
      "reason": "<reason>",
      "items": [
        {
          "orderItemId": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "quantity": 0
        }
      ]
    }
    ```
- Responses:
  - `200`: OK (`ReturnDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "returnReference": "<returnReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "returnMethod": "<returnMethod>",
      "pickupAddress": "<pickupAddress>",
      "pickupScheduledAt": "<date-time>",
      "reason": "<reason>",
      "policyId": "<uuid>",
      "policyVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "orderItemId": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "quantity": 0,
          "orderQuantity": 0,
          "lineTotal": 0.0,
          "policyId": "<uuid>",
          "policyVersion": 0,
          "inspectionResult": "<inspectionResult>",
          "inspectionNote": "<inspectionNote>",
          "refundAmount": 0.0
        }
      ],
      "inspections": [
        {
          "id": "<uuid>",
          "inspectorId": "<uuid>",
          "outcome": "<outcome>",
          "notes": "<notes>",
          "inspectedAt": "<date-time>"
        }
      ],
      "refund": {}
    }
    ```
- Verify: After the write, call GET `/api/v1/returns` to confirm the change.

##### GET `/api/v1/returns/{id}`

- Purpose: Get own
- Example: A buyer views returns.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ReturnDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "returnReference": "<returnReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "returnMethod": "<returnMethod>",
      "pickupAddress": "<pickupAddress>",
      "pickupScheduledAt": "<date-time>",
      "reason": "<reason>",
      "policyId": "<uuid>",
      "policyVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "orderItemId": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "quantity": 0,
          "orderQuantity": 0,
          "lineTotal": 0.0,
          "policyId": "<uuid>",
          "policyVersion": 0,
          "inspectionResult": "<inspectionResult>",
          "inspectionNote": "<inspectionNote>",
          "refundAmount": 0.0
        }
      ],
      "inspections": [
        {
          "id": "<uuid>",
          "inspectorId": "<uuid>",
          "outcome": "<outcome>",
          "notes": "<notes>",
          "inspectedAt": "<date-time>"
        }
      ],
      "refund": {}
    }
    ```
- Verify: After the write, call GET `/api/v1/returns/{id}` or `/api/v1/returns` to confirm the change.

##### POST `/api/v1/returns/{id}/cancel`

- Purpose: Cancel own
- Example: A buyer creates a return request.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ReturnDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "returnReference": "<returnReference>",
      "orderId": "<uuid>",
      "orderNumber": "<orderNumber>",
      "userId": "<uuid>",
      "status": "<status>",
      "returnMethod": "<returnMethod>",
      "pickupAddress": "<pickupAddress>",
      "pickupScheduledAt": "<date-time>",
      "reason": "<reason>",
      "policyId": "<uuid>",
      "policyVersion": 0,
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "items": [
        {
          "id": "<uuid>",
          "orderItemId": "<uuid>",
          "productId": "<uuid>",
          "categoryId": "<uuid>",
          "quantity": 0,
          "orderQuantity": 0,
          "lineTotal": 0.0,
          "policyId": "<uuid>",
          "policyVersion": 0,
          "inspectionResult": "<inspectionResult>",
          "inspectionNote": "<inspectionNote>",
          "refundAmount": 0.0
        }
      ],
      "inspections": [
        {
          "id": "<uuid>",
          "inspectorId": "<uuid>",
          "outcome": "<outcome>",
          "notes": "<notes>",
          "inspectedAt": "<date-time>"
        }
      ],
      "refund": {}
    }
    ```
- Verify: After the write, call GET `/api/v1/returns/{id}/cancel` or `/api/v1/returns/{id}` to confirm the change.

#### 05 - Support

##### GET `/api/v1/support/tickets`

- Purpose: List
- Example: A buyer views support tickets.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 10
- Responses:
  - `200`: OK (`PageResponseTicketSummary`)
- Verify: After the write, call GET `/api/v1/support/tickets` to confirm the change.

##### POST `/api/v1/support/tickets`

- Purpose: Create
- Example: A buyer creates a support ticket.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`CreateTicketRequest`)
  - Fields:
    - `subject` (string, no)
    - `category` (string, no)
    - `description` (string, no)
  - Sample request body:
    ```json
    {
      "subject": "<subject>",
      "category": "<category>",
      "description": "<description>"
    }
    ```
- Responses:
  - `200`: OK (`TicketDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "ticketReference": "<ticketReference>",
      "userId": "<uuid>",
      "subject": "<subject>",
      "category": "<category>",
      "description": "<description>",
      "status": "<status>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "resolvedAt": "<date-time>",
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "message": "<message>",
          "internal": false,
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/support/tickets` to confirm the change.

##### GET `/api/v1/support/tickets/{id}`

- Purpose: Get
- Example: A buyer views support tickets.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`TicketDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "ticketReference": "<ticketReference>",
      "userId": "<uuid>",
      "subject": "<subject>",
      "category": "<category>",
      "description": "<description>",
      "status": "<status>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "resolvedAt": "<date-time>",
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "message": "<message>",
          "internal": false,
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/support/tickets/{id}` or `/api/v1/support/tickets` to confirm the change.

##### POST `/api/v1/support/tickets/{id}/messages`

- Purpose: Add message
- Example: A buyer creates a support ticket.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`AddMessageRequest`)
  - Fields:
    - `message` (string, no)
    - `internal` (boolean, no)
  - Sample request body:
    ```json
    {
      "message": "<message>",
      "internal": false
    }
    ```
- Responses:
  - `200`: OK (`TicketDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "ticketReference": "<ticketReference>",
      "userId": "<uuid>",
      "subject": "<subject>",
      "category": "<category>",
      "description": "<description>",
      "status": "<status>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "resolvedAt": "<date-time>",
      "messages": [
        {
          "id": "<uuid>",
          "authorId": "<uuid>",
          "authorRole": "<authorRole>",
          "message": "<message>",
          "internal": false,
          "createdAt": "<date-time>"
        }
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/support/tickets/{id}/messages` or `/api/v1/support/tickets/{id}` to confirm the change.

#### 06 - Warranty

##### GET `/api/v1/admin/warranty/claims`

- Purpose: listAdminClaims
- Example: An admin views warranty claims.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `status` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/warranty/claims` to confirm the change.

##### GET `/api/v1/admin/warranty/claims/{id}`

- Purpose: Get admin claim
- Example: An admin views warranty claims.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ClaimDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "claimReference": "<claimReference>",
      "entitlementId": "<uuid>",
      "userId": "<uuid>",
      "issueDescription": "<issueDescription>",
      "status": "<status>",
      "resolution": "<resolution>",
      "resolutionNotes": "<resolutionNotes>",
      "inspectionOutcome": "<inspectionOutcome>",
      "inspectionNotes": "<inspectionNotes>",
      "additionalChargeRequired": false,
      "additionalChargeAmount": 0.0,
      "additionalChargeStatus": "<additionalChargeStatus>",
      "refundAmount": 0.0,
      "costAmount": 0.0,
      "costNotes": "<costNotes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "closedAt": "<date-time>",
      "events": [
        {}
      ],
      "appointments": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/warranty/claims/{id}` or `/api/v1/admin/warranty/claims` to confirm the change.

##### POST `/api/v1/admin/warranty/claims/{id}/additional-charge`

- Purpose: Update additional charge
- Example: An admin files a warranty claim.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`ClaimDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "claimReference": "<claimReference>",
      "entitlementId": "<uuid>",
      "userId": "<uuid>",
      "issueDescription": "<issueDescription>",
      "status": "<status>",
      "resolution": "<resolution>",
      "resolutionNotes": "<resolutionNotes>",
      "inspectionOutcome": "<inspectionOutcome>",
      "inspectionNotes": "<inspectionNotes>",
      "additionalChargeRequired": false,
      "additionalChargeAmount": 0.0,
      "additionalChargeStatus": "<additionalChargeStatus>",
      "refundAmount": 0.0,
      "costAmount": 0.0,
      "costNotes": "<costNotes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "closedAt": "<date-time>",
      "events": [
        {}
      ],
      "appointments": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/warranty/claims/{id}/additional-charge` or `/api/v1/admin/warranty/claims/{id}` to confirm the change.

##### POST `/api/v1/admin/warranty/claims/{id}/appointments`

- Purpose: Schedule appointment
- Example: An admin files a warranty claim.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`AppointmentRequest`)
  - Fields:
    - `mode` (string, no)
    - `scheduledAt` (string, no) format=date-time
    - `storeId` (string, no) format=uuid
    - `pickupAddress` (string, no)
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "mode": "<mode>",
      "scheduledAt": "<date-time>",
      "storeId": "<uuid>",
      "pickupAddress": "<pickupAddress>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`ClaimDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "claimReference": "<claimReference>",
      "entitlementId": "<uuid>",
      "userId": "<uuid>",
      "issueDescription": "<issueDescription>",
      "status": "<status>",
      "resolution": "<resolution>",
      "resolutionNotes": "<resolutionNotes>",
      "inspectionOutcome": "<inspectionOutcome>",
      "inspectionNotes": "<inspectionNotes>",
      "additionalChargeRequired": false,
      "additionalChargeAmount": 0.0,
      "additionalChargeStatus": "<additionalChargeStatus>",
      "refundAmount": 0.0,
      "costAmount": 0.0,
      "costNotes": "<costNotes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "closedAt": "<date-time>",
      "events": [
        {}
      ],
      "appointments": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/warranty/claims/{id}/appointments` or `/api/v1/admin/warranty/claims/{id}` to confirm the change.

##### POST `/api/v1/admin/warranty/claims/{id}/close`

- Purpose: Close
- Example: An admin files a warranty claim.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ClaimDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "claimReference": "<claimReference>",
      "entitlementId": "<uuid>",
      "userId": "<uuid>",
      "issueDescription": "<issueDescription>",
      "status": "<status>",
      "resolution": "<resolution>",
      "resolutionNotes": "<resolutionNotes>",
      "inspectionOutcome": "<inspectionOutcome>",
      "inspectionNotes": "<inspectionNotes>",
      "additionalChargeRequired": false,
      "additionalChargeAmount": 0.0,
      "additionalChargeStatus": "<additionalChargeStatus>",
      "refundAmount": 0.0,
      "costAmount": 0.0,
      "costNotes": "<costNotes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "closedAt": "<date-time>",
      "events": [
        {}
      ],
      "appointments": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/warranty/claims/{id}/close` or `/api/v1/admin/warranty/claims/{id}` to confirm the change.

##### POST `/api/v1/admin/warranty/claims/{id}/cost`

- Purpose: Record cost
- Example: An admin files a warranty claim.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`CostRequest`)
  - Fields:
    - `costAmount` (number, no)
    - `costNotes` (string, no)
  - Sample request body:
    ```json
    {
      "costAmount": 0.0,
      "costNotes": "<costNotes>"
    }
    ```
- Responses:
  - `200`: OK (`ClaimDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "claimReference": "<claimReference>",
      "entitlementId": "<uuid>",
      "userId": "<uuid>",
      "issueDescription": "<issueDescription>",
      "status": "<status>",
      "resolution": "<resolution>",
      "resolutionNotes": "<resolutionNotes>",
      "inspectionOutcome": "<inspectionOutcome>",
      "inspectionNotes": "<inspectionNotes>",
      "additionalChargeRequired": false,
      "additionalChargeAmount": 0.0,
      "additionalChargeStatus": "<additionalChargeStatus>",
      "refundAmount": 0.0,
      "costAmount": 0.0,
      "costNotes": "<costNotes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "closedAt": "<date-time>",
      "events": [
        {}
      ],
      "appointments": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/warranty/claims/{id}/cost` or `/api/v1/admin/warranty/claims/{id}` to confirm the change.

##### POST `/api/v1/admin/warranty/claims/{id}/inspection`

- Purpose: Record inspection
- Example: An admin records an inspection.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`InspectionRequest`)
  - Fields:
    - `outcome` (string, no)
    - `notes` (string, no)
  - Sample request body:
    ```json
    {
      "outcome": "<outcome>",
      "notes": "<notes>"
    }
    ```
- Responses:
  - `200`: OK (`ClaimDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "claimReference": "<claimReference>",
      "entitlementId": "<uuid>",
      "userId": "<uuid>",
      "issueDescription": "<issueDescription>",
      "status": "<status>",
      "resolution": "<resolution>",
      "resolutionNotes": "<resolutionNotes>",
      "inspectionOutcome": "<inspectionOutcome>",
      "inspectionNotes": "<inspectionNotes>",
      "additionalChargeRequired": false,
      "additionalChargeAmount": 0.0,
      "additionalChargeStatus": "<additionalChargeStatus>",
      "refundAmount": 0.0,
      "costAmount": 0.0,
      "costNotes": "<costNotes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "closedAt": "<date-time>",
      "events": [
        {}
      ],
      "appointments": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/warranty/claims/{id}/inspection` or `/api/v1/admin/warranty/claims/{id}` to confirm the change.

##### POST `/api/v1/admin/warranty/claims/{id}/refund`

- Purpose: Process refund
- Example: An admin files a warranty claim.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ClaimDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "claimReference": "<claimReference>",
      "entitlementId": "<uuid>",
      "userId": "<uuid>",
      "issueDescription": "<issueDescription>",
      "status": "<status>",
      "resolution": "<resolution>",
      "resolutionNotes": "<resolutionNotes>",
      "inspectionOutcome": "<inspectionOutcome>",
      "inspectionNotes": "<inspectionNotes>",
      "additionalChargeRequired": false,
      "additionalChargeAmount": 0.0,
      "additionalChargeStatus": "<additionalChargeStatus>",
      "refundAmount": 0.0,
      "costAmount": 0.0,
      "costNotes": "<costNotes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "closedAt": "<date-time>",
      "events": [
        {}
      ],
      "appointments": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/warranty/claims/{id}/refund` or `/api/v1/admin/warranty/claims/{id}` to confirm the change.

##### POST `/api/v1/admin/warranty/claims/{id}/resolution`

- Purpose: Resolve
- Example: An admin files a warranty claim.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json` (`ResolutionRequest`)
  - Fields:
    - `resolution` (string, no)
    - `resolutionNotes` (string, no)
    - `additionalChargeRequired` (boolean, no)
    - `additionalChargeAmount` (number, no)
    - `refundAmount` (number, no)
  - Sample request body:
    ```json
    {
      "resolution": "<resolution>",
      "resolutionNotes": "<resolutionNotes>",
      "additionalChargeRequired": false,
      "additionalChargeAmount": 0.0,
      "refundAmount": 0.0
    }
    ```
- Responses:
  - `200`: OK (`ClaimDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "claimReference": "<claimReference>",
      "entitlementId": "<uuid>",
      "userId": "<uuid>",
      "issueDescription": "<issueDescription>",
      "status": "<status>",
      "resolution": "<resolution>",
      "resolutionNotes": "<resolutionNotes>",
      "inspectionOutcome": "<inspectionOutcome>",
      "inspectionNotes": "<inspectionNotes>",
      "additionalChargeRequired": false,
      "additionalChargeAmount": 0.0,
      "additionalChargeStatus": "<additionalChargeStatus>",
      "refundAmount": 0.0,
      "costAmount": 0.0,
      "costNotes": "<costNotes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "closedAt": "<date-time>",
      "events": [
        {}
      ],
      "appointments": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/warranty/claims/{id}/resolution` or `/api/v1/admin/warranty/claims/{id}` to confirm the change.

##### GET `/api/v1/admin/warranty/policies`

- Purpose: List policies
- Example: An admin views a policy.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `categoryId` (string, optional)
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "categoryId": "<uuid>",
        "version": 0,
        "effectiveFrom": "<date>",
        "effectiveTo": "<date>",
        "warrantyMonths": 0,
        "policyText": "<policyText>",
        "active": false,
        "createdBy": "<uuid>",
        "createdAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/warranty/policies` to confirm the change.

##### POST `/api/v1/admin/warranty/policies`

- Purpose: Create policy
- Example: An admin creates or submits a policy.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`PolicyRequest`)
  - Fields:
    - `categoryId` (string, no) format=uuid
    - `effectiveFrom` (string, no)
    - `effectiveTo` (string, no)
    - `warrantyMonths` (integer, no) format=int32
    - `policyText` (string, no)
  - Sample request body:
    ```json
    {
      "categoryId": "<uuid>",
      "effectiveFrom": "<effectiveFrom>",
      "effectiveTo": "<effectiveTo>",
      "warrantyMonths": 0,
      "policyText": "<policyText>"
    }
    ```
- Responses:
  - `200`: OK (`PolicyResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "version": 0,
      "effectiveFrom": "<date>",
      "effectiveTo": "<date>",
      "warrantyMonths": 0,
      "policyText": "<policyText>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/warranty/policies` to confirm the change.

##### POST `/api/v1/admin/warranty/policies/{id}/active`

- Purpose: Set policy active
- Example: An admin creates or submits active.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Request body: `application/json`
  - Sample request body:
    ```json
    {}
    ```
- Responses:
  - `200`: OK (`PolicyResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "version": 0,
      "effectiveFrom": "<date>",
      "effectiveTo": "<date>",
      "warrantyMonths": 0,
      "policyText": "<policyText>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/warranty/policies/{id}/active` or `/api/v1/admin/warranty/policies/{id}` to confirm the change.

##### GET `/api/v1/admin/warranty/reports`

- Purpose: report
- Example: An admin views a report.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `from` (string, optional)
  - `to` (string, optional)
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/warranty/reports` to confirm the change.

##### GET `/api/v1/warranty/claims`

- Purpose: listOwnClaims
- Example: A buyer views warranty claims.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/warranty/claims` to confirm the change.

##### POST `/api/v1/warranty/claims`

- Purpose: Create claim
- Example: A buyer files a warranty claim.
- Auth: Bearer JWT (Authorize). Protected.
- Creates or triggers data. May have side effects.
- Request body: `application/json` (`CreateClaimRequest`)
  - Fields:
    - `entitlementId` (string, no) format=uuid
    - `issueDescription` (string, no)
  - Sample request body:
    ```json
    {
      "entitlementId": "<uuid>",
      "issueDescription": "<issueDescription>"
    }
    ```
- Responses:
  - `200`: OK (`ClaimDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "claimReference": "<claimReference>",
      "entitlementId": "<uuid>",
      "userId": "<uuid>",
      "issueDescription": "<issueDescription>",
      "status": "<status>",
      "resolution": "<resolution>",
      "resolutionNotes": "<resolutionNotes>",
      "inspectionOutcome": "<inspectionOutcome>",
      "inspectionNotes": "<inspectionNotes>",
      "additionalChargeRequired": false,
      "additionalChargeAmount": 0.0,
      "additionalChargeStatus": "<additionalChargeStatus>",
      "refundAmount": 0.0,
      "costAmount": 0.0,
      "costNotes": "<costNotes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "closedAt": "<date-time>",
      "events": [
        {}
      ],
      "appointments": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/warranty/claims` to confirm the change.

##### GET `/api/v1/warranty/claims/{id}`

- Purpose: Get own claim
- Example: A buyer views warranty claims.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `id` (string, required): ID from a previous response.
- Responses:
  - `200`: OK (`ClaimDetail`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "claimReference": "<claimReference>",
      "entitlementId": "<uuid>",
      "userId": "<uuid>",
      "issueDescription": "<issueDescription>",
      "status": "<status>",
      "resolution": "<resolution>",
      "resolutionNotes": "<resolutionNotes>",
      "inspectionOutcome": "<inspectionOutcome>",
      "inspectionNotes": "<inspectionNotes>",
      "additionalChargeRequired": false,
      "additionalChargeAmount": 0.0,
      "additionalChargeStatus": "<additionalChargeStatus>",
      "refundAmount": 0.0,
      "costAmount": 0.0,
      "costNotes": "<costNotes>",
      "createdAt": "<date-time>",
      "updatedAt": "<date-time>",
      "closedAt": "<date-time>",
      "events": [
        {}
      ],
      "appointments": [
        {}
      ]
    }
    ```
- Verify: After the write, call GET `/api/v1/warranty/claims/{id}` or `/api/v1/warranty/claims` to confirm the change.

##### GET `/api/v1/warranty/entitlements`

- Purpose: Entitlements
- Example: A buyer views entitlements.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {
        "id": "<uuid>",
        "orderId": "<uuid>",
        "orderItemId": "<uuid>",
        "userId": "<uuid>",
        "productId": "<uuid>",
        "categoryId": "<uuid>",
        "policyId": "<uuid>",
        "policyVersion": 0,
        "purchaseDate": "<date>",
        "startsAt": "<date>",
        "expiresAt": "<date>",
        "createdAt": "<date-time>"
      }
    ]
    ```
- Verify: After the write, call GET `/api/v1/warranty/entitlements` to confirm the change.

##### GET `/api/v1/warranty/policies/effective`

- Purpose: Effective policy
- Example: A buyer retrieves the effective policy.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `categoryId` (string, required)
  - `date` (string, optional)
- Responses:
  - `200`: OK (`PolicyResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "categoryId": "<uuid>",
      "version": 0,
      "effectiveFrom": "<date>",
      "effectiveTo": "<date>",
      "warrantyMonths": 0,
      "policyText": "<policyText>",
      "active": false,
      "createdBy": "<uuid>",
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/api/v1/warranty/policies/effective` to confirm the change.
- Note: Protected at the gateway.

##### POST `/internal/v1/warranty/entitlements`

- Purpose: Create entitlement
- Example: An internal service creates or submits entitlements.
- Auth: Public (no token needed at gateway).
- Creates or triggers data. May have side effects.
- Header parameters:
  - `X-Internal-Token` (string) 
- Request body: `application/json` (`EntitlementRequest`)
  - Fields:
    - `orderId` (string, no) format=uuid
    - `orderItemId` (string, no) format=uuid
    - `userId` (string, no) format=uuid
    - `productId` (string, no) format=uuid
    - `categoryId` (string, no) format=uuid
    - `purchaseDate` (string, no)
  - Sample request body:
    ```json
    {
      "orderId": "<uuid>",
      "orderItemId": "<uuid>",
      "userId": "<uuid>",
      "productId": "<uuid>",
      "categoryId": "<uuid>",
      "purchaseDate": "<purchaseDate>"
    }
    ```
- Responses:
  - `200`: OK (`EntitlementResponse`)
  - Example success body for `200`:
    ```json
    {
      "id": "<uuid>",
      "orderId": "<uuid>",
      "orderItemId": "<uuid>",
      "userId": "<uuid>",
      "productId": "<uuid>",
      "categoryId": "<uuid>",
      "policyId": "<uuid>",
      "policyVersion": 0,
      "purchaseDate": "<date>",
      "startsAt": "<date>",
      "expiresAt": "<date>",
      "createdAt": "<date-time>"
    }
    ```
- Verify: After the write, call GET `/internal/v1/warranty/entitlements` to confirm the change.

##### GET `/internal/v1/warranty/reports`

- Purpose: internalReport
- Example: An internal service views a report.
- Auth: Public (no token needed at gateway).
- Read-only.
- Query parameters:
  - `from` (string, optional)
  - `to` (string, optional)
- Header parameters:
  - `X-Internal-Token` (string) 
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/internal/v1/warranty/reports` to confirm the change.

### Reporting & Analytics Service (port 8090)

Base URL through the gateway: `http://localhost:8080`.
Direct service URL: `http://localhost:8090` (use this for `/internal/**` and webhooks).
Swagger UI: `http://localhost:8090/swagger-ui.html` or gateway group `reporting`.

#### 01 - Admin Analytics

##### GET `/api/v1/admin/analytics/acquisitions`

- Purpose: Acquisitions
- Example: An admin views acquisitions.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`Section`)
  - Example success body for `200`:
    ```json
    {
      "service": "<service>",
      "section": "<section>",
      "available": false,
      "data": {},
      "httpStatus": 0,
      "error": "<error>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/analytics/acquisitions` to confirm the change.
- Note: May fail if a downstream service is down.

##### GET `/api/v1/admin/analytics/catalog`

- Purpose: Catalog
- Example: An admin views catalog.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`Section`)
  - Example success body for `200`:
    ```json
    {
      "service": "<service>",
      "section": "<section>",
      "available": false,
      "data": {},
      "httpStatus": 0,
      "error": "<error>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/analytics/catalog` to confirm the change.
- Note: May fail if a downstream service is down.

##### GET `/api/v1/admin/analytics/customers`

- Purpose: Customers
- Example: An admin views customers.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`Section`)
  - Example success body for `200`:
    ```json
    {
      "service": "<service>",
      "section": "<section>",
      "available": false,
      "data": {},
      "httpStatus": 0,
      "error": "<error>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/analytics/customers` to confirm the change.
- Note: May fail if a downstream service is down.

##### GET `/api/v1/admin/analytics/inventory`

- Purpose: Inventory
- Example: An admin views inventory.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`Section`)
  - Example success body for `200`:
    ```json
    {
      "service": "<service>",
      "section": "<section>",
      "available": false,
      "data": {},
      "httpStatus": 0,
      "error": "<error>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/analytics/inventory` to confirm the change.
- Note: May fail if a downstream service is down.

##### GET `/api/v1/admin/analytics/notifications`

- Purpose: Notifications
- Example: An admin views notifications.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`Section`)
  - Example success body for `200`:
    ```json
    {
      "service": "<service>",
      "section": "<section>",
      "available": false,
      "data": {},
      "httpStatus": 0,
      "error": "<error>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/analytics/notifications` to confirm the change.
- Note: May fail if a downstream service is down.

##### GET `/api/v1/admin/analytics/orders`

- Purpose: Orders
- Example: An admin views orders.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`Section`)
  - Example success body for `200`:
    ```json
    {
      "service": "<service>",
      "section": "<section>",
      "available": false,
      "data": {},
      "httpStatus": 0,
      "error": "<error>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/analytics/orders` to confirm the change.
- Note: May fail if a downstream service is down.

##### GET `/api/v1/admin/analytics/overview`

- Purpose: Overview
- Example: An admin views an overview.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`Overview`)
  - Example success body for `200`:
    ```json
    {
      "generatedAt": "<date-time>",
      "degraded": false,
      "sections": {
        "key": {
          "service": "<service>",
          "section": "<section>",
          "available": false,
          "data": {},
          "httpStatus": 0,
          "error": "<error>"
        }
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/analytics/overview` to confirm the change.
- Note: May fail if a downstream service is down.

##### GET `/api/v1/admin/analytics/payments`

- Purpose: Payments
- Example: An admin views payments.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`Section`)
  - Example success body for `200`:
    ```json
    {
      "service": "<service>",
      "section": "<section>",
      "available": false,
      "data": {},
      "httpStatus": 0,
      "error": "<error>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/analytics/payments` to confirm the change.
- Note: May fail if a downstream service is down.

##### GET `/api/v1/admin/analytics/support`

- Purpose: Support
- Example: An admin views support.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`Section`)
  - Example success body for `200`:
    ```json
    {
      "service": "<service>",
      "section": "<section>",
      "available": false,
      "data": {},
      "httpStatus": 0,
      "error": "<error>"
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/analytics/support` to confirm the change.
- Note: May fail if a downstream service is down.

##### GET `/api/v1/admin/reports/overview`

- Purpose: Report overview
- Example: An admin views an overview.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Responses:
  - `200`: OK (`Overview`)
  - Example success body for `200`:
    ```json
    {
      "generatedAt": "<date-time>",
      "degraded": false,
      "sections": {
        "key": {
          "service": "<service>",
          "section": "<section>",
          "available": false,
          "data": {},
          "httpStatus": 0,
          "error": "<error>"
        }
      }
    }
    ```
- Verify: After the write, call GET `/api/v1/admin/reports/overview` to confirm the change.
- Note: May fail if a downstream service is down.

#### 02 - Admin Business Report

##### GET `/api/v1/admin/reports/snapshots/history`

- Purpose: history
- Example: An admin views history.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Query parameters:
  - `reportType` (string, optional)
  - `page` (integer, optional); default: 0
  - `size` (integer, optional); default: 20
- Responses:
  - `200`: OK (`array`)
  - Example success body for `200`:
    ```json
    [
      {}
    ]
    ```
- Verify: After the write, call GET `/api/v1/admin/reports/snapshots/history` to confirm the change.
- Note: May fail if a downstream service is down.

##### GET `/api/v1/admin/reports/{reportType}`

- Purpose: report
- Example: An admin views a report.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `reportType` (string, required): ID from a previous response.
- Query parameters:
  - `from` (string, optional)
  - `to` (string, optional)
  - `categoryId` (string, optional)
  - `storeId` (string, optional)
  - `persist` (boolean, optional); default: False
- Responses:
  - `200`: OK
- Verify: After the write, call GET `/api/v1/admin/reports/{reportType}` or `/api/v1/admin/reports` to confirm the change.
- Note: May fail if a downstream service is down.

##### GET `/api/v1/admin/reports/{reportType}/export`

- Purpose: Export
- Example: An admin views an export.
- Auth: Bearer JWT (Authorize). Protected.
- Read-only.
- Path parameters:
  - `reportType` (string, required): ID from a previous response.
- Query parameters:
  - `format` (string, required)
  - `from` (string, optional)
  - `to` (string, optional)
  - `categoryId` (string, optional)
  - `storeId` (string, optional)
- Responses:
  - `200`: OK (`string`)
  - Example success body for `200`:
    ```json
    "<string>"
    ```
- Verify: After the write, call GET `/api/v1/admin/reports/{reportType}/export` or `/api/v1/admin/reports/{reportType}` to confirm the change.
- Note: May fail if a downstream service is down.


## 8. Common business workflows

Call the endpoints in this order. Reuse the IDs from each response in the next call.

### 8.1 Buyer sign-up and first login
1. `POST /api/v1/auth/register` — create the buyer. Expected `201`.
2. `POST /api/v1/auth/otp/request` — request OTP for the email. Expected `200`.
3. `POST /api/v1/auth/otp/verify` — verify OTP. Expected `200`.
4. `POST /api/v1/auth/login` — get access and refresh tokens. Expected `200`.
5. Click Authorize in Swagger and paste the access token.
6. `GET /api/v1/users/me` — confirm the profile. Expected `200`.

### 8.2 Browse products and add to cart
1. `GET /api/v1/categories` and `GET /api/v1/brands` — get filter values.
2. `GET /api/v1/products` or `GET /api/v1/search/products` — pick a product and variant.
3. Save `productId` and `variantId`.
4. `POST /api/v1/carts/items` with `variantId` and quantity. Expected `201` or `200`.
5. `GET /api/v1/carts` — confirm cart contents.
6. `GET /api/v1/checkout/preview` — review totals, shipping, GST.

### 8.3 Place an order and pay
1. Complete workflow 8.2.
2. `POST /api/v1/checkout/orders` with the cart. Expected `201`.
3. Save `orderId`.
4. `POST /api/v1/payments` with `orderId` and payment method. Expected `201`.
5. For COD, the payment is created and the order continues.
6. For online payment, Razorpay must be configured. Otherwise expect `503 PAYMENT_GATEWAY_NOT_CONFIGURED`.
7. `GET /api/v1/orders/{orderId}` and `GET /api/v1/payments` — confirm status.

### 8.4 Sell a used device
1. `POST /api/v1/selling-requests` — create the request. Save `sellingRequestId`.
2. `POST /api/v1/selling-requests/{id}/attachments` — upload photos (multipart).
3. Admin reviews: `GET /api/v1/admin/selling-requests` and `GET /api/v1/admin/selling-requests/{id}`.
4. Admin updates status, schedules inspection, records payment.
5. `GET /api/v1/selling-requests` — buyer checks status.

### 8.5 Create a repair request
1. `POST /api/v1/repairs` with device and issue details. Save repair id.
2. `GET /api/v1/repairs/mine` — confirm it exists.
3. `POST /api/v1/repairs/{id}/estimate` — admin adds estimate.
4. `GET /api/v1/repairs/mine` — confirm updated status.

### 8.6 Return an order item
1. `GET /api/v1/orders/{orderId}` — find the order item id.
2. `POST /api/v1/returns` with `orderId` and `orderItemId`. Save `returnId`.
3. `GET /api/v1/returns` or `GET /api/v1/returns/{id}` — confirm.
4. Admin approves/rejects via admin returns endpoints.

### 8.7 Support ticket
1. `POST /api/v1/support/tickets` — create ticket.
2. `GET /api/v1/support/tickets` — confirm.
3. Admin updates status and adds messages.

### 8.8 Admin content and pricing setup
1. Admin logs in and gets a token.
2. `POST /api/v1/admin/media` — upload media (multipart).
3. `POST /api/v1/admin/homepage/banners` or campaigns/sections.
4. `GET /api/v1/homepage` — confirm published content (protected at gateway).
5. Pricing admin endpoints update tax, coupons, shipping zones and rates.

## 9. IDs and where to get them

| ID | Where to get it |
| --- | --- |
| `userId` | POST /api/v1/auth/register or GET /api/v1/users/me |
| `productId / {id} (catalog)` | GET /api/v1/products or GET /api/v1/search/products |
| `variantId` | GET /api/v1/products/{id}/variants |
| `categoryId / brandId` | GET /api/v1/categories, GET /api/v1/brands |
| `storeId` | GET /api/v1/stores |
| `orderId` | POST /api/v1/checkout/orders or GET /api/v1/orders |
| `paymentId` | GET /api/v1/payments or POST /api/v1/payments |
| `returnId` | POST /api/v1/returns or GET /api/v1/returns |
| `ticketId` | POST /api/v1/support/tickets or GET /api/v1/support/tickets |
| `sellingRequestId` | POST /api/v1/selling-requests or GET /api/v1/selling-requests |
| `repairId` | POST /api/v1/repairs or GET /api/v1/repairs/mine |
| `mediaId` | POST /api/v1/admin/media or GET /api/v1/admin/media |
| `bannerId/campaignId/sectionId` | GET /api/v1/admin/homepage/* |
| `couponId/ruleId/zoneId/rateId` | GET /api/v1/admin/promotions/* or /admin/pricing/* |
| `courierId/regionId` | GET /api/v1/admin/shipping/couriers |
| `supplierId` | GET /api/v1/admin/suppliers |
| `inspectionChecklistId` | GET /api/v1/admin/inspection-checklists |
| `templateId` | GET /api/v1/admin/notifications/templates |
| `outbox eventId` | GET /api/v1/admin/outbox-events/failed |
| `categoryId for warranty/returns` | Use a real category UUID from GET /api/v1/categories |

## 10. External services and special configuration

- Payment service online payments need Razorpay keys. Without them, `POST /api/v1/payments` with an online method returns `503 PAYMENT_GATEWAY_NOT_CONFIGURED`. COD still works.
- Webhooks (`/api/v1/webhooks/payments/razorpay`, `/api/v1/webhooks/notifications/**`, `/api/v1/webhooks/shipping/**`, `/api/v1/webhooks/fulfillment/**`) need provider signatures or tokens. Do not test from Swagger without a valid provider payload.
- Media upload (`POST /api/v1/admin/media`, selling request attachments) uses multipart form data. Use the Swagger file picker.
- Storage defaults to local files. MinIO or Supabase S3 needs `REVOCART_STORAGE_TYPE=s3` and bucket settings.
- Search uses Elasticsearch. If it is down, catalog search endpoints may fail.
- Reporting depends on downstream services. If one is down, reporting returns a service error.
- `/internal/**` endpoints are not routed by the gateway. Call the service port directly with `X-Internal-Token`.
- Some endpoints are protected at the gateway even when the name sounds public: `/api/v1/homepage`, `/api/v1/homepage/banners`, `/api/v1/recommendations/homepage`, `/api/v1/pricing/gst-configuration`, `/api/v1/warranty/policies/effective`, `/api/v1/return-policies/effective`, and `POST /api/v1/search/products`.

## 11. Common problems in Swagger testing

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

## 12. Test checklist for each endpoint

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

## 13. What Swagger does not cover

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

## RBAC Security Hardening Notes

### ADMIN vs SUPER_ADMIN
- `ADMIN` and `BUYER` are the only public roles.
- `SUPER_ADMIN` is a permission group, not a public role.
- The bootstrap administrator receives the `ADMIN` role plus the `SUPER_ADMIN` group.
- Normal `ADMIN` users do not receive dynamic all-permissions access.

### Dynamic SUPER_ADMIN Permissions
- Effective permissions for a `SUPER_ADMIN` group member are computed from the full permission catalogue.
- Newly added permission codes become available automatically.
- Removed permission codes disappear from the effective set.
- Membership in the `SUPER_ADMIN` group is verified from `user_permission_groups`; possessing all permission codes is never enough.

### Permission Delegation
- A normal `ADMIN` cannot modify their own permissions or roles.
- A normal `ADMIN` cannot delegate identity-management permissions (`IDENTITY_*`).
- A normal `ADMIN` cannot delegate permissions they do not possess.
- A normal `ADMIN` cannot assign the `ADMIN` public role.
- Only a `SUPER_ADMIN` may modify global role permission mappings.

### Role Permission Management
- `PUT /api/v1/admin/roles/{roleCode}/permissions` is restricted to `SUPER_ADMIN`.
- `GET /api/v1/admin/roles/{roleCode}/permissions` still returns direct role-permission mappings only.
- Role permission changes invalidate affected users' tokens and refresh sessions.

### Token Invalidation and Redis Failure
- User permission, role permission, and status changes bump `token_version`.
- Refresh sessions are revoked where required.
- The gateway rejects stale or revoked tokens using Redis when available.
- If Redis is unavailable, the gateway fails closed and returns `503 SERVICE_UNAVAILABLE`.
- Redis recovery does not restore revoked token validity; affected users must refresh or log in again.
