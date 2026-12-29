# Durable checks and incidents

[V21 operational changes and measured results](PHASE_2B.md) include worker identity, heartbeat, jittered backoff, queue timing and an isolated Compose lab.

Open **Organization health** in the dashboard sidebar and choose a workspace. The reliability view shows checks owned by that workspace. Personal checks appear in the personal workspace. An availability share grants access only through the existing sharing view. It does not transfer a monitor, incidents or credentials.

## Architecture

```mermaid
flowchart LR
  API[Resource and catalog writes] -->|transaction| PG[(PostgreSQL)]
  PG -->|due jobs and expiring leases| Lanes[Bounded worker lanes]
  Lanes --> Probe[HTTP probe]
  Probe -->|public overlay| Proxy[Squid]
  Proxy --> Target[Public HTTP target]
  Probe --> Commit[Fenced result transaction]
  Commit --> PG
  PG --> Read[Membership-checked snapshots]
  Read --> UI[Organization dashboard]
  PG --> Signal[Session-checked SSE invalidation]
  Signal --> UI
```

V20 adds six tables. Existing account, resource, membership, share and metric records retain their IDs and ownership. A private resource maps to the owner's personal organization. Organization-owned resources keep their existing service and sponsor. The migration fails if a job has no valid organization.

| Table | Purpose |
| --- | --- |
| `monitor_budgets` | One admission lock and fixed one-minute counter per organization, with optional operator overrides |
| `monitor_jobs` | One schedule, current lease, streaks, health and optional encrypted credential per resource |
| `monitor_runs` | One accepted HTTP or infrastructure observation per lease token |
| `monitor_incidents` | Failure intervals, owning tenant, affected service when present, severity, acknowledgement and resolution |
| `incident_events` | Ordered observations and user actions |

Resource inserts and changes to status, endpoint, check revision, type or interval synchronize jobs using a PostgreSQL trigger in the writer's transaction. Pausing invalidates any lease. New checks run as soon as a worker has capacity. Deleting a resource cascades to its schedule, runs, incidents and timeline. Export evidence first if it must outlive a deleted monitor.

### Execution and recovery

1. A lane selects the earliest eligible job with `FOR UPDATE OF b,j SKIP LOCKED`. It checks the account is enabled and rechecks tenant capacity under the budget lock before issuing a random 30-second lease. Each attempt, including a retry, spends one execution. Per-account plan limits still apply at creation, activation and billing reconciliation.
2. The lane releases the database connection before issuing HEAD or GET. Connect, pool and response timeouts are five seconds, with an eight-second outer wait and no unbounded request backlog. DNS or OS calls may outlive cancellation. Requests do not follow redirects. Ordinary JSON bodies are capped at 1 MiB.
3. The result transaction locks the resource and job in that order, verifies tenant, active status, token and database-clock expiry, inserts the run, updates metrics, feed evidence and incident state, then checks the fence again before advancing the schedule. A failure rolls the transaction back. Personal metric signals are sent after commit.
4. Termination stops admission and allows up to 22 seconds for in-flight lanes to finish. After a crash, an expired lease can be claimed by another worker. HTTP execution is at least once. Overlapping attempts can reach a target after a crash, but only the current lease can commit. The next due time uses the completion time plus the configured interval. Missed periods coalesce into one check. No invented backfill is written.
5. Workers run inside the Spring application. There is no public job or result ingestion route. Trust is based on the application database identity and a per-claim capability. A compromised database writer is outside that boundary. Use private PostgreSQL networking and tightly scoped database access. Dedicated worker process identities, isolated worker hosts and independent broker failover remain deployment work.

### Health policy

| Evidence | Outcome |
| --- | --- |
| HTTP 200–399 | Successful synthetic check. Redirects are counted but never followed. |
| Other completed target HTTP responses | Degraded during the failure streak, then unavailable and one open incident. A critical service produces critical severity, otherwise high. |
| No trustworthy response, credential failure, timeout, marked proxy error or oversized body | Unknown. Retry infrastructure errors with jitter between half and all of the 2, 4, … second cap, limited by the interval and retry count. These attempts do not count toward availability, advance failure or recovery streaks, or close an incident. |
| Job overdue by over 30 seconds | Unknown on read. No synthetic failure or recovery. |
| Disabled job | Paused. Existing incidents remain open. |

An incident starts at the first failed observation of the qualifying streak. A partial unique index allows one unresolved incident per monitor. Subsequent failed observations update it. Acknowledgment leaves it active. Recovery requires the configured number of successful observations. Manual resolution records the actor and resets streaks without inventing a successful probe. A new qualifying streak can open a new incident. JSON freshness and schema findings continue to use the existing feed evidence path.

