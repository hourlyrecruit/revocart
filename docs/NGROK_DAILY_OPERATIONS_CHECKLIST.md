# ngrok Daily Operations Checklist for RevoCart

## Before Starting

- [ ] Windows 11 is running.
- [ ] PowerShell is open.
- [ ] Docker Desktop is running.
- [ ] The RevoCart repository is available at `D:\Office Projects\revocart`.
- [ ] Internet connection is available.
- [ ] ngrok is installed.
- [ ] ngrok authentication is configured.

## Starting Docker

- [ ] Open PowerShell.
- [ ] Run `cd "D:\Office Projects\revocart"`.
- [ ] Run `docker compose --env-file .env -f .\docker\docker-compose.yml up -d`.
- [ ] Run `docker compose --env-file .env -f .\docker\docker-compose.apps.yml up -d`.
- [ ] Run `docker compose --env-file .env -f .\docker\docker-compose.apps.yml ps -a`.
- [ ] Confirm required containers are healthy.

## Checking Gateway

- [ ] Run `Invoke-RestMethod -Uri "http://localhost:8080/actuator/health"`.
- [ ] Confirm the status is `UP`.
- [ ] Confirm only the Gateway uses port 8080.

## Starting ngrok

- [ ] Open a separate PowerShell window.
- [ ] Run `ngrok http 8080`.
- [ ] Confirm Session Status is online.
- [ ] Confirm Forwarding shows the public URL.
- [ ] Keep the ngrok window open.

## Checking Public URL

- [ ] Set `$baseUrl = "https://landslide-crinkly-glisten.ngrok-free.dev"`.
- [ ] Run `Invoke-RestMethod -Uri "$baseUrl/actuator/health"`.
- [ ] Confirm the status is `UP`.
- [ ] Test one public API route.
- [ ] Record any HTTP 401, 403, 404, or 502 result.

## Sharing Access

- [ ] Share the public URL with testers.
- [ ] Share only the required API paths.
- [ ] Do not share passwords, tokens, or secrets.
- [ ] Confirm authorized testers can access the tunnel.

## Testing APIs

- [ ] Test public endpoints.
- [ ] Test protected endpoints with a valid JWT.
- [ ] Test admin endpoints with an admin account.
- [ ] Check Swagger UI if needed.
- [ ] Report failures with path, method, and status code.

## Stopping Services

- [ ] Press `Ctrl + C` in the ngrok window.
- [ ] Run `docker compose --env-file .env -f .\docker\docker-compose.apps.yml down`.
- [ ] Run `docker compose --env-file .env -f .\docker\docker-compose.yml down` if required.
- [ ] Confirm no secrets were shared.
