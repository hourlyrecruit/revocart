# JWT Key Management

This document describes how the RevoCart Identity Service signs and verifies JWT access tokens in local development.

## Verified configuration

The service uses an RSA 2048-bit key pair.

- Private key format: PKCS#8 PEM (`-----BEGIN PRIVATE KEY-----`)
- Public key format: X.509 PEM (`-----BEGIN PUBLIC KEY-----`)
- Local key files:
  - `.local-keys/jwt-private.pem`
  - `.local-keys/jwt-public.pem`
- Environment variables:
  - `REVOCART_JWT_PRIVATE_KEY_PEM`
  - `REVOCART_JWT_PUBLIC_KEY_PEM`

The application reads the keys from environment variables. It does not read PEM files directly. The parser removes PEM headers and whitespace, then Base64-decodes the key material.

`.env` may contain the local multiline PEM values. Spring Boot does not automatically load `.env`. A local JAR startup must export the environment variables before execution. IntelliJ must receive the same variables through its run configuration or a supported EnvFile plugin.

## Windows developer setup

### 1. Install and verify OpenSSL

Install Git for Windows or OpenSSL for Windows. Verify it from PowerShell:

```powershell
openssl version
```

### 2. Generate a local key pair

Each developer must generate their own local key pair. Do not overwrite an existing key without checking first.

```powershell
if (!(Test-Path .local-keys)) {
    New-Item -ItemType Directory -Path .local-keys | Out-Null
}

if ((Test-Path .local-keys\jwt-private.pem) -or (Test-Path .local-keys\jwt-public.pem)) {
    throw "A local JWT key already exists. Reuse it or remove it intentionally."
}

openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out .local-keys\jwt-private.pem
openssl pkey -in .local-keys\jwt-private.pem -pubout -out .local-keys\jwt-public.pem
```

The generated private key is PKCS#8 PEM. The generated public key is X.509 PEM.

### 3. Configure environment variables

Export both variables in the same PowerShell session before starting the service:

```powershell
$env:REVOCART_JWT_PRIVATE_KEY_PEM = (Get-Content -Raw .local-keys\jwt-private.pem)
$env:REVOCART_JWT_PUBLIC_KEY_PEM = (Get-Content -Raw .local-keys\jwt-public.pem)
```

Also set the PostgreSQL variables for the Docker local setup:

```powershell
$env:POSTGRES_HOST = "localhost"
$env:POSTGRES_PORT = "5433"
$env:POSTGRES_USER = "postgres"
$env:POSTGRES_PASSWORD = "postgres"
```

If you use IntelliJ, add the same variables to the `IdentityServiceApplication` run configuration. IntelliJ does not automatically load `.env`.

If `.env` holds quoted PEM values, load it in a shell with:

```bash
set -a
source .env
set +a
```

### 4. Start Identity Service

From the project root:

```powershell
java -jar services\revocart-identity-service\target\revocart-identity-service-0.1.0-SNAPSHOT.jar
```

The service starts on port `8081`.

### 5. Verify startup and JWT functionality

Check the actuator health endpoint:

```powershell
Invoke-WebRequest -UseBasicParsing http://localhost:8081/actuator/health
```

Check the JWKS endpoint:

```powershell
Invoke-WebRequest -UseBasicParsing http://localhost:8081/api/v1/auth/.well-known/jwks.json
```

Check the startup log. It must not contain this warning:

```text
No JWT key pair configured under revocart.identity.jwt; generating an ephemeral RSA key.
```

Verify PostgreSQL and Flyway:

```powershell
docker exec revocart-postgres pg_isready -h 127.0.0.1 -U postgres -d revocart_identity
docker exec revocart-postgres psql -U postgres -d revocart_identity -c "SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
```

Verify Eureka registration:

```powershell
Invoke-WebRequest -UseBasicParsing http://localhost:8761/eureka/apps/REVOCART-IDENTITY-SERVICE
```

When both key variables are configured, the service signs tokens with the configured RSA key. The same token remains verifiable after an application restart because the key pair does not change.

## Git and security

The following paths are ignored by Git:

- `.local-keys/`
- `.env`
- `*.pem`

`.env.example` contains setup instructions and placeholders. It must not contain real secrets or private keys.

Never commit or share private keys. Production private keys must be stored securely, preferably in AWS Secrets Manager.

## Shared environment guidance

- Local development uses one key pair per developer.
- Shared development or staging environments must use compatible signing and verification keys.
- Production deployments must securely distribute the required public key to token-verifying services, either through the Identity Service JWKS endpoint or through secure configuration.
- Rotating a signing key invalidates tokens issued with the previous key.

## Troubleshooting

### Ephemeral JWT key warning

Cause: one or both key environment variables are empty or blank. Set both variables together and restart the service.

### Invalid PEM format

The parser expects PKCS#8 private keys and X.509 public keys. Use these headers:

```text
-----BEGIN PRIVATE KEY-----
-----END PRIVATE KEY-----
-----BEGIN PUBLIC KEY-----
-----END PUBLIC KEY-----
```

Do not use `BEGIN RSA PRIVATE KEY` or other PEM formats.

### Missing environment variables

Spring Boot does not automatically load `.env`. Export the variables in the shell or add them to the IntelliJ run configuration.

### Tokens invalid after restart

This usually means the service used an ephemeral key or a different local key. Reuse the same `.local-keys` files, or use the same shared key pair in the target environment.

### IntelliJ environment variables not being loaded

IntelliJ does not automatically read `.env`. Add the variables to the run configuration or use a supported EnvFile plugin.

### JWT signature verification failures

Check these items:

- The verifying service uses the matching public key or JWKS endpoint.
- The token issuer matches `REVOCART_JWT_ISSUER`.
- The token has not expired.
- The account exists, is active, and its token version matches.
- The shared environment uses the same signing key.