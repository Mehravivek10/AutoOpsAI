# AutoOpsAI

AutoOpsAI monitors public websites and JSON APIs. Use it to see when an endpoint goes down, how quickly it responds, and whether a successful API response still contains fresh, valid data.

[Phase 2B worker failover, benchmarks, private Compose lab and restore runbook](docs/PHASE_2B.md)

## Organization health

Choose **Organization health** on the dashboard and select a workspace. Filter by project, environment and time range to inspect service health, HTTP availability, average and P95 latency, recent failures and incidents. Open a timeline to review transitions. Engineers, administrators and owners can acknowledge or resolve incidents.

[Phase 2 engine architecture, security, deployment and verification](docs/MONITORING_ENGINE.md)

## What you can do

- **Organize team monitoring.** In **Settings → Organizations and access**, select an organization, create a project and environment, and register a service. Add an HTTP check to view availability and response time with your team. See [service ownership and permissions](docs/ORGANIZATIONS.md#service-catalog).
- **Monitor endpoints.** Add a public website or API, choose a polling interval, and inspect availability, latency, HTTP status, and numeric JSON fields.
- **Catch silent feed failures.** Configure a source timestamp or required JSON fields. The monitor records when a feed fails, when the failure changes, and when a passing poll confirms recovery.
- **Explore history.** The workspace overview uses real account-owned data for the selected range. The metric explorer provides recent samples and time-range history. The workspace requires an account.
- **Connect public data.** Use presets for Open-Meteo, USGS, GitHub, and World Bank, or enter your own eligible public URL. The shared live catalog polls independently of account-owned monitors.
- **Manage subscriptions.** Enable Stripe Checkout and the customer portal to offer paid monitoring tiers.

## Quick start

From the repository root, start PostgreSQL, Spring Boot, and the Nginx-hosted frontend with Docker Compose. The images build the backend and frontend from source.

```bash
docker compose -f docker/docker-compose.yml up -d --build
```

Open [AutoOpsAI on localhost](http://localhost:4173), then sign in or redeem a beta invitation at [/register](http://localhost:4173/register). Run the [operator setup](docs/PRIVATE_BETA.md) to issue an invitation. Use **Integrations** to connect an API preset, wait for the first poll, and open the monitor to inspect its metrics and feed checks.

```bash
curl -fsS http://localhost:8080/actuator/health
```

For direct development, use Java 21, PostgreSQL 16 or newer, and Node.js 22. Follow the [local setup guide](docs/LOCAL_SETUP.md) for database credentials, Flyway migrations, and the Vite and Spring Boot commands. The [controlled feed demo](docs/FEED_CHECK_DEMO.md) shows a stale response, a field failure, and recovery while the API still returns HTTP 200.

## Architecture

[Private beta runbook](docs/PRIVATE_BETA.md) · [Organizations and roles](docs/ORGANIZATIONS.md) · [SaaS migration audit and plan](docs/SAAS_MIGRATION.md)

React, Vite, Tailwind CSS, and MUI provide the frontend. A modular Spring Boot application handles authentication, monitoring, time-range reads, and billing. PostgreSQL leases coordinate bounded HTTP workers. PostgreSQL stores accounts, metric history, and incident evidence. Flyway manages the schema. The public Compose overlay routes probe traffic through Squid.

| Document | What it covers |
| --- | --- |
| [High-level design](docs/HLD.md) · [PNG](docs/architecture/AutoOpsAI-HLD-current.png) | Components, deployment topology, trust boundaries, and design trade-offs |
| [Low-level design](docs/LLD.md) · [PNG](docs/architecture/AutoOpsAI-LLD-current.png) | Authentication, monitoring lifecycle, API contracts, storage, and time bucketing |
| [Stripe architecture](docs/PAYMENT_ARCHITECTURE.md) · [HLD PNG](docs/architecture/AutoOpsAI-Stripe-HLD.png) · [LLD PNG](docs/architecture/AutoOpsAI-Stripe-LLD.png) | Checkout, webhooks, subscription reconciliation, and plan limits |
| [Project guide](docs/PROJECT_GUIDE.md) · [Interview guide](docs/INTERVIEW_PREP.md) | Data sources, walkthrough, and interview demo |

## Account data and monitoring limits

PostgreSQL holds usernames, BCrypt password hashes, roles, and session IDs in `users`. It stores refresh-token digests and expiry in `refresh_tokens`. Accounts own their monitor configurations and workspace data. The browser holds its access token in memory and receives the refresh credential in an HttpOnly cookie.

Starter defaults to **20 saved monitors**, **10 active monitors**, and a **30-second minimum polling interval**. Limits are deployment-configurable. The maximum history query spans **30 days**. Metric, run and data-quality retention defaults to **30 days**. HTTP incident timelines remain until resource deletion. See the [low-level design](docs/LLD.md) for storage and retention details.

## Deployment and billing

- [Public deployment](docs/PUBLIC_DEPLOYMENT.md) covers the isolated Compose overlay, host TLS reverse proxy, trusted client IP handoff, egress restrictions, quotas, and retention. Use the [.env example](.env.example) as a configuration reference.
- [Stripe setup](docs/BILLING.md) covers test-mode credentials, recurring Price IDs, the customer portal, and signed webhook delivery. Start with Stripe test mode.

## Checks

Run backend tests from `backend` with `./mvnw test`. Run `npm ci`, `npm run lint`, `npm test`, and `npm run build` from `frontend`. The [CI workflow](.github/workflows/ci.yml) provisions PostgreSQL for backend tests and checks both Compose configurations.
