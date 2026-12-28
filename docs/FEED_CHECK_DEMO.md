# Demo API feed checks locally

Follow [local setup](LOCAL_SETUP.md) for Java, Node, and PostgreSQL. For this demo use a separate local database, since the temporary egress proxy only serves the controlled fixture and built-in public providers.

## Start the demo

From the project root, start the loopback-only fixture in a separate terminal.

```sh
printf '%s\n' healthy > /tmp/autoops-feed-phase
python3 scripts/feed_check_demo.py --phase-file /tmp/autoops-feed-phase
```

Set the usual local database and JWT environment variables for Spring Boot. Use these monitoring settings only for this demo.

```sh
export APP_MONITOR_EGRESS_PROXY=http://127.0.0.1:8879
export APP_MONITOR_ALLOWED_HOSTS=fixture.autoops.test,api.open-meteo.com,earthquake.usgs.gov,api.github.com,api.worldbank.org
export APP_MONITOR_MIN_INTERVAL_SECONDS=10
export APP_AUTH_SECURE_COOKIE=false
cd backend
./mvnw spring-boot:run
```

Start the frontend from `frontend` with `npm run dev` and open [AutoOpsAI](http://localhost:5173). Sign in with an existing local account or use the [beta invitation runbook](PRIVATE_BETA.md) to create one. In **Onboard a resource**, select **Delhi weather** and connect it. The preset checks the weather model's current valid time and the three numeric weather fields. The timestamp represents the time of the model value, rather than the model run's publication time. [Open-Meteo Weather Forecast API](https://open-meteo.com/en/docs)

To add the controlled feed, select **Delhi weather** on the onboarding page again to copy the field rules. Change the name to **Controlled weather feed**, the URL to `http://fixture.autoops.test/weather`, and the poll interval to **10 seconds**. Connect it and open its **Feed checks** card.

## Reproduce an incident

Wait for a passing poll, then run the following commands one at a time from another terminal. Wait for the corresponding dashboard update before running the next command.

| Phase | Command | Dashboard result |
| --- | --- | --- |
| Stale timestamp | `printf '%s\n' stale > /tmp/autoops-feed-phase` | HTTP 200, **Stale**, and one **Failure started** entry. Subsequent identical polls leave the timeline unchanged. |
| Wrong type | `printf '%s\n' wrong-type > /tmp/autoops-feed-phase` | HTTP 200, **Fresh**, **Failed**, and a **Failure changed** entry for `/current/temperature_2m`. |
| Recovered | `printf '%s\n' healthy > /tmp/autoops-feed-phase` | **Fresh**, **Passed**, and **Recovered**. The last passing timestamp and values advance. |

You can also try the `out-of-range`, `missing-field`, and `unavailable` phases. In **Metric explorer**, select **Availability** and inspect a chart point from the stale phase to see HTTP 200 alongside its feed-check failure.

The production Compose egress settings remain separate. Stop the demo proxy and remove the demo environment variables before starting a regular local monitoring session.
