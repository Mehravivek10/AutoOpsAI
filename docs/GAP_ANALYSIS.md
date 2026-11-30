# AutoOpsAI — Remaining Work

## P0 — In progress or remaining
- Real HTTP monitoring: replace fixed sample metrics
- SSRF protection: block loopback/private/link-local/multicast targets
- Dashboard ownership: verify owner in generation, by-resource, refresh and regenerate
- Refresh-token security: hash/rotate/revoke tokens
- WebSocket security: restrict origins and authenticate STOMP
- CORS: use explicit origins
- Typed API errors: 400/401/403/404/409/500

## P1
- Implement dashboard refresh and regeneration
- Persist dashboardId for metrics
- Restore collectors after restart
- Stop collectors on disable/delete/update
- Use resource monitoringFrequency
- Add metric retention/aggregation
- Add alert thresholds and notification delivery
- Complete resource update validation

## P2
- Protected frontend routes
- STOMP progress subscription
- Dashboard detail/widget charts
- Resource edit/delete/enable/disable controls
- Refresh-token interceptor and logout
- Loading/empty/error states
- Remove outdated landing claims

## P3
- PostgreSQL/Testcontainers integration tests
- Auth and refresh-token tests
- Resource/dashboard ownership tests
- Real HTTP monitoring tests
- Frontend unit and end-to-end tests
- Docker Compose clean-machine validation
- CI pipeline
- OpenAPI/Swagger
- Structured logging, tracing and metrics

## P4
- Teams/RBAC
- Cloud-provider resource adapters
- Alert channels and incidents
- SSO/OIDC
- Billing and quotas
- Multi-region monitoring

## Recommended Sequence
1. HTTP monitoring and SSRF protection
2. Dashboard/resource authorization
3. Refresh-token lifecycle
4. Dashboard refresh/regeneration
5. Collector persistence/restoration
6. Frontend dashboard/WebSocket UI
7. Security/CORS hardening
8. Integration and end-to-end testing
9. Docker/CI/OpenAPI/observability
10. Product enhancements

