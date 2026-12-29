# Phase 2B engineering report

Baseline [8df45c1](https://github.com/Mehravivek10/AutoOpsAI/commit/8df45c1) already included PostgreSQL row locking, expiry fencing, per-organization budgets, incident deduplication, mandatory membership checks, bearer encryption, public-address validation and a bounded HTTP client. The changes below extend those paths. No broker or separate scheduler service is needed.

## Runtime and schema

V21 adds `monitor_workers`, claim metadata on `monitor_jobs`, and worker ID, scheduled time and claim time on `monitor_runs`. Existing runs keep null provenance. Partial indexes cover outstanding leases and unclaimed due jobs. Start worker replicas only after migration. Drain older workers before enabling the new ones so every claim uses the new process identity.

Each scheduler starts with a random process ID. A five-second heartbeat updates a database timestamp. The dashboard treats a missed 15-second window as stale for up to 24 hours. A normal exit marks that worker stopped. Heartbeats are diagnostic and never renew job leases. Historical worker rows need periodic administrative review. A healthy process heartbeat cannot prove that every individual lane is advancing.

The queue claims one eligible row per free lane in due-time order. It locks the organization admission budget and job, skips locked rows, and rechecks concurrency and rate limits before committing. The worker holds no transaction across HTTP. Remaining work is pulled immediately after a result. Idle lanes wait 250–599 ms. Transaction errors back off with jitter up to 16 seconds, with continued attempts during a database outage. Inconclusive checks use half-to-full exponential jitter capped at the regular interval. After APP_ENGINE_RETRIES attempts the normal interval resumes. Transaction failures do not count as customer downtime.

Result acceptance requires the current resource, organization, process ID, lease token and unexpired database-clock deadline. The same transaction updates metrics, incident state, timeline and the next schedule. A stale reply cannot advance a streak. A lost worker may have reached the target before a replacement sends another request. Use safe, read-only probes. A check or its external effects can occur more than once.

## Failure drills

`scripts/reliability/failover.py` creates a private PostgreSQL cluster, a controlled HTTP responder and dedicated JVMs. It signals only processes it starts. It requires local JDK 21 and PostgreSQL tools, ports 8211, 8212 and 55491. Run from the repository root with JAVA_HOME configured.

```sh
python3 scripts/reliability/failover.py backend/target/backend-0.0.1-SNAPSHOT.jar
```

| Exercise | Observed outcome |
| --- | --- |
| Kill before claim and restart the whole application | Job inserted while down completed within 0.02 s of the new HTTP health check returning UP. Startup duration excluded. |
| Kill after claim while fixture holds the HTTP request | Replacement committed in 30.87 s. |
| Kill after HTTP response, before persistence | Held the resource row, confirmed the DB lock wait and killed the claimant. Replacement committed in 30.44 s. |
| Suspend process, expire lease and resume stale worker | Detected missed heartbeat. Replacement committed and duplicate check passed in 32.78 s, including a two-second observation after resume. |
| Stop isolated PostgreSQL for nine seconds | Application remained running. A new due job completed 1.14 s after database restart and enqueue. |
| Graceful exit | Zero outstanding leases. |

Each failure drill used an HTTP 503 response and a one-failure threshold. The harness checked a single accepted run, a single incident and one opening event for each monitored resource. The normal default remains three failures. Concurrent PostgreSQL tests cover eight competing claims, stale and repeated deliveries, pause invalidation, quotas and tenant access.

## Controlled load results

Apple M2, eight CPU cores, 8 GiB RAM, macOS arm64. Native PostgreSQL 18.7, Java 21, two application processes with four lanes and 240 MiB max Java heap each, Hikari maximum ten connections per process. The Python standard-library driver seeded ten active website monitors per synthetic account, all due together. The loopback HEAD responder waited 40 ms, returned 503 for 10% and 200 for the rest. One-hour intervals isolate a single scheduling wave. The threshold was one failure to exercise incident writes. Earlier tiers were paused. Only synthetic records were written to a new database.

```sh
python3 scripts/reliability/load.py backend/target/backend-0.0.1-SNAPSHOT.jar --max 1000
```

Default ceiling is 100. Stop on any failed reconciliation or less than 1,200 MiB available at the beginning of a tier. Reserve extra disk and memory for JVMs, PostgreSQL WAL and host swap. The driver requires a local PostgreSQL server accepting the same user on its default socket and loopback port 5432. It retains test databases and logs for inspection.

| Active | Elapsed s | Checks/s | Completed | Target failures | Max waiting → final | Peak leased | Duplicate results |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 100 | 1.12 | 89.68 | 100% | 10 | 99 → 0 | 6 | 0 |
| 500 | 4.08 | 122.41 | 100% | 50 | 500 → 0 | 8 | 0 |
| 1,000 | 8.53 | 117.27 | 100% | 100 | 1,000 → 0 | 8 | 0 |

| Active | P95 scheduling ms | P95 due to result ms | P95 incident write ms | P95 overview ms | API samples | Mean aggregate SQL ms |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 100 | 913.87 | 962.77 | 11.51 | 82.13 | 4 | 0.137 |
| 500 | 3,838.42 | 3,896.88 | 8.85 | 45.26 | 14 | 0.151 |
| 1,000 | 8,025.29 | 8,072.80 | 8.36 | 39.41 | 28 | 0.179 |

| Active | Mean combined JVM CPU | Combined peak RSS MiB | Peak sampled Hikari active / capacity |
| ---: | ---: | ---: | ---: |
| 100 | 201.2% | 646 | 1 / 20 |
| 500 | 102.1% | 625 | 1 / 20 |
| 1,000 | 77.6% | 571 | 6 / 20 |

Both workers contributed to each tier. The elapsed window starts after SQL seeding and ends after the final sample. Scheduling is claim time minus due time. Due-to-result uses database resource creation to accepted run timestamp. Incident write latency measures run timestamp to incident insertion within the transaction, excluding commit and alert delivery. API timings use one authenticated tenant with ten active monitors and earlier paused monitors. The SQL time is the mean of five EXPLAIN ANALYZE executions of one tenant count/average query after each wave. It does not cover every query. CPU is sampled ps percent, 100% per core. RSS includes shared pages. Peaks are sampled and can miss short activity. Small samples, process warm-up, OS caching and swap affect results.

The initial V20 wave completed 100 checks in 7.55 s (13.24/s) with P95 due-to-result of 6,885 ms. A fixed 500 ms wait on every lane capped dispatch even when the queue was full. Removing that wait materially improved the burst. Baseline API traffic used an empty workspace. The table uses a rerun with populated data. A synchronized 1,000-job burst still waits roughly eight seconds at P95. Schedule staggering, longer steady-state tests and multiple target latencies are higher priorities than batch prefetch. Prefetch could consume leases before a worker is available. Tenant capacity limits prevent one tenant occupying every lane under default settings, but ordering is not strict weighted fairness.

## Backup and recovery runbook

Use PostgreSQL client binaries at least as new as the server. Keep database passwords in an owner-only libpq password file supplied via PGPASSFILE or an equivalent local credential mechanism. Use an encrypted volume outside the checkout for the archive and another independent location for the monitoring encryption key. The custom-format archive is compressed, **not encrypted by pg_dump**. Treat it as customer data. Restrict restore rights and verify trusted provenance before opening a dump.

```sh
python3 scripts/reliability/recovery.py backup autoops /secure/autoops --keep 7
python3 scripts/reliability/recovery.py verify /secure/autoops/ARCHIVE
# Set libpq PGHOST, PGPORT, PGUSER and PGPASSFILE to the isolated recovery server first.
python3 scripts/reliability/recovery.py restore /secure/autoops/ARCHIVE
# One-command drill using a new local socket-only cluster
scripts/reliability/restore-test.sh autoops_engine_preview
```

1. Backup exports a consistent read-only PostgreSQL snapshot, runs pg_dump and streams deterministic SHA-256 fingerprints of every public table from the same snapshot. Archive files are created with a private umask. A successful digest and catalog verification precedes publication. Sorts can consume temporary space. Monitor storage and transaction age on large datasets.
2. Keep at least one active backup. Older verified directory names move to the retired area, preserving recoverability. This is active-set retention. Configure expiry on the retired storage separately. Transfer signed or independently protected checksums with encrypted off-host copies. A local checksum detects corruption but cannot establish provenance against replacement of both files.
3. Restore checks integrity before creating a random dr_ database from template0. It accepts no target database name and never uses clean or overwrite flags. It restores within a transaction, compares all public-table hashes, and checks the Flyway ledger for failures. Owner and ACL grants must be reapplied separately. The drill leaves the stopped isolated cluster and files in a private temporary directory. Do not point the application at a recovered database until credential keys, permissions, schedules, and migration versions are reviewed.
4. In a real recovery, fence old workers, snapshot any surviving source, recover into a fresh database, validate Flyway checksums with the target release, invalidate restored sessions where required and run authenticated smoke checks with workers disabled. Reconcile billing and out-of-band events before enabling claims and moving traffic. Keep the prior system fenced for investigation.

| Local dataset | Verified tables | Restore + validation | Snapshot age at restore start |
| --- | ---: | ---: | ---: |
| V20 preview | 27 | 0.618 s | 2.748 s |
| V21 burst database | 28 | 0.543 s | 1.689 s |

The preview included 7 users, 9 organizations, one project, one environment, one service, three monitors, 7,888 metrics, 636 runs, three incidents and 19 timeline records. The V21 drill covered 1,600 resources and runs, 4,800 metrics and 160 incidents and opening events. Incident events and existing change metadata were checked. The product has no separate comprehensive administrative audit ledger.

These are small local restore measurements including integrity checks and database creation. They exclude provisioning, secret recovery, routing, application startup and incident response. The measured snapshot age is the possible loss window in these immediate drills. A daily successful dump implies up to roughly 24 hours plus backup delay and transfer time between usable snapshots. No periodic backup deployment, continuous WAL archive, full-system RTO or contractual RPO was established.

## Private Compose lab

Use a fresh project name matching the scripts. The lab runs a React build on Nginx, an API replica with job admission disabled, two scheduler/worker replicas from the same application image, PostgreSQL 16, Prometheus and a controlled Nginx responder. No additional application services are required. Only the frontend binds a host port, on loopback. All other networks are internal. The fixture can only return fixed local responses. Never enable arbitrary proxy forwarding in this network.

```sh
python3 docker/lab/init.py
docker compose -p opsphase2b -f docker/compose.lab.yml up -d --build --wait --wait-timeout 200
# Wait for one full scrape after startup. The optional login file must not already exist.
LAB_LOGIN_FILE="$HOME/autoops-lab-login.txt" python3 scripts/reliability/lab.py smoke
python3 scripts/reliability/lab.py dashboard
docker compose -p opsphase2b -f docker/compose.lab.yml stop
```

Open http://localhost:5210 and select Organization health. LAB_PORT changes the UI port. LAB_LANES changes worker concurrency per replica. The smoke test provisions a new synthetic owner, checks six prohibited destinations, creates a service check and verifies the first healthy observation. It uses the lab project only. Use the same secret directory across restarts. Losing the PostgreSQL password or the AES key can prevent recovery. Local secrets are bind-mounted files in a 0700 parent directory, readable inside the containers needing them. Avoid sharing the checkout. Multi-stage Dockerfiles build native images on Apple Silicon. JVM processes run as a non-root user with dropped capabilities. Boot ordering depends on health checks, database and metrics volumes persist, and workers have a 45-second stop grace period.

The lab began with a fresh project and volumes on Docker Desktop 28.4.0 on Apple Silicon. All seven services became healthy and the three scrape targets returned UP. Cached images and build layers were available. Both Playwright tests passed on localhost. The final allowed-origin configuration includes the numeric loopback address as well. The stack was stopped after testing to limit disk and swap pressure. Use a development host with several GB of available storage beyond image requirements.

## Operations and security

The private dashboard separates platform signals from monitored HTTP outcomes. It queries Prometheus from inside its own container, with no host metrics listener. Cluster gauges use max instead of summing duplicate snapshots. Per-process counters reset on restart. Use rates over a window for sustained operation. Configure APP_METRICS_TOKEN with a dedicated random secret of at least 32 characters to enable machine access to GET /actuator/prometheus. The default keeps the existing operations role requirement. The scrape token has no tenant privileges.

| Signal | Investigation |
| --- | --- |
| Live workers drop, stale workers rise or overdue leases grow | Check JVM stops, database availability and starvation. Verify takeover after 30 seconds. |
| Queue lag rises with busy lanes | Compare service time, organization limits and HTTP timeout rates before changing capacity. |
| Worker errors or inconclusive results rise | Inspect database reachability, credential keys, DNS and egress. Keep these separate from HTTP downtime. |
| Target failures or incident openings rise | Inspect customer incident timelines and service health. |
| Incident write failures or rejected deliveries | Check lease expiry, rollback, stale processes and database write latency. |
| HTTP latency and active Hikari connections | Check request pressure and database saturation. APP_DB_POOL_SIZE defaults to 10 per process. |

The metrics endpoint is authenticated and inaccessible through the lab's host proxy. Spring Actuator and Micrometer expose JVM, Hikari and HTTP timing, plus custom low-cardinality worker and result signals. Workers still share application database trust and require authenticated database access. They do not expose an external result submission route. Process UUIDs provide provenance and fencing, not service authentication. Direct HTTP connections validate resolved addresses again. Proxy mode relies on trusted destination enforcement. The lab uses an exact allowlist and a fixed responder. Existing HTTPS bearer checks use authenticated encryption and omit response bodies. The tests cover mixed DNS answers, redirects, private addresses, metadata, oversized bodies and token restrictions. External cloud network controls and arbitrary real resolver behavior were not exercised.

## Regression checks and remaining work

Use a dedicated PostgreSQL test database for ENGINE_TEST_DB and set RUN_CONTAINER_TESTS=true for the isolated PostgreSQL 16 Testcontainers case. The latter binds its database to loopback. Run Maven tests in backend. Frontend lint, Vitest, production build and Playwright are in frontend. For a seeded lab, configure the Playwright base URL to the running lab, disable the default development server and supply the credentials through ENGINE_USER and ENGINE_PASSWORD. Set ENGINE_ORG to Personal workspace, ENGINE_PROJECT to Platform and ENGINE_ENVIRONMENT to Lab. Keep browser traces containing credentials private.

Results covered 58 passing JVM tests plus the separately executed Testcontainers test, one frontend unit test, two Chromium tests, a native process failure drill, two restore drills and the private Compose smoke test. No production targets were used. Next priorities are off-host encrypted backups, WAL recovery, long-duration soak testing, multi-machine partitions and least-privilege database roles. Validate failure budgets and disk headroom before increasing load.
