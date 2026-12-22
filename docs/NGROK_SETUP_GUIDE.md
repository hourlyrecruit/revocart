# ngrok Setup Guide for RevoCart Backend

## Chapter 1: Introduction

ngrok is a tool that creates a secure public URL for a service running on your local computer.

A tunnel is a connection between the public internet and your local machine. ngrok receives public HTTPS requests and sends them to a local port.

We use ngrok for RevoCart so frontend developers, testers, or reviewers can reach the backend while it runs on a developer machine. This helps with integration testing before a cloud deployment.

This is different from deployment. Deployment runs the application on a server. ngrok only exposes the application that is already running locally.

We expose only the RevoCart API Gateway. The Gateway routes requests to the internal microservices. We do not expose each microservice separately.

Limitations of the ngrok Free Plan include temporary URLs, possible session limits, and dashboard-based access policies. Confirm current limits in the ngrok dashboard.

### Architecture

```mermaid
flowchart LR
    Internet[Internet] --> Ngrok[ngrok HTTPS endpoint]
    Ngrok --> Windows[Local Windows machine]
    Windows --> Gateway[RevoCart Gateway port 8080]
    Gateway --> Services[Internal microservices]
```

Request flow:

1. A client sends an HTTPS request to the ngrok URL.
2. ngrok forwards the request to `http://localhost:8080`.
3. The Gateway receives the request.
4. The Gateway applies security, routing, and rate limits.
5. The Gateway sends the request to the correct microservice.
6. The microservice returns a response.
7. The Gateway returns the response through ngrok.

## Chapter 2: Prerequisites

Verify the following before you start.

1. Windows 11.
2. PowerShell.
3. Docker Desktop.
4. Git.
5. RevoCart repository at `D:\Office Projects\revocart`.
6. Internet connection.
7. An ngrok account.

Check PowerShell:

```powershell
$PSVersionTable.PSVersion
```

Expected result: a version such as `5.1` or `7.x`.

Check Docker:

```powershell
docker --version
```

Expected result: a Docker version string.

Check Git:

```powershell
git --version
```

Expected result: a Git version string.

Check ngrok:

```powershell
ngrok version
```

Expected result: an ngrok version string.

## Chapter 3: Create an ngrok Account

1. Open the official ngrok website: `https://ngrok.com`.
2. Create an account.
3. Sign in.
4. Open the ngrok dashboard.
5. Open the section for sharing a local service.
6. Read the setup instructions.
7. Find your authentication token in the dashboard.
8. Note the assigned development domain if one is shown.

Use the official ngrok documentation for the current dashboard layout.

## Chapter 4: Install ngrok on Windows 11

You can install ngrok from the Microsoft Store or with Winget.

Microsoft Store method:

1. Open Microsoft Store.
2. Search for `ngrok`.
3. Install the ngrok application.

Winget method:

```powershell
winget install --id Ngrok.Ngrok
```

If ngrok is not recognized after installation, close PowerShell and open a new window.

Verify installation:

```powershell
ngrok version
```

Expected result: an ngrok version string.

If the command is not found, check the system PATH and restart PowerShell.

## Chapter 5: Configure the Authentication Token

Find the token in the ngrok dashboard. Do not share the token.

Configure it in PowerShell:

```powershell
ngrok config add-authtoken YOUR_NGROK_AUTHTOKEN
```

Replace `YOUR_NGROK_AUTHTOKEN` with your real token.

Verify the configuration:

```powershell
ngrok config check
```

The configuration file is stored in your user profile. Protect it like a password.

If authentication fails:

1. Copy the token again from the dashboard.
2. Run the `add-authtoken` command again.
3. Run `ngrok config check`.
4. Restart PowerShell.

If a token is compromised, create a new token in the dashboard and remove the old one.

## Chapter 6: Start the RevoCart Backend

Start Docker Desktop first.

Navigate to the repository:

```powershell
cd "D:\Office Projects\revocart"
```

Start infrastructure services:

```powershell
docker compose --env-file .env -f .\docker\docker-compose.yml up -d
```

Start application services:

