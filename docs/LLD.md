# AutoOpsAI low-level design

[Download the LLD PNG](architecture/AutoOpsAI-LLD-current.png) · [High-level design](HLD.md) · [Payment architecture](PAYMENT_ARCHITECTURE.md)

![AutoOpsAI low-level monitoring and storage flows](architecture/AutoOpsAI-LLD-current.png)

## Application map

| Layer | Implementation |
| --- | --- |
| Frontend routes | `/login`, `/register`, `/dashboard`, `/monitors`, `/resources/onboard`, `/live-data`, and `/billing`. The root routes the browser to the workspace or to sign-in. |
| Identity and access | `SecurityConfig`, `AuthService`, `SessionAuthenticator`, `AuthRateLimiter`, and `WebSocketConfig`. |
| Monitor lifecycle | `ResourceController` → `ResourceService` → JPA. After-commit listeners start dashboard generation or reconcile collectors with saved state. |
| Collection | `MonitoringService` → `MonitoringScheduler` → `WebsiteMonitor` or `ApiMonitor` → `HttpProbe` → `MetricCollector`. |
| Evidence and reads | `MetricPersistenceService`, `DataQualityService`, `FeedCheckService`, `WorkspaceOverviewService`, and `TimeSeriesService`. |
| Shared catalog and cleanup | `LiveCatalog` and `RetentionJob`. |
| Billing | `BillingController`, `BillingService`, `StripePayments`, and `MonitoringLimits`. |

## Authentication and authorization

1. The browser posts to `/api/auth/register` or `/api/auth/login` with `X-AutoOps-Auth: 1`. The limiter increments a PostgreSQL-backed counter by action and client IP or IPv6 /64. Excess attempts return `429` with `Retry-After`.
2. Registration atomically redeems an unexpired invitation for the exact username, stores a BCrypt password hash, and applies the standard user role. Login verifies the password and the account's enabled state.
3. Sign-in assigns a new session ID, revoking the previous session. The JSON response contains the access token and username. The browser keeps the access token in memory. The HttpOnly refresh cookie uses `SameSite=Strict` and supports `Secure` for HTTPS.
4. Refresh verifies and rotates the refresh credential under an account lock. Stored refresh records contain digests. Sign-out revokes the session and clears the cookie. The default access and refresh lifetimes are 15 minutes and 30 days.
5. Protected requests present a Bearer access token. The backend checks the account and current session before applying role and resource ownership checks. STOMP authenticates CONNECT and limits subscriptions to approved user queues.

## Resource lifecycle and probes

1. `POST /api/resources` accepts a resource name, type, URL, polling frequency, and optional API feed rules. `ResourceService` validates the target and interval, locks the user row, checks saved and active quotas, and writes the resource. Creation schedules dashboard generation after commit.
2. Updates, enable, disable, and deletion enforce ownership. Relevant changes publish reconciliation events after commit. `MonitoringScheduler` keeps one collector per resource in the process, stops removed or paused collectors, and restores eligible active resources after restart. The first collection occurs after the configured interval.
3. `HttpProbe` issues HEAD for website probes and GET for API bodies. It refuses redirects and bounds connection and body reads. API collection records status, latency, availability, numeric JSON paths, and bounded schema observations. A feed check independently evaluates freshness and configured field rules.
4. `MetricCollector` passes normalized measurements to persistence. Numeric metrics go to `metrics`; schema observations go to `DataQualityService`; feed results go to `FeedCheckService`. Ordinary metric messages can be published after persistence. The dashboard can read current state and history over REST.
5. Changing the source URL or check rules creates a new check revision when rules are configured. Pausing releases an active slot. The probe scheduler uses the account's current plan capacity and favors older eligible resources when slots are limited.

### Feed incident state

| Prior state | Accepted observation | Result |
| --- | --- | --- |
| No open incident | Failure | Assign an incident ID and append `OPENED`. |
| Open incident | Same failures and HTTP status | Update latest status and evidence. Avoid duplicate transition rows. |
| Open incident | Failure issues or HTTP status changed | Keep the incident ID and append `UPDATED`. |
| Open incident | Passing check | Append `RECOVERED`, clear the open state, and update last-good evidence. |

`FeedCheckService` locks the resource row while applying observations. It requires the current check revision and active status and ignores observations older than or equal to the last applied timestamp. State and transitions remain linked to the resource.

## API and read models