The service rollup prioritizes unavailable, degraded and unknown, then healthy. All-paused services show paused. Services without monitors show unknown. Current counts and active incidents use present state. History, average and P95 latency, availability, recent failures and recently resolved incidents use the selected time window. Availability is the fraction of completed HTTP checks that passed. Ambiguous network errors can mask real outages. Use independent probe locations before treating this as contractual uptime.

### API and access

Under `/api/v1/organizations/{org}`, all reads require current membership. Viewers can read. Engineers, admins and owners can acknowledge or resolve. Project and environment filters narrow the tenant scope.

| Method | Path | Behavior |
| --- | --- | --- |
| GET | `/overview?minutes=1440&project=…&environment=…` | Optional UUID filters, 1–43200 minutes. Up to 10 failures and 100 incident summaries. |
| GET | `/events` | Authenticated SSE refresh hints. Session and membership rechecked every three seconds. No credentials in URLs. |
| GET | `/incidents/{id}/timeline` | Latest 100 events, newest first |
| POST | `/incidents/{id}/acknowledge` | Acknowledge once |
| POST | `/incidents/{id}/resolve` | Manually close once |

The reliability routes share a 120 requests/minute per-account allowance. Streams are capped at four per account and 256 per application instance. They reconnect after two minutes. Browsers refresh snapshots on signals with a one-minute fallback. Protect API and SSE with TLS, allow long responses and disable intermediary buffering.

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `APP_ENGINE_WORKERS` | 4 | Lanes per process, 0 disables claims, maximum 32 |
| `APP_ENGINE_PARALLELISM` | 2 | Concurrent leases per organization |
| `APP_ENGINE_PER_MINUTE` | 120 | Attempts per organization per fixed minute |
| `APP_ENGINE_FAILURES` | 3 | Qualifying failure count |
| `APP_ENGINE_RECOVERY` | 2 | Successful checks to recover |
| `APP_ENGINE_RETRIES` | 2 | Infrastructure retries, 0–6 |
| `APP_MONITOR_MIN_INTERVAL_SECONDS` | 30 | Minimum check interval, at least 10 |
| `APP_MONITOR_SECRET_KEY` | unset | Base64-encoded 32 random bytes shared across workers, separate from JWT keys |

Use the same policy on every replica. Operators may override the two limits in `monitor_budgets` per tenant. Monitor intervals are configured at onboarding. Store the key in the deployment secret manager and back it up separately. New catalog monitors optionally accept `bearerToken` over HTTPS. Missing keys reject credential creation. AES-GCM binds ciphertext to the resource ID and URL using a new nonce per write. Bearer checks collect timing and status only. Keep credentials out of URLs, runbooks, tags and labels. Existing URL strings are preserved and require operator review. Rotation requires controlled re-encryption before replacing the key.

For public traffic use the isolated Compose overlay. Keep the worker off unrestricted networks and restrict destinations with `APP_MONITOR_ALLOWED_HOSTS`. Direct mode checks public DNS addresses at validation and connection. Proxy mode relies on the trusted proxy for hostname resolution and private-address denial. Do not deploy behind an unrestricted forward proxy.

## Upgrade and verification

Back up PostgreSQL, test the restore, stop pre-V20 collectors and start the new application with workers disabled. Compare counts and checksums before enabling claims. Confirm one job per resource, then enable workers and verify that due times and run counts advance. Avoid running old collectors beside the new scheduler. Rollback requires an operator-managed application and database recovery plan.

For tests use an isolated PostgreSQL database with schema creation rights. Set `ENGINE_TEST_DB` to a JDBC PostgreSQL URL without query parameters and configure `DB_USER` and `DB_PASSWORD`. Run `mvn test` from backend. The PostgreSQL tests create unique schemas and leave them in the test database for inspection. The frontend Playwright smoke test accepts `ENGINE_USER`, `ENGINE_PASSWORD`, `ENGINE_ORG`, `ENGINE_PROJECT` and `ENGINE_ENVIRONMENT` for a seeded local workspace.

Run retention follows metric retention. Incident timelines currently remain until resource deletion. The organization aggregate begins with V20 observations. Pre-upgrade telemetry remains in metric history. Multi-host failover, large-scale load tests, full TLS/egress deployment verification, incident archival, credential rotation automation, alert delivery and distributed STOMP remain open. The scheduler can coordinate replicas, but this does not establish high availability for the rest of the application.
