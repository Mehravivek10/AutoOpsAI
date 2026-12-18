# AutoOpsAI — Low-Level Design (LLD)

## 1. Backend Packages
`controller → service → repository → entity`, with `strategy`, `monitoring`, `security`, `mapper`, `dto`, `exception`, `events` and `websocket` supporting modules.

## 2. Authentication
- `AuthController` exposes register/login/refresh/logout.
- `AuthService` hashes passwords, issues JWTs and serializes sign-in, rotation and sign-out per account. The refresh credential is sent in an HttpOnly cookie and stored as a SHA-256 hash.
- `JwtUtils` creates/parses access tokens.
- `SessionAuthenticator` verifies the JWT, checks the active account session and reads roles from the database. The HTTP filter and STOMP handshake use the same checks.
- `AuthUtil` reads the current user.

## 3. Resources
`ResourceEntity` contains UUID, owner ID, name, type, URL, frequency, status and audit timestamps.

`ResourceService`:
- validates and creates resources
- checks owner ID for update/delete/get/enable/disable
- publishes a resource-created event processed asynchronously after commit

`ResourceRepository` provides paged queries by owner/type/status.

## 4. Dashboards
`DashboardEntity` contains resource/user/name/type/status.
`WidgetEntity` contains dashboard/type/position/configuration.
`MetricEntity` contains resource/dashboard/type/value/metadata/timestamp.

`DashboardGeneratorService` runs asynchronously:
1. load resource
2. select strategy
3. analyze resource
4. discover widgets
5. create dashboard/widgets
6. initialize monitoring
7. mark active
8. publish progress

## 5. Monitoring
- `Monitor` defines the RxJava metric stream contract.
- `WebsiteMonitor`/`ApiMonitor` perform target checks and emit metric objects.
- `MetricCollector` subscribes and forwards emitted values.
- `MonitoringScheduler` tracks collectors in a concurrent in-memory map.
- `MetricPersistenceService` persists metric values.
- `MonitoringEventPublisher` publishes monitoring events.

## 6. WebSocket
- STOMP endpoint: `/ws`
- broker destinations: `/topic`, `/queue`
- user destination: `/user/queue/dashboard-progress`
- progress event: dashboardId, resourceId, stage, percentage, message, timestamp, status

## 7. Database
Flyway migrations create users, refresh_tokens, resources, dashboards, widgets and metrics. Resource, dashboard, widget and metric indexes are created for owner/filter queries.

## 8. Frontend
- React/Vite application shell
- Lazy-loaded landing, login, resource and dashboard modules
- Zustand stores authentication state
- Axios attaches bearer token
- 401 clears local auth state

## 9. Remaining Low-Level Gaps
- Replace simulated probes with real HTTP probes
- use resource monitoringFrequency
- stop and restore collectors by lifecycle
- make dashboard refresh/regeneration real
- add protected routes and WebSocket subscription
- add typed exception responses and frontend refresh handling
- add tests for auth, ownership, monitoring and dashboard generation