```powershell
docker compose --env-file .env -f .\docker\docker-compose.apps.yml up -d
```

Check application containers:

```powershell
docker compose --env-file .env -f .\docker\docker-compose.apps.yml ps -a
```

Wait until the required containers are healthy.

Verify the Gateway port mapping:

```powershell
docker compose --env-file .env -f .\docker\docker-compose.apps.yml ps
```

The Gateway publishes `127.0.0.1:8080:8080`. Only the Gateway should be exposed publicly.

Verify the local Gateway:

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/actuator/health"
```

Expected result:

```text
groups                status
------                ------
{liveness, readiness} UP
```

## Chapter 7: Start the ngrok Tunnel

Open a separate PowerShell window.

Confirm the Gateway is running:

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/actuator/health"
```

Start the tunnel:

```powershell
ngrok http 8080
```

Keep this PowerShell window open.

Read the ngrok output:

- Session Status shows the tunnel state.
- Forwarding shows the public URL and local target.
- Web Interface shows the local inspector URL.
- Connections shows request activity.

The ngrok terminal must remain open. If you close it, the tunnel stops.

Example forwarding:

```text
https://landslide-crinkly-glisten.ngrok-free.dev -> http://localhost:8080
```

This URL is an account-assigned development domain for the current setup. A different account or endpoint may produce a different URL.

Stop the tunnel with `Ctrl + C`.

Restart the tunnel by running `ngrok http 8080` again.

## Chapter 8: Verify Public Connectivity

Set the public base URL:

```powershell
$baseUrl = "https://landslide-crinkly-glisten.ngrok-free.dev"
```

Test Gateway health:

```powershell
Invoke-RestMethod -Uri "$baseUrl/actuator/health"
```

Expected status: `UP`.

Test categories:

```powershell
Invoke-WebRequest `
  -Uri "$baseUrl/api/v1/categories" `
  -Method GET `
  -UseBasicParsing |
  Select-Object StatusCode
```

Expected: HTTP 200.

Test JWKS:

```powershell
Invoke-WebRequest `
  -Uri "$baseUrl/api/v1/auth/.well-known/jwks.json" `
  -Method GET `
  -UseBasicParsing |
  Select-Object StatusCode
```

Expected: HTTP 200.

Test a protected endpoint without a token:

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

Open Swagger UI:

```text
https://landslide-crinkly-glisten.ngrok-free.dev/swagger-ui.html
```

Alternative:

```text
https://landslide-crinkly-glisten.ngrok-free.dev/swagger-ui/index.html
```

Test an OpenAPI group:

```powershell
Invoke-WebRequest `
  -Uri "$baseUrl/v3/api-docs/identity" `
  -Method GET `
  -UseBasicParsing |
  Select-Object StatusCode
```

Expected: HTTP 200.

HTTP status meanings:

- `200`: The request succeeded.
- `401`: Authentication is required or invalid.
- `403`: Access is denied.
- `404`: The route or resource was not found.
- `502`: ngrok could not reach the local Gateway.

A working ngrok tunnel is not the same as a working API. The tunnel can be healthy while an API route returns `401`, `403`, or `404`.

## Chapter 9: ngrok Dashboard and Traffic Inspector

Open the ngrok web interface shown in the tunnel output. The default URL is usually `http://127.0.0.1:4040`.

Use it to inspect:

- Endpoint status.
- Incoming requests.
- Request methods.
- Request paths.
- HTTP status codes.
- Response bodies where available.

If a request does not reach the Gateway:

1. Check the ngrok terminal for connection errors.
2. Check that `ngrok http 8080` is still running.
3. Check that the Gateway is healthy.
4. Check that the request URL uses the correct public domain.
5. Check that the path matches a Gateway route.

## Chapter 10: Protect the Public Endpoint

ngrok and RevoCart protect access at different layers.

- ngrok access protection controls who can reach the tunnel.
- Spring Security controls authentication and authorization.
- JWT authentication controls API access.
- Role-based authorization controls admin and buyer routes.

Do not disable RevoCart application security.

The RevoCart Gateway allows these public paths:

