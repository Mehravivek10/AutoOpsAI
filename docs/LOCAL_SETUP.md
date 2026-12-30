# Local development and data guide

These steps run PostgreSQL, the Spring Boot API, and the React app directly on a development machine. Docker is optional.

## 1. Install prerequisites

- Java 21
- Node.js 20 or newer and npm
- PostgreSQL 16 or newer
- Git

On macOS with Homebrew:

```bash
brew install postgresql@18
brew services start postgresql@18
```

Check that PostgreSQL accepts connections:

```bash
pg_isready -h localhost -p 5432
```

It should report `accepting connections`. If PostgreSQL is already installed, start the version you have rather than installing another one.

## 2. Create the local database and login

If you already have a working AutoOps database, verify its connection first and keep using its existing role. Do not recreate or reset a database that contains data:

```bash
psql -h localhost -U "$(id -un)" -d autoops -c 'select current_database(), current_user;'
```

For the existing Homebrew development setup, the backend can use the database name `autoops` and your local OS username. Skip database creation and use those same connection settings to start it.

For a fresh local database, connect as a PostgreSQL administrator:

```bash
psql -d postgres
```

For a new local development database, run the following in the `psql` prompt, changing the example password to your own local-only password:

```sql
CREATE ROLE autoops WITH LOGIN PASSWORD 'replace-with-a-local-password';
CREATE DATABASE autoops OWNER autoops;
\q
```

If the role or database already exists, do not create it again. Make sure the configured database user can create and alter tables in the `autoops` database, since Flyway applies migrations when the backend starts.

Test the database login:

```bash
psql -h localhost -U autoops -d autoops -W -c 'select current_database(), current_user;'
```

Enter the same password configured for the role. Database connection settings used by the backend:

- `DB_URL`: normally `jdbc:postgresql://localhost:5432/autoops`
- `DB_USER`: normally `autoops`
- `DB_PASSWORD`: the password assigned to that PostgreSQL role

## 3. Start the backend

Open a terminal at the repository root and run:

```bash
cd backend
export DB_URL='jdbc:postgresql://localhost:5432/autoops'
export DB_USER="$(id -un)"
export JWT_SECRET="$(openssl rand -hex 32)"
export APP_AUTH_SECURE_COOKIE=false
./mvnw spring-boot:run
```

For the current local Homebrew setup, PostgreSQL trusts local connections for the macOS user, so `DB_PASSWORD` is not needed. If you created the separate `autoops` role in step 2, set `DB_USER='autoops'` and `DB_PASSWORD='replace-with-a-local-password'` to the password you chose. Keep this terminal running. On first startup, Flyway creates or upgrades the schema; Hibernate then validates it.

Check the health endpoint in another terminal:

```bash
curl http://localhost:8080/actuator/health
```

Expected response includes `"status":"UP"`.

## 4. Start the frontend

Existing accounts can sign in directly. For a new database, [issue a private beta invitation](PRIVATE_BETA.md) after Flyway finishes and redeem it at `/register`.

Open a second terminal at the repository root:

```bash
cd frontend
npm ci
VITE_API_BASE_URL='http://localhost:8080' npm run dev -- --host 0.0.0.0
```

Open <http://localhost:5173>. Keep the terminal running. Stop either development server with `Ctrl+C`; PostgreSQL can remain running.

## 5. Sign in

Use **Register** on the login screen to create a local account. Demo credentials only work if the database has the demo user seeded:

- Username: `demo-open-data`
- Password: `Demo123456!`

The browser sends API calls to `VITE_API_BASE_URL`; the backend connects to the database using `DB_URL`, `DB_USER`, and `DB_PASSWORD`. These are separate connections.

## 6. Connect test or real data

In the app, choose **Add resource** and either select a preset or enter a public endpoint:

- **Open-Meteo**: live weather JSON; the preset is already available in onboarding.
- **GitHub REST API**: public repository JSON; unauthenticated requests have rate limits.
- **REST Countries**: public country JSON.
- **World Bank API**: public indicator JSON.
- **Your API**: enter a public `http` or `https` URL that returns JSON.

The current connector makes unauthenticated GET requests. It blocks local/private-network targets, limits requests and response size, and polls no faster than every 30 seconds by default. Choose a polling interval that respects the source's terms and rate limits. Do not put API keys, passwords, or other secrets in the URL: resource URLs are stored in the database, and authenticated-API credentials are not yet supported.

For each successful JSON poll, AutoOps stores health metrics and up to 25 numeric JSON values. It establishes a schema baseline, then records events when paths are added, removed, or change type. The dashboard's **Data trust** card shows freshness and recent schema changes. Freshness currently means time since the last successful poll, not the timestamp of the source's underlying data.

To test schema drift, point a test resource at a public JSON endpoint whose response shape you control, then change a field or its type between successful polls. The app records the difference after the next poll.

## 7. Check data in PostgreSQL

Open another terminal:

```bash
psql -h localhost -U autoops -d autoops -W
```

For the existing local Homebrew role, use `psql -d autoops` instead.

List the core data:

```sql
\dt
SELECT resource_name, resource_type, status, monitoring_frequency
FROM resources
ORDER BY created_at DESC;

SELECT r.resource_name, m.metric_type, m.metric_value, m.created_at, m.metadata
FROM metrics m
JOIN resources r ON r.id = m.resource_id
ORDER BY m.created_at DESC
LIMIT 30;

SELECT resource_id, signature, fields, observed_at
FROM resource_schema_snapshots;

SELECT resource_id, event_type, severity, details, observed_at
FROM data_quality_events
ORDER BY observed_at DESC
LIMIT 20;
```

Type `\q` to exit. You can also connect an IDE's PostgreSQL data-source view with host `localhost`, port `5432`, database `autoops`, and the same role/password.

## 8. Troubleshooting

- **Connection refused on port 5432:** start PostgreSQL and check `pg_isready -h localhost -p 5432`.
- **Password authentication failed:** verify `DB_USER` and `DB_PASSWORD` match the PostgreSQL role. Re-test with the `psql` command above.
- **Flyway or Hibernate schema error:** check the backend log and confirm the configured database is the intended `autoops` database. Do not point the app at a production database during development.
- **Frontend cannot reach API:** start the backend, check `http://localhost:8080/actuator/health`, and restart Vite with `VITE_API_BASE_URL='http://localhost:8080'`.
- **No numeric values appear:** confirm the source URL returns JSON and the resource shows successful checks. Website resources produce health metrics; JSON data extraction applies to API resources.
- **Demo login fails:** create an account using the Register option, or verify that the demo account exists in this database.

## Scope and safety notes

- CSV and local-file imports are not implemented. A CSV URL is not a supported data source.
- Authenticated API connectors and secret storage are not implemented; use public endpoints only.
- Metrics and quality events currently have no automatic retention policy and will accumulate.
- Use a separate development database. Flyway applies migrations automatically at startup.
- The Docker Compose setup is an alternative, not a prerequisite. Its default credentials are for local development only.
