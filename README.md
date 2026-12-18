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
AutoOps monitors public HTTP/JSON endpoints and stores endpoint health plus numeric JSON values in PostgreSQL. Create an account, open **Add resource**, select a preset, and connect it. Metrics begin collecting when the resource is created; polling frequency is configurable (minimum 30 seconds by default).

Public API examples:
- [Open-Meteo](https://open-meteo.com/en/docs): live weather observations/forecast; the Delhi preset is available in onboarding. Review its attribution and usage terms before production use.
- [GitHub REST API](https://docs.github.com/en/rest): public repository metadata; unauthenticated requests are rate limited.
- [REST Countries](https://restcountries.com/): country metadata, including population and area.
- [World Bank Open Data API](https://datahelpdesk.worldbank.org/knowledgebase/articles/889392): country indicators such as population and GDP, including the India population preset in onboarding.

The current connector stores numeric JSON values as `DATA_*` metric rows, with their JSON path, source URL, and unit in metadata. Health metrics are stored separately. Read them with authenticated endpoints:
`GET /api/metrics/resource/{resourceId}` and `GET /api/metrics/resource/{resourceId}/summary`.
API resources also expose freshness and schema-change details at `GET /api/metrics/resource/{resourceId}/quality`. The first valid JSON response establishes a schema baseline; later added, removed, or type-changed fields are recorded as data-quality events.

For downloaded CSV or larger historical datasets, add a dedicated import pipeline rather than registering the file URL as a monitor; CSV ingestion is not implemented yet.
Metrics and schema-change events expire after 30 days by default. Set the window for your deployment before running an upgrade against existing data.

## Architecture
- [High-Level Design](docs/architecture/AutoOpsAI-HLD.png)
- [Low-Level Design](docs/architecture/AutoOpsAI-LLD.png)

## Architecture
- [High-Level Design](docs/architecture/AutoOpsAI-HLD.png)
- [Low-Level Design](docs/architecture/AutoOpsAI-LLD.png)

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
