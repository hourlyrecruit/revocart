# Cloudflare Quick Tunnel Setup for RevoCart

## 1. Overview

Cloudflare Quick Tunnel is a free tool from Cloudflare. It creates a temporary public HTTPS URL for a service that runs on your local computer.

We use it for RevoCart to share the locally running backend during development and testing. It gives public HTTPS access to the RevoCart API Gateway without buying a domain name.

No domain purchase is required. No router port forwarding is required. The generated `trycloudflare.com` URL is temporary and can change after restarting the tunnel.

Architecture:

Internet → Cloudflare → Quick Tunnel → localhost:8080 → RevoCart API Gateway → Backend Microservices

## 2. Prerequisites

You need the following:

- Windows 10 or Windows 11.
- PowerShell.
- Docker Desktop.
- Git.
- RevoCart repository.
- RevoCart infrastructure and application containers running.
- Gateway accessible locally on port 8080.
- Internet connection.

The Cloudflare tunnel only exposes the Gateway. It does not expose individual microservices.

## 3. Install cloudflared

Run this command in PowerShell:

```powershell
winget install --id Cloudflare.cloudflared --exact
```

After installation, close and reopen PowerShell.

Verify the installation:

```powershell
cloudflared version
```

Our installed version was `2026.12.2`. Another system may have a newer version.

## 4. Start RevoCart Backend

Navigate to the project:

```powershell
cd "D:\Office Projects\revocart"
```

Start infrastructure containers:

```powershell
docker compose --env-file .env -f .\docker\docker-compose.yml up -d
```

Start application containers:

```powershell
docker compose --env-file .env -f .\docker\docker-compose.apps.yml up -d
```

Check container status:

```powershell
docker compose --env-file .env -f .\docker\docker-compose.apps.yml ps -a
```

All required application containers should become healthy before starting the tunnel.

If startup takes time, wait and check container health again.

## 5. Verify Local Gateway

Run:

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/actuator/health"
```

Expected result:

```text
groups                status
------                ------
{liveness, readiness} UP
```

The Gateway must be accessible locally before exposing it publicly.

## 6. Start Cloudflare Quick Tunnel

Open a separate PowerShell window.

Run:

```powershell
cloudflared tunnel --url http://localhost:8080
```

Keep this PowerShell window open.

Cloudflare creates a temporary public HTTPS URL.

Look for the message `Your quick Tunnel has been created!`.

Wait until the tunnel connection is registered successfully.

Do not close the terminal while using the tunnel.

Example URL from our actual setup:

```text
https://phd-cancellation-creativity-selective.trycloudflare.com
```

This is only an example from the previous session. A new tunnel can generate a different URL.

## 7. Verify Public Gateway

Set the generated URL:

```powershell
$baseUrl = "https://YOUR-GENERATED-URL.trycloudflare.com"
```

Test public health:

```powershell
Invoke-RestMethod -Uri "$baseUrl/actuator/health"
```

Expected status: `UP`.

## 8. Test Public API Endpoints

### Test 1: JWKS

```powershell
Invoke-WebRequest `
  -Uri "$baseUrl/api/v1/auth/.well-known/jwks.json" `
  -Method GET `
  -UseBasicParsing |
  Select-Object StatusCode, Content
```

Expected: HTTP 200.

### Test 2: Categories

```powershell
Invoke-WebRequest `
  -Uri "$baseUrl/api/v1/categories" `
  -Method GET `
  -UseBasicParsing |
  Select-Object StatusCode, Content
```

Expected: HTTP 200 and category data.

### Test 3: Protected Inventory Endpoint

```powershell
try {
    Invoke-WebRequest `
      -Uri "$baseUrl/api/v1/inventory" `
      -Method GET `
      -UseBasicParsing
}
catch {
    $_.Exception.Response.StatusCode.value__
}
```

Expected without a valid JWT: HTTP 401.

This is expected because the endpoint requires authentication. It is not automatically an application failure.

PowerShell compatibility: Include `-UseBasicParsing` in `Invoke-WebRequest` examples for Windows PowerShell 5.1 to avoid its parsing confirmation prompt.

## 9. Access Swagger UI

Document these URLs:

```text
https://YOUR-GENERATED-URL.trycloudflare.com/swagger-ui.html
```

Alternative:

```text
https://YOUR-GENERATED-URL.trycloudflare.com/swagger-ui/index.html
```

Swagger UI can be accessed through the public tunnel.

Current observed issue:

`No operations defined in spec!`

This was displayed by the Gateway Swagger definition. Do not describe it as fixed. Swagger aggregation and documentation are separate work items.

## 10. Important Troubleshooting

| Problem | Solution |
|---|---|
| `cloudflared` not recognized | Reopen PowerShell and check installation |
| Local Gateway not responding | Check Docker containers and Gateway health |
| Tunnel URL not opening | Check cloudflared terminal and connection |
| Tunnel stops working | Restart the Quick Tunnel command |
| Public API returns 401 | Check whether the endpoint requires JWT |
| Swagger shows no operations | Check Gateway OpenAPI aggregation and service definitions |
| PowerShell script warning | Use `-UseBasicParsing` |

The temporary URL stops working when the tunnel process exits.

## 11. Security Precautions

- Only expose the RevoCart Gateway.
- Never expose PostgreSQL, Redis, Kafka, Elasticsearch, MinIO or Eureka directly.
- Keep JWT authentication enabled.
- Never share passwords, tokens or secrets.
- Do not use a temporary Quick Tunnel as a production hosting solution.
- Anyone who knows the public URL can attempt to access publicly exposed routes.
- Stop the tunnel when public access is no longer required.

## 12. Stop the Tunnel

Press:

```text
Ctrl + C
```

in the cloudflared PowerShell window to stop the tunnel.

The local RevoCart containers can continue running.

## 13. Quick Reference

1. Install cloudflared.
2. Start infrastructure.
3. Start applications.
4. Verify Gateway.
5. Start tunnel.
6. Set public URL.
7. Test public health.
8. Stop tunnel.

## Final Notes

Use the actual RevoCart Compose filenames and Gateway port. Use commands compatible with Windows PowerShell 5.1. Keep the language simple and practical. Include numbered steps and expected outputs. Do not invent configuration files or commands. Do not modify application code, Docker configuration, databases or existing deployment files. Do not commit or push anything. Create only the requested Markdown documentation file.
"