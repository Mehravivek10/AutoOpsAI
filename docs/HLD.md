# AutoOpsAI high-level design

The PNG is a pre-V20 reference. See the [current engine architecture](MONITORING_ENGINE.md) for durable jobs, tenant isolation, SSE and incidents.

[Download the HLD PNG](architecture/AutoOpsAI-HLD-current.png) · [Low-level design](LLD.md) · [Payment architecture](PAYMENT_ARCHITECTURE.md)

![AutoOpsAI high-level architecture](architecture/AutoOpsAI-HLD-current.png)

## Scope and system context

AutoOpsAI is a website and API monitoring application with personal and organization workspaces. A user can onboard a public endpoint, explore recorded checks, and inspect availability or data-quality failures. The product treats a successful HTTP response and a passing feed check as separate signals. This design describes the implemented application on `feature/code-changes`, including invitation-only access and organization workspaces.

| Actor or dependency | Role |
| --- | --- |
| Workspace user | Registers, configures monitors and feed checks, and investigates incidents. |
| Operator | Configures ingress, secrets, limits, retention, backups, and optional billing. |
| Public providers and user-supplied endpoints | Supply monitored HTTP responses. Open-Meteo, USGS, GitHub, and World Bank have built-in presets. |
| Stripe | Hosts Checkout and the customer portal, sends signed events, and supplies subscription state. |

## Components and responsibilities

| Component | Responsibility |
| --- | --- |
| React SPA | Sign-in, invitation redemption, workspace overview, monitor details, shared catalog, and billing. The app uses the Porcelain Orchid theme. |
| Host TLS proxy and Nginx | The host proxy terminates public HTTPS. Nginx serves the SPA and forwards same-origin `/api` and `/ws` to Spring Boot. |
| Spring Boot API | Authenticates sessions, enforces resource ownership and quotas, exposes read APIs, handles Stripe events, and schedules background work. |
| Monitoring and catalog | Workers claim personal and organization jobs with PostgreSQL leases. Each organization maintains a registry of services by project and environment. A separate catalog job polls configured public providers once for the whole installation. |
| PostgreSQL | Stores users, refresh records, monitors, metric samples, schema snapshots, feed check state and transitions, shared catalog history, and mapped billing entitlements. |
| Squid | In public Compose, mediates backend outbound traffic to eligible external endpoints. The Stripe client inherits the configured monitor proxy by default. |

## Request and background flows

1. **Member access.** The SPA signs in or registers through the API. An access token authorizes requests. An HttpOnly refresh cookie can restore the session after reload.
2. **Monitor onboarding.** The API validates the destination and check configuration, locks the account while it checks capacity, and persists the monitor. The same transaction enqueues the check. Personal dashboard generation follows commit.
3. **Probe and retain evidence.** Collectors measure HTTP availability, latency, API field values, and optional source-freshness and field rules. PostgreSQL records samples and feed incident transitions. A scheduled job prunes expired telemetry and events.
4. **Read the workspace.** The browser requests an explicit range. The API filters raw observations by account and time window, then returns numerical aggregates. Current incident status, per-endpoint 24-hour uptime, and the 30-day uptime panel have their own time scopes.
5. **Apply a subscription.** The browser follows a hosted Stripe URL. A signed event prompts the backend to fetch current subscription state, update the local entitlement, and reconcile monitoring capacity. [Payment HLD and LLD](PAYMENT_ARCHITECTURE.md)

## Deployment and trust boundaries

- **Public ingress.** The public Compose overlay publishes the frontend on a loopback port behind the host TLS proxy. The backend and database have no published ports. Set the public HTTPS origin, secure cookie settings, and secrets through deployment configuration. [Public deployment runbook](PUBLIC_DEPLOYMENT.md)
- **Account boundary.** Spring Security checks the session on protected REST requests. Personal resources require the owning account. Organization routes check current membership and role on every request. Service monitors use REST history and stay out of account WebSocket traffic. STOMP uses its own authorization checks. The live catalog is shared across signed-in users.
- **Outbound boundary.** Monitor URLs are subject to destination validation, a deployment allowlist when configured, and bounded requests. Squid handles network-level restrictions in the public stack. Provider behavior and availability are external dependencies.
- **Operational boundary.** Run one backend instance with the shipped topology. PostgreSQL coordinates workers. Dashboard generation progress and the STOMP broker remain process-local. Organization dashboards use authenticated SSE to invalidate REST snapshots.

## Design decisions and limits

| Decision | Consequence |
| --- | --- |
| One application with internal modules | A small deployment has fewer moving parts. API traffic, collectors, and background jobs share backend capacity. |
| PostgreSQL for transactional state and time series | Indexed sample storage and SQL buckets use the existing database. Historical requests are bounded and old telemetry is pruned. |
| SSE refresh signals, REST reads and STOMP progress | Charts can recover from missed live messages by reading the database. The broker is in-process and does not replay a durable event log. |
| Hosted billing and local entitlements | Stripe handles payment entry. AutoOpsAI stores subscription linkage and applies monitoring limits after server-side reconciliation. |
| Explicit feed checks | The operator configures which timestamps and fields matter. Failed checks provide evidence for investigation. Alert-rule storage exists, while notification delivery and automated remediation are outside this implementation. |

For query and retention behavior, see the [LLD](LLD.md). For a guided monitoring demo, see the [controlled feed walkthrough](FEED_CHECK_DEMO.md).
