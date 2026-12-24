# AutoOpsAI low-level design

[Download the current project LLD PNG](architecture/AutoOpsAI-LLD-current.png)

## Application components

| Component | Responsibility |
| --- | --- |
| `AuthService`, `SessionAuthenticator`, `AuthUtil` | Validate credentials, issue and rotate session credentials, and resolve identities for protected operations. |
| `ResourceService`, `ResourceRepository` | Lock the owning account during resource writes, enforce quota, validate URL and feed checks, and persist account-owned configuration. |
| `DashboardGeneratorService`, `MonitoringService`, `MonitoringScheduler` | Start dashboard generation after commit, publish progress, and reconcile active collectors with the intended resource set. |
| `HttpProbe`, `WebsiteMonitor`, `ApiMonitor` | Fetch a bounded response and collect availability, latency, HTTP or numeric telemetry, and supported API checks. |
| `LiveCatalog` | Poll shared fixed provider feeds. Store provider status and read-only measurements separately from account data. |
| `TimeSeriesService`, `WorkspaceOverviewService` | Query owner-scoped or published catalog data by timestamp. Return history buckets and workspace aggregates. |
| `StripePayments`, `BillingService`, `MonitoringLimits` | Create hosted sessions, validate signed events, sync plan state, and enforce monitor capacity. |

## Resource and catalog execution

1. The frontend prefills the public endpoint and supported input fields from the selected integration. Users submit the monitor to `POST /api/resources`.
2. The backend resolves the user from the session, serializes resource writes with an account row lock, and checks the configured target, active quota, and API feed criteria.
3. The workspace scheduler runs the eligible collector at the configured interval. Separately, the catalog scheduler polls its fixed public sources.
4. The backend stores workspace samples in `metrics` and public catalog samples in `catalog_samples`. Catalog status, check state, and incident transitions use separate tables. A successful HTTP response can still fail freshness or field validation.
5. History queries apply a bounded UTC time window and aggregate populated buckets. The workspace overview computes response latency percentiles over probe measurements. An empty bucket means there were no samples in that interval.

## Quotas and storage

Starter uses the deployment's configured base limits. Pro and Enterprise scale active monitor and saved-resource capacity by two and four. Resource creation and scheduler reconciliation use the same plan-specific quota rules. On downgrade, excess active monitors are paused while configurations remain saved.

The query window is capped at 30 days. Retention is independently configurable and defaults to 30 days. PostgreSQL indexes are scoped by resource or feed, metric, and timestamp. Flyway manages schema migrations, including V15 for `billing_accounts`.

[Payment gateway HLD and LLD](PAYMENT_ARCHITECTURE.md) · [Interview guide](INTERVIEW_PREP.md)
