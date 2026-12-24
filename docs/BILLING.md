# Set up Stripe Checkout

AutoOpsAI uses Stripe-hosted Checkout for paid subscriptions and the Stripe customer portal for payment methods, invoices, cancellations, and Stripe-configured plan changes. Start with test mode and keep credentials only in the backend environment. Use separate AutoOpsAI databases for Stripe test and live mode so stored Stripe customer IDs stay in the matching account. [Stripe Checkout subscriptions](https://docs.stripe.com/payments/checkout/build-subscriptions) · [Stripe customer portal](https://docs.stripe.com/customer-management)

[Payment gateway architecture](PAYMENT_ARCHITECTURE.md) · [HLD PNG](architecture/AutoOpsAI-Stripe-HLD.png) · [LLD PNG](architecture/AutoOpsAI-Stripe-LLD.png)

## Set prices and credentials

1. In Stripe test mode, create recurring prices for Pro or Enterprise. Configure the exact monthly and yearly amounts you want to offer. Copy each Price ID into the matching variable below. An empty tier or term stays unavailable.
2. Add the test secret key and a webhook signing secret to the backend environment. For local Vite, set `APP_BILLING_ORIGIN=http://localhost:5173`. For local Compose set `APP_BILLING_ORIGIN=http://localhost:4173`. The public Compose overlay uses the HTTPS public origin as the return URL.
3. Configure the Stripe customer portal. Allow the plan changes, cancellations, and invoice access you intend to offer. Keep existing subscription Price IDs configured until subscribers are moved to replacement prices. [Configure the customer portal](https://docs.stripe.com/customer-management/configure-portal)

| Variable | Setting |
| --- | --- |
| `STRIPE_SECRET_KEY` | Stripe account secret key for the selected mode |
| `STRIPE_WEBHOOK_SECRET` | Signing secret for this environment's webhook endpoint or local CLI forwarder |
| `STRIPE_PRO_MONTH_PRICE_ID` | Monthly Pro recurring price |
| `STRIPE_PRO_YEAR_PRICE_ID` | Yearly Pro recurring price |
| `STRIPE_ENTERPRISE_MONTH_PRICE_ID` | Monthly Enterprise recurring price |
| `STRIPE_ENTERPRISE_YEAR_PRICE_ID` | Yearly Enterprise recurring price |

## Connect the webhook

In production register `POST https://YOUR_DOMAIN/api/billing/webhook`. For local development, sign in with Stripe CLI and forward the events to the local backend. Use the signing secret printed by the forwarder for that local process. [Stripe CLI webhooks](https://docs.stripe.com/stripe-cli/use-cli#forward-events-to-your-application)

```sh
stripe listen \
  --events checkout.session.completed,checkout.session.async_payment_succeeded,customer.subscription.created,customer.subscription.updated,customer.subscription.deleted,customer.subscription.paused,customer.subscription.resumed \
  --forward-to http://localhost:8080/api/billing/webhook
```

Open **Pricing**, sign in, and click **Subscribe to Pro** or **Subscribe to Enterprise** on a configured term. Complete the purchase using Stripe's test payment details. After returning, confirm the current plan and use **Manage billing** to test cancellation. Stripe signs each webhook, and AutoOpsAI checks the current subscription before changing quotas. [Stripe testing](https://docs.stripe.com/testing) · [Webhook signatures](https://docs.stripe.com/webhooks/signature)

## What the plans include

Starter uses the deployment's base monitor limit. Pro doubles its active monitor and saved-resource quotas. Enterprise quadruples those quotas. All three plans use the same data retention and minimum polling interval. When a paid entitlement ends, AutoOpsAI preserves monitor configurations and pauses active monitors above the lower limit, keeping the oldest active monitors running.
