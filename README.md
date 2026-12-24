# AutoOpsAI

Full-stack resource monitoring and dashboard generation platform.

## Local setup
Follow the [local development and data guide](docs/LOCAL_SETUP.md) to create the PostgreSQL database, run all three services, connect open JSON data, and inspect persisted metrics.

## Backend
```bash
cd backend
APP_AUTH_SECURE_COOKIE=false ./mvnw spring-boot:run
```
Configure PostgreSQL with `DB_URL`, `DB_USER`, and `DB_PASSWORD`. Flyway applies schema migrations on startup.
For deployments outside localhost, set `VITE_API_BASE_URL` to the browser-reachable backend URL and `APP_CORS_ALLOWED_ORIGINS` to a comma-separated list of trusted frontend origins. The Docker frontend image consumes `VITE_API_BASE_URL` at build time.

## Sign-in and access control

Register with a username and a password of at least 12 characters and at most 72 UTF-8 bytes. Public registration assigns the standard user role. Each account can access its own resources, dashboards, widgets, metrics, alerts, and live updates.

The SPA keeps the 15-minute access token in memory. A rotating HttpOnly refresh cookie restores the session after reload and expires after 30 days by default. Signing in again replaces the account's previous session. Signing out revokes the session immediately. Existing accounts keep their passwords and data and sign in again after upgrading.

For HTTPS, set `APP_AUTH_SECURE_COOKIE=true` and supply a stable `JWT_SECRET` generated with `openssl rand -hex 32`. Keep the UI and API on the same site so the refresh cookie works, ideally under one origin. Local Docker Compose proxies `/api` and `/ws` through the frontend by default. For local development with separate ports, use the same hostname for both URLs.

The [implementation notes and improvement plan](docs/GAP_ANALYSIS.md) cover API client changes, deployment settings, and the remaining work.

## Connecting real data

Open **Live data** for the shared public catalog. Use **Time-range history** to select a preset or a custom window on catalog and workspace charts. See the [project guide](docs/PROJECT_GUIDE.md) for how the built-in feeds and stored history work.

From the monitoring workspace, choose **Add resource**, select a preset, and choose **Connect resource**. The first sample appears after the configured polling interval. The dashboard opens the new resource, and the **Metric explorer** lets you select a metric, choose up to 120 samples, and inspect values on the chart. For JSON APIs, selecting a numeric field plots its history.

| Preset | What you can inspect | Default polling |
| --- | --- | --- |
| [Delhi weather](https://api.open-meteo.com/v1/forecast?latitude=28.6139&longitude=77.2090&current=temperature_2m,relative_humidity_2m,wind_speed_10m&timezone=GMT&timeformat=unixtime) | Open-Meteo current temperature, humidity, and wind | 5 minutes |
| [Global earthquakes](https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson) | USGS count and recent magnitudes of earthquakes at magnitude 4.5 or above | 5 minutes |
| [GitHub Docs repository](https://api.github.com/repos/github/docs) | Stars, forks, and open issues | 15 minutes |
| [India population](https://api.worldbank.org/v2/country/IND/indicator/SP.POP.TOTL?format=json&mrnev=1) | The latest available annual population figure | 1 hour |

The timestamp on the chart is when AutoOpsAI polled the endpoint. An annual population figure will repeat until the source publishes another value. Review provider terms and attribution before commercial or higher-volume use. [Open-Meteo documentation](https://open-meteo.com/en/docs) · [USGS GeoJSON specification](https://earthquake.usgs.gov/earthquakes/feed/v1.0/geojson.php) · [GitHub repository API](https://docs.github.com/en/rest/repos/repos#get-a-repository) · [World Bank API](https://datahelpdesk.worldbank.org/knowledgebase/articles/898581-api-basic-call-structures)

The connector stores health metrics and numeric JSON values in PostgreSQL. Numeric fields use `DATA_*` metric types, with the JSON path, source URL, and unit when available in metadata. The dashboard uses the authenticated endpoint `GET /api/metrics/resource/{resourceId}/series?metricType=AVAILABILITY&limit=30` to retrieve the newest samples for one metric.

API resources expose poll activity, schema changes, and feed checks at `GET /api/metrics/resource/{resourceId}/quality`. Configure a source timestamp and required fields during onboarding or through **Edit checks**. The dashboard shows why a poll failed, the last passing values, and when the incident recovered. Try it with the [local Open-Meteo and controlled feed demo](docs/FEED_CHECK_DEMO.md).

For downloaded CSV or larger historical datasets, add a dedicated import pipeline rather than registering the file URL as a monitor; CSV ingestion is not implemented yet.
Metrics, schema changes, and feed incident history expire after 30 days by default. Set the window for your deployment before running an upgrade against existing data.

## Integrations and billing

Open **Integrations** to connect a built-in provider or set up a public website or JSON API monitor. See the [Stripe setup guide](docs/BILLING.md) to enable hosted Checkout and the customer portal for Pro and Enterprise.

## Architecture

- [Project and data flow guide](docs/PROJECT_GUIDE.md)
- [Project high-level design](docs/HLD.md) · [PNG](docs/architecture/AutoOpsAI-HLD-current.png)
- [Project low-level design](docs/LLD.md) · [PNG](docs/architecture/AutoOpsAI-LLD-current.png)
- [Stripe payment architecture](docs/PAYMENT_ARCHITECTURE.md) · [HLD PNG](docs/architecture/AutoOpsAI-Stripe-HLD.png) · [LLD PNG](docs/architecture/AutoOpsAI-Stripe-LLD.png)
- [Interview prep and demo script](docs/INTERVIEW_PREP.md)

## Frontend
```bash
cd frontend
npm install
npm run dev
```

## Public deployment

Use the [public deployment guide](docs/PUBLIC_DEPLOYMENT.md) to run the isolated Compose stack behind a TLS reverse proxy and configure rate limits, monitoring quotas and retention.

## Docker
Build the backend jar first, then run the stack:
```bash
cd backend && ./mvnw clean package -DskipTests
cd ..
docker compose -f docker/docker-compose.yml up --build
```
