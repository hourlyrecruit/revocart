# Changes, 21 December 2026

Not yet compiled or run with the real libraries. Run `./mvnw clean verify` before deploying.

| ID | Change |
|----|--------|
| D1 | `devCode` (login OTP) is off by default, also in the local profile and `.env.example`. |
| D2 | Internal GST and tax endpoints moved to `InternalPricingController`, path `/internal/v1/pricing/...`. |
| D3 | New guard: a `prod` or `production` profile will not start with the default internal token. Other profiles only log a warning. |
| D4 | Gateway routes the return-policy endpoints to the support service. |
| D5 | Gateway allows anonymous GET on homepage, media content and recommendations. |
| D7 | One new Flyway migration in 7 services adds 42 indexes. |
| D8 | Note added at the top of the README. |

D6 (database port and password defaults) is deliberately unchanged, so your current setup keeps working.

## Before you run

- Need the OTP in the API response on your own machine? Set `REVOCART_OTP_EXPOSE_CODE=true`.
- In production set `REVOCART_INTERNAL_TOKEN` to a private value in every service, set `SPRING_PROFILES_ACTIVE=prod` (the D3 guard depends on it), and keep service ports private.
- The new migrations run automatically at next start. Back up any database you care about first. Once applied, do not edit or delete those files.
