# AutoOpsAI interview prep

## Your 60-second introduction

> AutoOpsAI is a monitoring workspace for public websites and JSON APIs. It measures endpoint health and response time, and it can detect bad data even when a request returns HTTP 200. For example, a feed might respond successfully but contain an old timestamp or an unexpected field type. The app records what failed and when it recovered. The frontend is React, the backend is Spring Boot, and PostgreSQL stores account-scoped telemetry and shared public feeds. I also added a Stripe Checkout integration where verified subscription state controls the number of active monitors.

Use “I implemented” for work you personally did and “the project implements” for team work or code you adopted. Explain a decision you made and a trade-off you accepted.

## A five-minute demo

| Time | Show | Explain |
| --- | --- | --- |
| 0:00–0:45 | Open the landing page and Integrations. | Define the user and the problem. The presets are actual paths to monitor setup. |
| 0:45–1:30 | Connect a public GitHub repository or show one already configured. | The backend derives ownership from the session, validates the URL, checks quota, and schedules a collector. |
| 1:30–2:30 | Open the workspace and live catalog, then change the time range. | Private workspace metrics are separate from public catalog samples. History aggregates readings, while the latest sample view preserves individual poll evidence. |
| 2:30–3:45 | Show a controlled feed failing with a stale timestamp, then recovering. | HTTP success and data quality are separate signals. Repeated failures are grouped into an incident rather than listed as independent alerts. |
| 3:45–5:00 | Show Pricing and explain the Stripe sequence. | Checkout is hosted. The browser redirect is for UX, and verified provider state grants the plan. Use Stripe test mode if available. Without test credentials, present the architecture and the verified mock redirect. |

Prepare the controlled feed before the call and keep its incident timeline open as a fallback. [Controlled feed walkthrough](FEED_CHECK_DEMO.md) · [Payment architecture](PAYMENT_ARCHITECTURE.md)

## Questions to rehearse

| Interview question | Answer to practice |
| --- | --- |
| **Why does HTTP 200 not guarantee that an API is healthy?** | It tells me the request succeeded. AutoOpsAI also checks freshness and required fields to detect unusable data, such as an old timestamp or a schema change. |
| **How are accounts isolated?** | The server derives the owner from the authenticated session, scopes resource queries to that account, and checks ownership before returning resource metrics. The public catalog is explicitly shared. |
| **Can two simultaneous requests exceed an account quota?** | Resource creation and subscription reconciliation lock the same user row. Resource creation checks limits under that lock, and the scheduler also enforces the resulting active capacity. |
| **How do you protect a user-supplied URL?** | Only eligible public destinations are supported. Host and port checks, outbound proxy restrictions in public Compose, request time limits, and response size caps constrain probes. |
| **Why PostgreSQL instead of a dedicated time-series system?** | The project already needs transactional relational state. Indexed time-range queries and aggregation are sufficient at the current scale. I would benchmark query latency and ingestion before choosing partitioning or a dedicated store. |
| **Why cap each query at 30 days?** | It bounds the work per request independently of retention. The current API rejects over-limit requests before reading history. A future longer-range feature could use preaggregated rollups. |
| **What happens if the user closes Checkout or forges its return URL?** | A return URL cannot raise limits. Billing reads stored status, and a verified Stripe event prompts a server-side fetch of the current subscription. A compatible open session can be resumed. |
| **What if an event is delivered repeatedly or out of order?** | The handler verifies the event, fetches current Stripe state, and applies it under the owner lock. An outbox or event ledger would be useful at higher throughput. |
| **What if someone downgrades?** | The app keeps configurations and pauses excess active monitors. The resource service and collector scheduler use the same plan limits. |
| **What would break first at scale?** | Multiple app replicas need coordinated poll ownership. Long-term metrics storage adds query and maintenance pressure. I would start with leader election or leased jobs, monitor scheduler lag and database query latency, then add partitioning or rollups where measurements justify it. |

## Prepare one engineering story

- **Situation:** An API can stay reachable while serving stale or malformed data.
- **Task:** Distinguish transport failures from data-quality failures and make the results useful to an operator.
- **Action:** Show an example resource that checks both freshness and required fields. Describe how a poll becomes a metric and how a failed rule changes incident state.
- **Result:** Demonstrate healthy, failed, and recovered states. Point to tests and real sample data instead of citing unmeasured improvements.

## Be precise about production status

The monitoring and integration flows have run locally. The billing code has verified webhook handling, Checkout session reuse, and a mocked redirect. Hosted Checkout and the customer portal still need verification with a configured Stripe account. The landing page's regional checks and SLA figures are illustrative. Say what you would validate before offering paid plans: actual test-mode subscription, webhook retries, cancellation and downgrade, deployment secrets, and operational alerts.

[Project HLD](HLD.md) · [Project LLD](LLD.md) · [Stripe architecture](PAYMENT_ARCHITECTURE.md)