- `/actuator/health/**`
- `/actuator/info`
- `/swagger-ui.html`
- `/swagger-ui/**`
- `/v3/api-docs/**`
- `/api/v1/auth/**`
- Selected `GET` catalog, brand, product, search, pricing, store, and inventory availability paths.
- `/api/v1/webhooks/**`

The Gateway denies `/api/v1/internal/**`. It requires the `ADMIN` role for `/api/v1/admin/**`.

The current Gateway CORS configuration allows origin patterns `http://localhost:*`. A browser frontend served from a remote origin through ngrok may be blocked by CORS. Test such calls with PowerShell, curl, or a local frontend.

Only port `8080` should be exposed through ngrok. Keep PostgreSQL, Redis, Kafka, Elasticsearch, MinIO, and Eureka private.

If the ngrok dashboard shows Google OAuth protection, add authorized testers in the dashboard policy. Verify the exact steps in the current ngrok dashboard because the UI can change.

## Chapter 11: Frontend Integration

Frontend developers can configure the public API base URL in the frontend environment file.

The frontend uses `VITE_API_BASE_URL`. The default value is:

```text
http://localhost:8080/api/v1
```

For a public tunnel, set it to:

```text
https://landslide-crinkly-glisten.ngrok-free.dev/api/v1
```

Avoid hardcoding the URL in many files. Use one environment variable.

The frontend sends JWT tokens in the `Authorization` header.

Because the Gateway CORS policy currently allows only `http://localhost:*`, browser calls from a remote frontend origin may fail. Use a local frontend or update CORS in a separate, reviewed change.

## Chapter 12: Team Testing Workflow

Backend developer:

1. Start Docker Desktop.
2. Start infrastructure and application containers.
3. Verify Gateway health.
4. Start ngrok.
5. Share the public URL.

Frontend developer:

1. Set `VITE_API_BASE_URL`.
2. Start the frontend.
3. Test API calls.
4. Report failures with the request path and status code.

QA tester:

1. Open the public URL.
2. Test public and protected endpoints.
3. Record HTTP status codes.
4. Report issues with reproduction steps.

Team lead:

1. Confirm the tunnel is active.
2. Confirm authorized testers can access it.
3. Stop the tunnel when testing is complete.

The developer machine, internet connection, Docker containers, and ngrok process must remain available during remote testing.

## Chapter 13: Daily Start and Stop Procedures

Start the backend:

```powershell
cd "D:\Office Projects\revocart"
docker compose --env-file .env -f .\docker\docker-compose.yml up -d
docker compose --env-file .env -f .\docker\docker-compose.apps.yml up -d
```

Check backend health:

```powershell
docker compose --env-file .env -f .\docker\docker-compose.apps.yml ps -a
Invoke-RestMethod -Uri "http://localhost:8080/actuator/health"
```

Start ngrok:

```powershell
ngrok http 8080
```

Test the public URL:

```powershell
$baseUrl = "https://landslide-crinkly-glisten.ngrok-free.dev"
Invoke-RestMethod -Uri "$baseUrl/actuator/health"
```

Stop ngrok:

Press `Ctrl + C` in the ngrok PowerShell window.

Stop Docker services:

```powershell
docker compose --env-file .env -f .\docker\docker-compose.apps.yml down
docker compose --env-file .env -f .\docker\docker-compose.yml down
```

If Windows restarts, Docker Desktop closes, the internet disconnects, or ngrok stops, the public URL stops working. Restart the affected service and test again.

## Chapter 14: Troubleshooting

