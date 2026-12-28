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

The organization view uses REST. Existing WebSocket subscriptions, scheduler reconciliation, Stripe, and data export have no organization-sharing path. Organization-owned monitor configuration, organization billing, project and environment records, and durable monitoring jobs are subsequent work.

[Migration plan](SAAS_MIGRATION.md) · [Private beta access](PRIVATE_BETA.md)
