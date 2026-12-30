# Public deployment

Use the public Compose overlay on a Linux host with Docker Engine 28 or later and a current Docker Compose v2. The overlay uses isolated bridge networks and Compose merge tags. Keep one AutoOpsAI backend instance. Auth limits and quota checks share PostgreSQL, while collectors and live WebSocket subscriptions run in the backend process.

## Configuration

Copy the repository's `.env.example` to `.env` and set a strong `POSTGRES_PASSWORD`, a stable `JWT_SECRET` generated with `openssl rand -hex 32`, and `APP_PUBLIC_ORIGIN` to the exact public HTTPS origin. If you reuse a PostgreSQL volume, match the role's existing password or rotate that password in PostgreSQL before changing the environment value. The public overlay enables secure cookies, disables API documentation, and leaves the backend and database without published ports.

From the project root, build and start the public stack.

```sh
docker compose -f docker/docker-compose.yml -f docker/docker-compose.public.yml up -d --build
```

Point your host's TLS reverse proxy at `http://127.0.0.1:4173` or the configured `APP_INGRESS_PORT`. Forward WebSocket upgrades, preserve the public host, and **overwrite** incoming `X-Real-IP` with the verified client address. The frontend trusts that header from the host gateway on the ingress bridge. The backend trusts it only from the frontend container. If a CDN or load balancer sits in front of the TLS proxy, configure trusted upstream addresses there before deriving the client IP. Confirm with two distinct clients that they get independent rate-limit buckets.

For Nginx on the host, put this location block in the site's existing HTTPS server configuration.

```nginx
location / {
    proxy_pass http://127.0.0.1:4173;
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection $autoops_connection_upgrade;
    proxy_read_timeout 120s;
}
```

Define the variable once in Nginx's `http` context.

```nginx
map $http_upgrade $autoops_connection_upgrade {
    default upgrade;
    ''      close;
}
```

The public overlay reserves IPv4 subnets `172.28.190.0/28`, `172.28.191.0/28`, and `172.28.193.0/28`. If these conflict with your infrastructure, change the subnets and the matching static addresses and ACLs in the overlay, Nginx and Squid configuration together.

## Rate limits and quotas

| Setting | Default | Behavior |
| --- | --- | --- |
| `APP_AUTH_LOGIN_LIMIT` and `APP_AUTH_LOGIN_WINDOW` | 10 in `PT1M` | Counts every login POST per IPv4 address or IPv6 /64 prefix. |
| `APP_AUTH_REGISTRATION_LIMIT` and `APP_AUTH_REGISTRATION_WINDOW` | 5 in `PT10M` | Uses a separate registration window for each client. |
| `APP_MONITOR_MAX_RESOURCES` | 20 | Counts all saved resources per account. |
| `APP_MONITOR_MAX_ACTIVE` | 10 | Counts active resources per account. Pausing a monitor releases an active slot. |
| `APP_MONITOR_MIN_INTERVAL_SECONDS` | 30 | Enforced on create and update. Faster legacy intervals are clamped at runtime. |

Authentication requests above the limit return 429 with `Retry-After`. Resource creation or activation above quota returns 409. Resources already over the configured maximum stay in the database. Where existing active resources exceed the new limit, the scheduler runs the oldest eligible resources up to the cap. Pause surplus resources or delete unused resources to come within quota. The first probe runs after the selected interval.

## Outbound traffic

The backend runs on isolated networks. Its monitor pipeline reaches public targets through Squid. The proxy accepts traffic only from the backend on the probe network and checks resolved destination addresses. It allows HTTP GET and HEAD on port 80 and HTTPS tunnels on port 443. The monitor keeps TLS certificate verification enabled, refuses redirects and URL credentials, and bounds response reads. Hosts with private, loopback, link-local or special-use IP addresses are denied.

Set `APP_MONITOR_ALLOWED_HOSTS` to a comma-separated list of exact hostnames if the service should monitor only approved domains. An empty list allows eligible public hosts. In the isolated deployment, domain resolution happens at the proxy when a probe runs. Use infrastructure egress policy for any additional organization-specific ranges, including internal services hosted on public IP addresses.

## Data retention

| Setting | Default |
| --- | --- |
| `APP_METRIC_RETENTION` | `P30D` |
| `APP_RETENTION_INTERVAL` | `PT1M` |
| `APP_RETENTION_BATCH_SIZE` | 5,000 rows |
| `APP_RETENTION_MAX_BATCHES` | 10 per table per run |

Retention permanently deletes expired metrics and schema-change events in bounded batches. Current schema baselines are retained. Expired rate-limit counters are also pruned. Set `APP_METRIC_RETENTION=P0D` to disable expiry of metrics and schema-change events while preserving counter cleanup. Back up existing data before enabling cleanup on an established database or shortening the window. The migration adds indexes to the timestamp columns, so allow time for index creation when upgrading a large database.

## Deployment verification

Issue invitations only to approved beta users. Use the [private beta runbook](PRIVATE_BETA.md) to provision a first account. Existing accounts can sign in directly.

- Confirm your public app serves HTTPS and sign-in issues a Secure, HttpOnly refresh cookie.
- Verify a second client still can authenticate after the first receives a 429.
- Add an approved public resource and allow at least one configured polling interval for data. Confirm a private target is denied and the backend has no direct route to the internet.
- Verify the current retention window matches the data you intend to keep and that cleanup leaves recent rows and schema baselines intact.