| Problem | Symptoms | Possible cause | Diagnostic command | Solution |
|---|---|---|---|---|
| ngrok command not recognized | PowerShell says command not found | ngrok not installed or not in PATH | `ngrok version` | Install ngrok and restart PowerShell |
| Invalid authentication token | ngrok asks for authentication | Token is wrong or missing | `ngrok config check` | Add the correct token from the dashboard |
| Authentication failure | ngrok cannot start | Token expired or copied incorrectly | `ngrok config check` | Replace the token and restart ngrok |
| Tunnel offline | Public URL does not open | ngrok process stopped | Check the ngrok terminal | Run `ngrok http 8080` again |
| ERR_NGROK_313 | ngrok shows an error code | Endpoint or account issue | Read ngrok terminal output | Check dashboard and ngrok documentation |
| Connection refused | Public request fails | Gateway is not running | `Invoke-RestMethod -Uri "http://localhost:8080/actuator/health"` | Start Docker and Gateway |
| Local Gateway unavailable | Health check fails | Container stopped or unhealthy | `docker compose --env-file .env -f .\docker\docker-compose.apps.yml ps -a` | Restart the affected container |
| HTTP 502 | Public request returns 502 | ngrok cannot reach localhost:8080 | `Invoke-RestMethod -Uri "http://localhost:8080/actuator/health"` | Start or fix the Gateway |
| HTTP 401 | API returns unauthorized | Missing or invalid JWT | Check request headers | Send a valid access token |
| HTTP 403 | API returns forbidden | Missing ADMIN or BUYER role | Check user roles | Use an authorized account |
| HTTP 404 | API returns not found | Wrong path or route | Check Gateway routes | Use a valid route |
| Google OAuth access denied | Browser shows access denied | Tester not authorized | Check ngrok dashboard | Add the tester to the policy |
| CORS errors | Browser blocks the request | Origin not allowed | Check browser console | Use localhost or update CORS in a reviewed change |
| Swagger UI not loading | Swagger page fails | Gateway or Swagger route issue | Open `http://localhost:8080/swagger-ui.html` | Fix Gateway or Swagger configuration |
| Swagger shows no operations | Swagger page has no operations | OpenAPI aggregation issue | Open `/v3/api-docs/identity` | Check service OpenAPI definitions |
| Incorrect forwarding port | Public URL reaches wrong service | ngrok targets wrong port | Check ngrok output | Run `ngrok http 8080` |
| Docker container stopped | Container is not running | Docker or service failure | `docker compose --env-file .env -f .\docker\docker-compose.apps.yml ps -a` | Restart the container |
| Internet disconnection | Tunnel stops | Network lost | Check network connection | Reconnect and restart ngrok |
| Development domain unavailable | Assigned URL changes or fails | Account or endpoint change | Check ngrok dashboard | Use the current assigned URL |

## Chapter 15: Security and Production Considerations

ngrok Free is appropriate for development and testing. It is not a production deployment guarantee.

Consider these points:

- The public URL can be discovered and accessed by anyone who knows it.
- Use ngrok access protection for testers.
- Keep JWT authentication enabled.
- Keep role-based authorization enabled.
- Do not expose databases or internal services.
- Do not store secrets in frontend code.
- Review logs for sensitive data.
- Rotate compromised tokens.
- Use a proper cloud deployment for production.

## Chapter 16: Complete Command Reference

Installation:

```powershell
winget install --id Ngrok.Ngrok
ngrok version
```

Authentication:

```powershell
ngrok config add-authtoken YOUR_NGROK_AUTHTOKEN
ngrok config check
```
Docker:

```powershell
cd "D:\Office Projects\revocart"
docker compose --env-file .env -f .\docker\docker-compose.yml up -d
docker compose --env-file .env -f .\docker\docker-compose.apps.yml up -d
docker compose --env-file .env -f .\docker\docker-compose.apps.yml ps -a
```

Gateway health:

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/actuator/health"
```

ngrok startup:

```powershell
ngrok http 8080
```

Public API testing:

```powershell
$baseUrl = "https://landslide-crinkly-glisten.ngrok-free.dev"
Invoke-RestMethod -Uri "$baseUrl/actuator/health"
Invoke-WebRequest -Uri "$baseUrl/api/v1/categories" -Method GET -UseBasicParsing
```

Troubleshooting:

```powershell
ngrok version
ngrok config check
docker compose --env-file .env -f .\docker\docker-compose.apps.yml ps -a
```

Shutdown:

```powershell
# Press Ctrl + C in the ngrok window
docker compose --env-file .env -f .\docker\docker-compose.apps.yml down
docker compose --env-file .env -f .\docker\docker-compose.yml down
```
