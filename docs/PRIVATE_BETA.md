# Private beta access

Phase 1 begins with a private, account-owned workspace. Existing users sign in with their current credentials. New accounts require an operator-issued invitation. The current implementation provisions one account per invitation. Registered users can join shared workspaces using [organizations and roles](ORGANIZATIONS.md).

## Issue an invitation

Start the backend and let Flyway finish first. On a trusted operator terminal, point `psql` at the correct database using your usual PostgreSQL connection configuration. For example, on a local database with the current OS user:

```sh
PGHOST=localhost PGUSER="$(id -un)" PGDATABASE=autoops python3 scripts/create_beta_invitation.py beta-engineer --hours 24
```

For Compose, connect to the deployed database through an authorized operator session on the host or container network. Keep PostgreSQL on the existing private network. Use the same database credentials and target as the application.

The script prints a code once to an interactive terminal. Send the recipient the exact username, the registration page URL, and the code using an approved private channel. Share the code as a message, separately from the URL. The recipient enters it on `/register` with a new password. Codes expire and can be used once. PostgreSQL stores the digest, intended username, expiry, and redemption time. Never put codes in issue trackers, screenshots, or logs.

To revoke outstanding invitations for a username, expire them using an operator session:

```sql
UPDATE beta_invitations
SET expires_at = CURRENT_TIMESTAMP
WHERE username = 'beta-engineer' AND redeemed_at IS NULL;
```

Account creation and invitation redemption share a transaction. On a failed registration the invitation remains available if its expiry and username still match. Existing accounts and monitoring data are unchanged by the invitation-table migration.

## Verify access and the first monitor

1. Visit the root without a session. It opens sign-in. Direct links to monitoring, integrations, and billing also require a session.
2. Try registration without an invitation. The API rejects it. Redeem a valid invitation, then verify that reuse fails.
3. In the workspace, select **New Monitor** and register an eligible public API or the [controlled local test feed](FEED_CHECK_DEMO.md). Wait for a stored check, then verify that the telemetry range selector and monitor detail use the recorded observations.
4. Use **Settings** to sign out, then verify that a protected deep link returns to sign-in.

Public ingress retains authentication and the signed Stripe webhook. Public API docs stay disabled in the public overlay. A frontend redirect is only a navigation aid. Spring Security, ownership checks, and STOMP authorization enforce access on the backend.

This slice does not implement email verification or password recovery. Invite delivery is an operator task. Collector ownership and billing remain account-scoped. The probe collector, scheduler, and broker still run in one backend process.
