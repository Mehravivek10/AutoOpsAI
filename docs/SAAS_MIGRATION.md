# AutoOpsAI SaaS migration

Reviewed baseline: published commit `93607f1` and the local theme, landing page, and business-impact changes. The existing preview uses an isolated database. The baseline passed 47 backend tests, four frontend tests, frontend lint, and the production frontend build.

## Repository audit

| Area | Current behavior | Migration decision |
| --- | --- | --- |
| Identity | BCrypt passwords, short-lived Bearer JWTs, rotating HttpOnly refresh cookies, login and signup limits, one active session per account | Retain the session flow. Close self-service registration by default, redeem single-use invitations, then add organization membership and verified recovery. |
| Access and billing | Resources, metrics, dashboards, alerts, and billing use user IDs. The public billing webhook verifies its signature. | Preserve existing ownership during migration. Establish organization policies across REST, WebSocket, async jobs, and billing before sharing data with team members. |
| Workspace | The real workspace reads account-owned checks and supports time windows. The public demo and landing page contain simulated data and marketing content. | Route users to sign-in or their operational workspace. Keep test data in isolated fixtures. Show only working tools. |
| Monitoring | Website and JSON probes use RxJava, persisted configuration, bounded bodies and timeouts, and an egress proxy in the public overlay. Poll scheduling and dashboard progress are process-local. | Reuse probe and feed-check evaluators. Move dispatch to PostgreSQL-backed jobs with leases, bounded concurrency, and unique run identifiers. Separate worker failure from target failure. |
| Data and incidents | Flyway creates PostgreSQL tables for accounts, resources, samples, snapshot state, and feed-check transitions. The local V16 change adds optional business-impact assumptions. | Preserve V1–V16 where installed. An additive V17 adds beta invitations. Later migrations backfill a personal organization per existing owner before changing any data scope. |
| Evidence and integrations | Feed monitoring records timestamp, field, and schema evidence. Catalog presets and Stripe are implemented. Alert-rule storage has no delivery worker. | Build confirmed incident lifecycles and a notification outbox, then connect deployments, dependencies, and journeys. Use evidence IDs and tenant-scoped retrieval before adding model synthesis. |
| Frontend and CI | React/Vite, Zustand, MUI, Tailwind, Recharts, and Playwright. Java/Spring tests and Compose checks run in CI. Frontend code is JavaScript. | Keep the functional app while applying Porcelain Orchid. Use TypeScript for new contracts when the build and shared types can be migrated together. Review unused graph, animation, and frontend reactive dependencies before removing them. |

## Phase 1B implementation

V18 adds personal and team workspaces, memberships, roles, and explicit monitor sharing. See [organization access and ownership](ORGANIZATIONS.md). V19 adds projects, environments, a service catalog and organization-owned HTTP monitors. Personal monitors and existing shares retain their original scope. The organization owner sponsors the team's checks under the existing account quota. Dedicated organization billing remains open.

## Phase 2 implementation

[V20](MONITORING_ENGINE.md) implements leased checks, deterministic availability incidents, and authenticated organization dashboards. The original audit and sequence below describe the earlier baseline.

## Baseline gaps

- Account authorization does not implement organization membership, role hierarchies, or cross-team sharing. Organization isolation requires a schema backfill followed by tests proving every read and write path enforces the new boundary.
- Probes share the application process. Public Compose routes outbound traffic through Squid, but the process still holds database access. Move executions to an isolated worker when durable ownership and narrowly scoped result delivery are available.
- Process-local schedules can be restored after startup, but they do not durably capture each missed run or coordinate multiple backend instances. Use a lease and idempotent result writes before scaling workers.
- Current incident views do not support acknowledgment, ownership, maintenance, deduplicated notifications, or deployment correlation. Avoid using alert delivery or AI hypotheses as a dependency of core monitoring.
- Email verification, recovery, audit trails, retention exports, backup restoration exercises, provider integration failure tests, and tenant-scoped operational limits remain beta gates.

## Sequenced implementation

| Slice | Implementation and acceptance |
| --- | --- |
| Phase 1A · Private entry | Redirect root to the authenticated workspace or sign-in. Remove public demo and sales pages. Protect integrations and pricing data. Add expiring, username-bound beta invitations and keep the current session and monitor flows. Apply Porcelain Orchid to the existing UI. Verify rejected uninvited signup, one-time redemption, direct links, and real monitor reads. |
| Phase 1B · Tenant foundation | Add organizations, memberships, projects, environments and service records. Backfill one personal organization per owner, reconcile counts, then activate explicit organization authorization. Verify cross-tenant access at REST and WebSocket boundaries. Keep existing IDs and rollback-compatible columns during cutover. |
| Phase 1C · Durable checks | Switch from process-local timers to PostgreSQL leases and idempotent results. Add first-monitor validation and a basic incident workflow. Exercise crash recovery with controlled feeds. |
| Phase 2 · Reliability operations | Add incident acknowledgment and grouping, notifications with delivery state, maintenance, dependency edges, and signed deployment ingestion. |
| Phase 3 · Differentiation | Add bounded synthetic journeys and evidence-first investigations. Prove deterministic monitoring stays available when a model provider fails. |
| Phase 4–5 · Beta and commercial expansion | Verify SLO calculations, usage limits, tenant isolation, backups and restore. Add integrations, agents and automation as measured requirements justify them. Manage paid rollout separately from the private beta. |

The system remains a modular monolith first. PostgreSQL covers transaction state, history, and the initial queue. Retain existing private developer docs and avoid repository visibility or deployment changes in this slice.

## Design references

Use the survey and outage reports as product inputs. Benchmark alert usefulness and time to onboard in the beta rather than assuming the outcomes. [Grafana Observability Survey](https://grafana.com/observability-survey/) · [Uptime Institute Outage Analysis](https://intelligence.uptimeinstitute.com/resource/annual-outage-analysis-2026) · [Cloudflare incident report](https://blog.cloudflare.com/18-november-2025-outage/) · [Google Cloud incident report](https://status.cloud.google.com/incidents/ow5i3PPK96RduMcb1SsW)

The implementation uses destination validation and constrained egress as separate controls. Future telemetry ingestion and SLO alerts should follow the established models. [OWASP SSRF guidance](https://cheatsheetseries.owasp.org/cheatsheets/Server_Side_Request_Forgery_Prevention_Cheat_Sheet.html) · [Google SRE Workbook](https://sre.google/workbook/alerting-on-slos/) · [OpenTelemetry](https://opentelemetry.io/)
