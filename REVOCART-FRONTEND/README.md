# RevoCart Frontend

React + Vite frontend for the RevoCart gadget marketplace. The app uses the real backend API only.

## Setup

Set the API base URL in `.env`:

```
VITE_API_BASE_URL=http://localhost:8080/api/v1
```

Install dependencies and start the app:

```
npm install
npm run dev
```

## API documentation

The frontend API guide is in the repository root: [`docs/api/FRONTEND_API_GUIDE.md`](../docs/api/FRONTEND_API_GUIDE.md). It explains the gateway base URL, authentication, endpoints, request/response shapes, and known backend gaps.

## API mode

The service adapters are `src/services/commerceService.js` and `src/services/marketplaceService.js`. `src/services/apiClient.js` uses cookie credentials and an in-memory access token. There is no local demo data or fallback mode: catalog, accounts, cart, orders, payments, offers, stores, reviews and admin screens read and write through the backend API.

## Tests

Run `npm test` to run the API-mode tests.
