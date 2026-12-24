# Stripe payment gateway architecture

[Download the payment gateway HLD PNG](architecture/AutoOpsAI-Stripe-HLD.png) · [Download the payment gateway LLD PNG](architecture/AutoOpsAI-Stripe-LLD.png) · [Stripe setup guide](BILLING.md)

## High-level design

- **Browser.** Displays plans and billing state. The signed-in user selects a tier and billing term, then follows an HTTPS URL to hosted Checkout or the customer portal.
- **AutoOpsAI.** Resolves customer ownership, maps plans and terms to configured Stripe Price IDs, and applies subscription entitlements to monitor limits.
- **Stripe.** Collects payment information on its hosted page, manages subscriptions, and sends signed lifecycle events. Stripe is the source of truth for the current subscription. [Hosted Checkout subscriptions](https://docs.stripe.com/payments/checkout/build-subscriptions)
- **PostgreSQL.** `billing_accounts` links one local account to a Stripe customer and stores plan, status, access expiry, and the latest checkout session and price IDs.

## Low-level design

### Create a Checkout session

1. `GET /api/billing/plans` exposes available plans and prices. The backend accepts only configured recurring prices for the matching billing term.
2. `POST /api/billing/checkout` accepts a plan and interval. The server derives the account ID from the authenticated session and maps the selection to a Stripe Price ID.
3. `BillingService.checkout` locks the user row, reads or creates its Stripe customer, and checks for an existing nonterminal subscription. The customer portal is the path for managing an existing subscription.
4. The service reuses a matching open Checkout session. When the price changes it expires the incompatible open session and creates a new one with an idempotency key. It saves the session and price IDs and returns a Stripe-hosted HTTPS URL.
5. The user returns to `/billing`. The browser reads `GET /api/billing/account` and shows pending confirmation until the server has verified the subscription.

### Reconcile an entitlement

1. Stripe calls `POST /api/billing/webhook`. `StripePayments` verifies the signature against the raw payload, checks test or live mode, and filters supported event types. [Stripe webhook verification](https://docs.stripe.com/webhooks/signature)
2. The backend resolves the account through the Stripe customer mapping, locks that user's row, and fetches the current Stripe subscriptions. This makes a duplicate or late notification trigger a fresh read of provider state.
3. It matches the subscription item to a configured Price ID, checks for qualifying status and access expiry, and persists the resulting plan. Capacity scales from the deployment's Starter limits.
4. A plan change publishes a monitoring reconciliation event after database commit. On downgrade, older active monitors stay active up to the new limit and excess configurations are saved as inactive.
5. A recovery job revisits expired paid accounts. `POST /api/billing/portal` opens a hosted management session for the caller's mapped Stripe customer. [Customer portal configuration](https://docs.stripe.com/customer-management/configure-portal)

## Verification and deployment

The local verification covered signed webhook acceptance and rejection, open-session reuse, and a mocked hosted Checkout redirect. Real hosted Checkout still requires a configured Stripe test or live account, corresponding Price IDs and signing secret, and webhook delivery. Use a test account and a separate app database before enabling live billing.
