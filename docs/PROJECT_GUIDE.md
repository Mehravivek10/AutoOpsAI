# AutoOpsAI project guide

AutoOpsAI monitors websites and APIs. It answers three operational questions. Did the endpoint respond? Did the response have the expected data? How old was the data when it arrived? It records failures and recoveries so teams can inspect the cause of an incident even if the endpoint is healthy again.

## Ways to use the product

| Workflow | How it works |
| --- | --- |
| **Live data** | Sign in and open **Live data**. AutoOpsAI collects the same built-in feeds for every account. Choose a feed, metric, and time window. Collection starts independently of account activity, and the catalog is read-only. |
| **Workspace monitoring** | Add a public site or JSON API you want to monitor. AutoOpsAI schedules checks, creates a dashboard, and stores results under your account. API resources can check a source timestamp and validate required fields, types, and numeric ranges. |

The catalog starts with Delhi weather, hourly Delhi weather history, global magnitude 4.5+ earthquakes, and GitHub Docs repository statistics. The USGS series counts earthquakes in a rolling 24-hour feed on each poll. GitHub stars, forks, and the open issues and pull requests count are repository snapshots. The hourly weather feed requests the provider's recent hourly model values, which lets a fresh installation plot roughly a day of weather after the first successful provider request. [Open-Meteo Forecast API](https://open-meteo.com/en/docs) · [USGS GeoJSON feed](https://earthquake.usgs.gov/earthquakes/feed/v1.0/geojson.php) · [GitHub repository API](https://docs.github.com/en/rest/repos/repos#get-a-repository)

AutoOpsAI stores catalog and workspace polling history from the time it begins collecting. The hourly weather feed is timestamped by the provider's model hours. The other starter catalog feeds and workspace series use the application's fetch time. You can connect further public URLs yourself. Private sources and licensed feeds require authorized provider-specific integrations.

## What happens from the browser to the database

1. The browser loads the React app. In the public Compose layout, a host reverse proxy terminates HTTPS and Nginx serves the frontend and proxies API and WebSocket requests to Spring Boot.
2. On sign-in, Spring applies rate limits and verifies the password against its BCrypt hash. The frontend keeps the access token in memory. A rotating refresh cookie restores the session after reload. Resource API endpoints check ownership before reading or changing workspace data.
3. Spring's catalog job polls its fixed provider URLs approximately every five minutes by default. The workspace scheduler polls each active resource according to its configured interval and account quota. Both paths use the same HTTP probe and egress policy. The production stack routes outbound probes through Squid.
4. Catalog polling stores selected numeric values, the poll outcome, and timestamps. Workspace polling stores availability, latency, and numeric JSON metrics, plus separate freshness, field-check, and schema evidence. Repeated failures are grouped into an incident and a passing poll records recovery.
5. The dashboard asks the history API for a metric and time interval. PostgreSQL filters matching samples by timestamp and groups them into roughly 120 buckets. Each populated bucket returns the average, minimum, maximum, and sample count.

## Integrations and billing

The **Integrations** page starts account-owned monitoring for Open-Meteo, USGS, public GitHub repositories, World Bank data, custom JSON APIs, or websites. Pricing reads configured Stripe prices, and paid plans use hosted Checkout. Signed Stripe events drive the plan and monitor quota shown in the workspace. [Stripe setup guide](BILLING.md) · [Payment gateway architecture](PAYMENT_ARCHITECTURE.md)

## Time-series storage and controls

AutoOpsAI uses PostgreSQL as its time-series store. Private workspace samples live in `metrics`. Shared public samples live in `catalog_samples`, with provider poll outcomes in `catalog_feed_status`. The workspace index leads with resource and metric, then timestamp. The catalog has a unique index over feed, metric, and sample timestamp.

- Choose **Last hour**, **Last 24 hours**, **Last 7 days**, **Last 30 days**, or a **Custom range** of up to 30 days.
- Custom input uses the browser's local time. The request sends UTC timestamps, includes the start, and excludes the end.
- Each displayed point summarizes an interval. The recent sample explorer on workspace dashboards still shows individual polls and associated check evidence.
- The retention job prunes metrics, catalog samples, and incident history after 30 days by default. If a shorter retention window is configured, older time ranges will contain fewer samples.
- PostgreSQL handles queries at the current scale. A future high-volume deployment could benchmark native time partitioning or a time-series extension before changing storage.

## Accounts and access

PostgreSQL stores registered usernames, password hashes, and account metadata in `users`. Refresh-session records are in `refresh_tokens`, and account-owned resources reference the account ID. The catalog stores public measurements separately from account-owned metrics. Catalog reads require sign-in but all signed-in accounts can view the same catalog.

## Running it

Follow [local setup](LOCAL_SETUP.md). Open the app, sign in, then select **Live data**. The local catalog is enabled by default. The public Compose overlay uses explicit opt-in with `APP_CATALOG_ENABLED=true`. Check provider terms for your deployment before enabling the catalog, and allow `api.open-meteo.com`, `earthquake.usgs.gov`, and `api.github.com` if you configure a restrictive allowlist. Use the [controlled feed walkthrough](FEED_CHECK_DEMO.md) to reproduce API data-quality failures. [Open-Meteo terms](https://open-meteo.com/en/terms)

## Design diagrams

- [Project HLD](HLD.md) · [PNG](architecture/AutoOpsAI-HLD-current.png)
- [Project LLD](LLD.md) · [PNG](architecture/AutoOpsAI-LLD-current.png)
- [Payment HLD PNG](architecture/AutoOpsAI-Stripe-HLD.png) · [Payment LLD PNG](architecture/AutoOpsAI-Stripe-LLD.png)
- [Interview prep](INTERVIEW_PREP.md)
