# AutoOpsAI implementation review and improvement plan

AutoOpsAI connects a React SPA to a Spring Boot API and STOMP broker. PostgreSQL stores accounts, resources, dashboards, metrics, schema snapshots and alert rules. Website and JSON API monitors feed the dashboard. The code uses separate strategies for those two resource types, and Flyway manages schema changes.

## Implemented in this update

| Area | Change |
| --- | --- |
| Registration and login | Apply server-side credential validation and BCrypt password hashing. Use Spring Security for login and reject disabled accounts. Assign the standard user role on registration. |
| Session lifecycle | Keep access tokens in browser memory and store refresh credentials in HttpOnly cookies. Serialize rotation, sign-in and sign-out per account. Recheck account state and session ID on every protected request. |
| REST authorization | Require the standard role for application endpoints and enforce owner checks for resources, dashboards, widgets, metrics and alerts. Return 401 for missing or invalid authentication and 403 for a denied operation. Check ownership before dashboard generation can change any state. |
| Live updates | Authenticate STOMP connections, allow subscriptions to approved user queues, and check that the account session is current before delivering messages. |
| Resource onboarding | Start initial dashboard generation after the resource transaction commits, and publish completion once the dashboard is readable. Mark new resources active so the monitor can be restored on restart. |
| Deployment and CI | Use same-origin API access by default in Compose. Run the backend CI suite with PostgreSQL. API docs are opt-in and Actuator metrics require the operator role. |
| Public deployment | Enforce per-client authentication rate limits, per-account monitoring quotas and scheduled metric retention. Use the [public deployment overlay](PUBLIC_DEPLOYMENT.md) to restrict outbound probes to a dedicated egress proxy. |

## Where account data is stored

- PostgreSQL's `users` table holds the username, BCrypt password hash, roles, enabled flag, creation time, and current session ID. Registration collects a username and password. The schema has no separate name, email, or phone fields, although a username can itself contain personal information.
- The `refresh_tokens` table stores a SHA-256 digest of each refresh token, its user ID, expiry, and rotation or revocation metadata. The browser keeps the access token in memory and the refresh token in an HttpOnly cookie.
- Resources, dashboards, and alert rules are linked to their owner by user ID. Monitoring data can include the target URL and numeric values from the target response. Use public URLs that contain no keys or other secrets.
- Docker Compose stores PostgreSQL data in the named `postgres-data` volume, mounted at `/var/lib/postgresql/data` inside the database container. The volume is scoped to the Compose project and persists across container rebuilds. Metric retention does not delete accounts.

For a database administrator, this query shows the account register without returning credential hashes.

```sql
SELECT id, username, roles, enabled, created_at
FROM users
ORDER BY created_at DESC;
```

## Session integration

To call an auth endpoint from a separate client, include `X-AutoOps-Auth: 1` on each auth POST and use a cookie jar. Register and login accept a JSON object with `username` and `password`. Register, login and refresh return `accessToken` and `username`. Refresh and logout take the `autoops_refresh` cookie. The old JSON refresh-token fields are retired. Send `Authorization: Bearer <token>` on protected API calls and on STOMP CONNECT. A separate programmatic API credential flow is a future feature.

`APP_AUTH_SECURE_COOKIE` defaults to `true` for the Java application. The local Compose setup defaults it to `false`. For HTTPS deployments set it to `true`, set exact `APP_CORS_ALLOWED_ORIGINS`, and configure a stable random `JWT_SECRET` of at least 32 bytes. An empty signing secret creates a temporary key that changes on restart. Serve the UI and API under a single origin or on the same site since the refresh cookie uses `SameSite=Strict`. Set `APP_API_DOCS_ENABLED=true` only where API documentation should be served. The default access and refresh lifetimes are 15 minutes and 30 days. A new login replaces the previous session for that account.

## Priorities for the next iteration

| Priority | Finding | Acceptance criteria |
| --- | --- | --- |
| Before serving public traffic | The public overlay needs a host TLS endpoint, durable database backups and environment-specific security settings. | Configure TLS and a trusted client-IP handoff. Test the limits and validate egress policy in the target infrastructure. |
| Account lifecycle | Registration currently has no self-service recovery, export, or deletion. | Define data ownership and retention, add verified recovery, and test account deletion and export with tenant isolation. |
| Monitoring experience | Metric history is sample-based and collection timestamps differ from source timestamps. | Add time-range queries, downsampled history, and support for source event timestamps and field selection. |
| Before scaling monitoring | Cleanup is bounded per run and collectors run in one backend process. | Observe cleanup throughput under expected volume, add rollups as needed, and enforce one collector per resource before running multiple backend instances. |
| Next product iteration | Regeneration deletes the current widgets and can create a second dashboard. Dashboard generation has no durable job queue and may mark existing dashboards failed when a new attempt encounters an error. | Make generation idempotent per resource and replace dashboard/widget data in one committed operation. Track job status and verify that a failed attempt leaves the last successful dashboard usable. |
| Next product iteration | Alert rules have create/list/delete endpoints. The source tree has no threshold evaluator or notification delivery worker. | Evaluate a rule against incoming metrics, deduplicate notifications, record delivery status and exercise the full path with an integration test. |
| Next product iteration | The current model is single-account ownership. Teams, invitations, account recovery and MFA are absent. | Define membership and role policy before sharing resources. Add verified recovery and MFA, or integrate an identity provider. Cover access changes with two-account and cross-team tests. |
| Maintenance | Spring-managed dependencies and explicit version pins coexist. The test suite covers business logic and authentication but lacks sustained-load and multi-instance checks. | Align dependency versions and automate version scanning. Verify restart recovery, concurrent collection and database growth under representative traffic. |

Cloud adapters and API/website analysis are extension points. Confirm behavior in code before making product claims about provider discovery or AI-driven analysis.
