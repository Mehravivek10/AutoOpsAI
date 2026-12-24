# AutoOpsAI high-level design

[Download the current project HLD PNG](architecture/AutoOpsAI-HLD-current.png) · [Project guide](PROJECT_GUIDE.md)

AutoOpsAI monitors public websites and APIs. It combines endpoint availability and response time with API source freshness, field validation, and an incident timeline.

## System boundaries

| Layer | Responsibility |
| --- | --- |
| React frontend | Landing page, sign-in, integration setup, workspace overview, live catalog, and subscription controls. |
| HTTPS ingress | The host reverse proxy terminates TLS. Nginx serves the React build and proxies API and WebSocket traffic. |
| Spring Boot | Handles authentication, resource ownership, scheduled monitoring, time-range history, and billing orchestration. |
| PostgreSQL | Stores users, refresh-session records, workspace monitors, metrics, incidents, public catalog samples, and billing account state. |
| Outbound egress | The public Compose topology exposes probes through Squid. Probe destination checks and time and size limits constrain user-supplied URLs. |
| External integrations | Built-in providers include Open-Meteo, USGS, GitHub, and World Bank. Eligible public websites and JSON APIs can also be monitored. |
| Stripe | Supplies recurring prices, hosted Checkout, and the customer portal. It sends signed subscription events back to the app. |

## Main flows

1. **Set up and monitor.** The user chooses an integration or enters a public URL. The backend verifies ownership and quota, validates the target and checks, and starts collection after the resource transaction commits.
2. **Explore telemetry.** The workspace presents account-owned endpoints and checks. The shared live catalog is collected independently and available to signed-in users.
3. **Subscribe.** AutoOpsAI creates a hosted Stripe session for the signed-in account. Signed Stripe events trigger reconciliation against current subscription state before monitor quotas change. [Payment architecture](PAYMENT_ARCHITECTURE.md)

The project uses a modular Spring Boot application with a single scheduler instance and PostgreSQL. Production deployment is separately configured. Stripe Checkout requires account-specific credentials, prices, and webhook setup. [Public deployment guide](PUBLIC_DEPLOYMENT.md) · [Stripe setup guide](BILLING.md)
