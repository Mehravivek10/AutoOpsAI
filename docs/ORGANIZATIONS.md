# Organizations and roles

Every account has a private personal workspace. Flyway V18 creates one for each existing account, and registration creates one in the same transaction as the account. The migration adds organization tables and leaves resource IDs, account ownership, schedules, telemetry, and billing intact.

## Use a team workspace

Choose **Organizations and access** under dashboard **Settings**, then create a named organization. The creator becomes its owner. An owner or administrator can add a registered colleague by exact username and assign an allowed role. Account registration remains invite-only. Adding an account to an organization grants access immediately.

Share an existing monitor from **Shared monitors**. Team members can see the monitor name, latest availability check, and aggregate availability history. Monitor configuration, endpoint URLs, raw probe metadata, dashboard subscriptions, collection and billing remain in the owner's account. Removing a share leaves the monitor and its history intact. Removing a member also removes the links to monitors owned by that member.

| Role | Read the organization and shared availability | Share own monitors | Unshare others' monitors | Manage access |
| --- | --- | --- | --- | --- |
| Owner | Yes | Yes | Yes | Manage administrators, engineers and viewers |
| Administrator | Yes | Yes | Yes | Manage engineers and viewers |
| Engineer | Yes | Yes | — | — |
| Viewer | Yes | — | — | — |

Owners and administrators can rename a team workspace. A team has one owner. Ownership transfer is reserved for a later release. Personal workspaces accept no additional members.

## Authorization

- Every `/api/v1/organizations/{id}` operation checks current membership using the authenticated account ID. Organization role changes take effect on the next request, including requests made with an existing access token.
- Workspace reads and time-range history share a database snapshot with their authorization checks. Monitor history verifies the monitor is linked to that organization or belongs to its private personal owner.
- Membership and share mutations serialize on the organization row, then read permissions again. Sharing also locks the resource and verifies ownership.
- An outsider receives `404` for an inaccessible organization or out-of-scope monitor. Members receive `403` when a role disallows an operation. Legacy account endpoints still require the original owner.

The organization view uses REST. Existing WebSocket subscriptions, scheduler reconciliation, Stripe, and data export have no organization-sharing path. Organization billing and durable monitoring jobs remain future work.

## Service catalog

In **Settings → Organizations and access**, choose the workspace that should own the checks. Create a project (for example, Payments), then an environment (Production), then a service (Checkout API). Record its owning team, type and criticality. Optionally add a description, tags and an HTTPS runbook. The team label is descriptive. Access follows organization membership.

Choose **+ Monitor** to create a website HEAD or API GET check. Only HTTP checks are available, including for catalog entries such as databases or workers exposing HTTP health endpoints. Use a destination permitted by the installation's network policy. Keep secrets out of URLs. Select a check for its latest result and up to 30 days of availability or response time history. Pause and resume preserve history. The catalog refreshes every 30 seconds.

| Operation | Owner and administrator | Engineer | Viewer |
| --- | --- | --- | --- |
| Read services, last check and charts | Yes | Yes | Yes |
| See HTTP targets | Yes | Yes | No |
| Create services and checks, pause or resume | Yes | Yes | No |
| Create projects and environments | Yes | No | No |

V19 leaves personal checks and links untouched. Newly created service checks belong to the selected organization, survive member removal, and have no personal user ID. They appear in the service catalog. The personal dashboard continues to show personal checks only. The owner sponsors all service checks across their workspaces alongside their personal checks. Pausing frees an active slot and retains a total slot. During this phase there is no catalog deletion, transfer or separate organization plan.

All paths below are relative to `/api/v1/organizations/{organizationId}`. The workspace GET returns the catalog snapshot. Creation returns the new ID in `data`.

| Method | Path | Input |
| --- | --- | --- |
| POST | `/projects` | name |
| POST | `/projects/{projectId}/environments` | name |
| POST | `/environments/{environmentId}/services` | name, team, type, criticality, optional description, tags and runbook |
| POST | `/services/{serviceId}/monitors` | name, type (API or WEBSITE), url, interval in seconds |
| PATCH | `/monitors/{monitorId}` | active boolean |
| GET | `/monitors/{monitorId}/history` | from and to instants for availability |
| GET | `/monitors/{monitorId}/latency` | from and to instants for response time in milliseconds |

Before upgrading, back up PostgreSQL and stop older application versions. Older binaries assume every check has a personal user ID. Validate the V19 migration and compare personal accounts, resource IDs, ownership, links and metric counts before enabling writes. Restore from backup for a full rollback, accounting for any subsequent writes.

[Migration plan](SAAS_MIGRATION.md) · [Private beta access](PRIVATE_BETA.md)
