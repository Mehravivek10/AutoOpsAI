# AutoOpsAI product strategy

## First customer and problem

Start with small B2B SaaS and commerce teams that depend on inventory, pricing, eligibility, or fulfillment APIs. The on-call engineer needs to answer four questions when a partner feed breaks: Is it stale or malformed? Which workflow depends on it? How urgent is it? Has it recovered?

The product hypothesis is that a team will adopt a standalone tool if it can monitor one critical dependency in minutes and get those answers in one incident view, alongside its existing telemetry stack. A successful HTTP response can still carry invalid data, which makes this use case a good fit for AutoOpsAI's existing freshness checks, typed JSON field checks, and incident history.

## Competitor evidence and product decisions

This is a review of documented capabilities. Setup effort and willingness to pay need customer validation. Adjacent data observability products also cover freshness and schema changes at the warehouse table. AutoOpsAI's proposed entry point is the external API response consumed by an operational workflow. [Monte Carlo table monitors](https://docs.getmontecarlo.com/docs/pipeline-observability)

| Area | Documented alternatives | AutoOpsAI decision |
| --- | --- | --- |
| Business impact | Dynatrace Business Flow correlates business events into workflows and reports process KPIs. Datadog identifies user-facing critical operations and produces metrics for them. [Dynatrace Business Flow](https://docs.dynatrace.com/latest/observe/business-flow), [Datadog Critical Operations](https://docs.datadoghq.com/real_user_monitoring/track_critical_operations/) | Start with a workflow and an explicit exposure estimate attached to a third-party feed incident. Add aggregate successful and failed operation counts from one customer system when pilots need measured impact. |
| Root cause | Dynatrace documents dependency and topology-aware root-cause analysis. Datadog links synthetic runs to instrumented backend traces. [Dynatrace root cause](https://docs.dynatrace.com/docs/dynatrace-intelligence/root-cause-analysis-classic/concepts), [Datadog Synthetics APM](https://docs.datadoghq.com/tracing/other_telemetry/synthetics/) | Capture observations and deployment markers separately. Show related changes as candidates and explain what supports each. Label causes unconfirmed when evidence is incomplete. |
| Telemetry governance | OpenTelemetry Collector tail sampling supports decisions based on the contents of traces. [OpenTelemetry tail sampling](https://opentelemetry.io/blog/2022/tail-sampling/) | Use an existing collector when customers ask for it. Measure retained bytes and dropped events, enforce a hard cap, and reserve capacity for incident evidence. Higher sampling can capture future spans within the configured budget. |
| External dependencies | Checkly asserts types and values in API responses and checks response headers. [Checkly assertions](https://www.checklyhq.com/docs/detect/assertions/) | Ship workflow-specific presets plus one evidence view for payload quality, exposed workflow, and real recovery checks. Prioritize HTTP 429 and quota headers only when a pilot needs them and the vendor documents them. |
| Remediation | Datadog workflows support monitor triggers, actions, and branching. [Datadog Workflow Automation](https://docs.datadoghq.com/actions/workflows/) | After pilots validate incidents, start with one approved reversible action for a customer-owned system. Capture actor, scope, preconditions, before/after verification, and audit trail. Mark recovery only when a follow-up check passes. |
| Cross-layer debugging | Datadog links browser/mobile RUM and backend traces with tracing instrumentation. [Datadog RUM and traces](https://docs.datadoghq.com/tracing/other_telemetry/rum/) | Correlate a single customer-owned workflow with trace IDs through OpenTelemetry when needed. Report third-party internals as outside the probe's visibility. |

## Built in this iteration

On an existing API monitor, open **Feed checks → Configure impact** and enter the business workflow, typical operations per minute, and optionally a currency and value per operation. The workspace shows the estimate next to the failed checks while the last observed state is an open incident and monitoring is active. Recovery removes the open estimate and remains visible in the incident timeline.

For example, set **Checkout inventory** to **120 operations/min** and **USD 35/operation**. When a controlled inventory response is stale, the view shows up to **120 operations/min** potentially exposed and **$4,200/min** in estimated exposure. The multiplication assumes every operation depends on the feed. It does not measure failures, dollars lost, or outage duration, and the view does not sum estimates across monitors.

The UI saves the assumptions on the existing authenticated, owner-scoped resource update endpoint. PostgreSQL stores them as optional JSONB on that resource. Flyway V16 adds the column. An empty business-impact object clears the settings, while omission preserves them during an unrelated edit. Polling and incident creation continue through the existing check pipeline. The workspace computes the live estimate from configured assumptions and the observed incident state.

Use the [controlled feed demo](FEED_CHECK_DEMO.md) to reproduce freshness failure, field failure, and recovery. The sample checkout figures are synthetic assumptions.

## Build order and pilot criteria

1. **Silent failure to incident.** Run the controlled demo with five teams in the target segment. Ask each team to configure a real dependency and time the first passing check. Target fewer than 10 minutes from signup. Ask for the last incident they missed while the vendor returned HTTP 200. Seek three teams willing to run the monitor for two weeks.
2. **Measured business outcomes and notification.** Add one tenant-scoped, idempotent connector for aggregate workflow counts collected from the customer system, plus one delivery channel with a durable queue and deduplication. Keep observed counts, expected baselines, and estimates distinct. Measure detection-to-notification time and ask on-call engineers to label whether each incident warranted action.
3. **Evidence for diagnosis.** Add GitHub deployment markers, a dependency map limited to the workflows involved, and trace links for customer-owned services. Compare median time to assign the right owner against the team's previous process. Retain the raw check evidence behind each incident summary.
4. **Controlled response and data costs.** After teams rely on incident detection, pilot a single reversible action and verify its result through subsequent probes. Add collector controls when retained telemetry volume is a demonstrated pain point. Keep retention, probe frequency, and plan limits visible and predictable.