| Endpoint | Contract |
| --- | --- |
| `POST /api/auth/{register,login,refresh,logout}` | Browser auth operations protected by the application header and session rules. |
| `/api/resources` and `/api/resources/{id}` | Account-owned CRUD and listing. The `/limits` endpoint returns capacity. `PATCH /{id}/enable` and `PATCH /{id}/disable` control collection. |
| `GET /api/workspace/overview?range=24h` | Presets are 15m, 1h, 24h, 7d, and 30d. Returns range telemetry, summary, fixed 30-day uptime, and current endpoint status. |
| `GET /api/metrics/resource/{id}/series?metricType=AVAILABILITY&limit=30` | Recent samples for a single owned resource and metric. |
| `GET /api/metrics/resource/{id}/history` | One metric over an explicit `from` and `to` window. Also requires `metricType`. |
| `GET /api/metrics/resource/{id}/quality` | Latest poll activity, schema, freshness, and feed check history for an owned resource. |
| `GET /api/catalog` and `GET /api/catalog/{feedId}/series` | Shared read-only provider metadata and stored series for signed-in users. |
| `GET /api/billing/{plans,account}` and `POST /api/billing/{checkout,portal,webhook}` | Published plan data, account entitlements, hosted session creation, and signed Stripe events. |

REST application responses generally use an envelope with `data`. Auth responses and errors have their own shapes. See [the controller package](../backend/src/main/java/com/autoops/controller/) for the exact contracts.

### Time-range behavior

- `WorkspaceOverviewService` derives `[start, end)` from the requested range. Its target resolution is 48 buckets. It computes probe latency percentiles and uses availability samples to count checks and estimate failure rate. Endpoint status and the fixed daily series retain their separate scopes.
- `TimeSeriesService` groups a single metric into populated UTC timestamp buckets, targeting 120 buckets with a minimum one-second width. Points expose average, minimum, maximum, and count. The service rejects invalid or over-30-day windows. A gap means there are no stored samples for that interval.
- `MonitoringDashboard` reloads workspace data on range changes and accepts a response only for the selected range. `TelemetryChart` uses the selected time domain. Short same-day windows show times. Windows crossing midnight can show date and time, and longer windows show dates.

## PostgreSQL model and retention

| Tables | Data and access pattern |
| --- | --- |
| `users`, `refresh_tokens`, `auth_rate_windows` | Account identity, BCrypt hashes, session IDs, refresh digests, and rate windows. |
| `resources`, `dashboards`, `widgets`, `alert_rules` | Account-owned configuration linked by user, resource, or dashboard ID. |
| `metrics` | Raw probe observations keyed by resource, metric type, and poll timestamp. Metadata can include URL, HTTP status, JSON path, or unit. |
| `resource_schema_snapshots`, `feed_check_states`, `data_quality_events` | Current schema and check baselines, plus timestamped schema and feed-incident events. |
| `catalog_feed_status`, `catalog_samples` | Provider status and separately indexed shared samples. Feed, metric, and timestamp make a sample unique. |
| `billing_accounts` | One row per user, linked to a unique Stripe customer. Stores plan, subscription status, access expiry, and Checkout references. |

Flyway applies [migrations](../backend/src/main/resources/db/migration/) on startup. V17 adds `beta_invitations`. V18 adds organizations and monitor sharing without changing existing account or monitor IDs. V19 adds projects, environments and catalog services. A resource must have either a personal user ID or a complete organization, service and sponsor tuple. Composite foreign keys enforce the tenant boundary at every level. Catalog writes serialize on the organization row. Monitor creation and activation also lock the sponsor account for quota checks. After commit, reconciliation uses the combined set of personal and sponsored checks. See [organization roles and access](ORGANIZATIONS.md). PostgreSQL indexes align with owner/status lookups, resource/metric/time history, and timestamp-based retention. `RetentionJob` deletes expired metric, catalog, and quality-event rows in bounded batches. Current schema and feed state, account data, and billing are outside that telemetry cleanup. Expired rate windows are cleaned independently.

## Diagnostics and operating constraints

| Scenario | Expected behavior |
| --- | --- |
| Missing, revoked, or foreign session | Unauthenticated access returns `401`; denied access returns `403`. |
| Account over monitoring capacity | Quota violations return `409`. Starter, Pro, and Enterprise use 1×, 2×, and 4× the configured saved and active limits. |
| Target unavailable or body invalid | The probe or feed-check evidence reflects the failure. A subsequent passing observation closes a feed incident. |
| Missing historical samples | Empty results are shown as unavailable data, with no fabricated historical observations in signed-in views. |
| Stripe event duplicated or delayed | The backend verifies signatures and refreshes provider state before reconciling local entitlements. [Payment LLD](PAYMENT_ARCHITECTURE.md) |
| Backend restart | Collectors are restored from saved active resources within quota. Live subscriptions reconnect. Run a single backend instance with the current scheduler and broker. |

[Local verification](LOCAL_SETUP.md) · [Public deployment](PUBLIC_DEPLOYMENT.md) · [Stripe setup](BILLING.md)
