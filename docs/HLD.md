# AutoOpsAI — High-Level Design (HLD)

## 1. Purpose
AutoOpsAI registers websites/APIs, performs periodic monitoring, generates dashboards/widgets, persists metrics and streams dashboard-generation progress.

## 2. System Context
```mermaid
flowchart LR
  User --> SPA[React/Vite SPA]
  SPA -->|JSON REST| API[Spring Boot API]
  SPA -->|STOMP/SockJS| WS[WebSocket broker]
  API --> DB[(PostgreSQL)]
  API --> Generator[Async dashboard generator]
  Generator --> Collector[Metric collectors]
  Collector --> Targets[External websites/APIs]
  Collector --> DB
```

## 3. Logical Architecture
- **Presentation:** React, Material UI, Zustand, Axios, React Router
- **API:** Spring MVC REST, Spring Security, JWT, Bean Validation
- **Application:** auth, resource lifecycle, dashboard strategies, async generation
- **Monitoring:** RxJava probes, scheduled collectors, metric persistence
- **Real-time:** Spring WebSocket/STOMP/SockJS
- **Persistence:** PostgreSQL, Spring Data JPA, Flyway

## 4. Core Workflows
### Registration/Login
The client submits credentials. AuthService issues an access JWT for browser memory and a rotating refresh token in an HttpOnly cookie. The server checks the account session on protected requests.

### Resource Onboarding
Client creates resource → ownership/auth is validated → resource is persisted → dashboard generation is queued asynchronously after commit → progress is published over WebSocket.

### Monitoring
Resource type selects WebsiteMonitor or ApiMonitor → periodic probe executes → latency/status/availability metrics are emitted → metric persistence stores data.

## 5. Data Model
```mermaid
erDiagram
  USERS ||--o{ REFRESH_TOKENS : owns
  USERS ||--o{ RESOURCES : owns
  RESOURCES ||--o{ DASHBOARDS : generates
  DASHBOARDS ||--o{ WIDGETS : contains
  RESOURCES ||--o{ METRICS : produces
  DASHBOARDS o|--o{ METRICS : associates

  USERS {bigint id PK varchar username UK varchar password}
  REFRESH_TOKENS {bigint id PK varchar token UK bigint user_id FK timestamp expiry}
  RESOURCES {uuid id PK bigint user_id FK varchar resource_name varchar resource_type text resource_url varchar status}
  DASHBOARDS {uuid id PK uuid resource_id FK bigint user_id FK varchar dashboard_name varchar status}
  WIDGETS {uuid id PK uuid dashboard_id FK varchar widget_name varchar widget_type text configuration}
  METRICS {uuid id PK uuid resource_id FK uuid dashboard_id FK varchar metric_type double value jsonb metadata}
```

## 6. API Areas
- `/api/auth/**`: register, login, refresh, logout
- `/api/resources`: CRUD, enable/disable and ownership-scoped listing
- `/api/dashboards/**`: generation, detail, widgets, refresh and regenerate
- `/actuator/health/**`: liveness/readiness
- `/ws`: SockJS/STOMP endpoint

## 7. Security
- JWT authentication backed by a revocable account session
- BCrypt password hashing
- Refresh token hashes stored in PostgreSQL
- Authenticated resource/dashboard operations
- WebSocket and CORS origin restrictions remain to be hardened

## 8. Deployment
Browser → Nginx/Vite build → Spring Boot API → PostgreSQL. Docker assets exist for local/container deployment.

## 9. Reliability and Scaling
- Durable dashboard/monitoring jobs are needed for production
- In-memory collectors must be persisted/restored
- Multiple API instances require distributed scheduling and WebSocket broadcasting
- Target probes require retry/backoff, timeout and SSRF controls

## 10. Risks
- Monitoring currently needs real HTTP implementation
- Dashboard refresh/regenerate remain placeholders
- Frontend dashboard detail and WebSocket subscription remain incomplete
- Refresh-token rotation and distributed session security need strengthening
- Test coverage is incomplete

