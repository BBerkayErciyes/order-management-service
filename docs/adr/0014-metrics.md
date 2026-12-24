# 14. Metrics on a separate port

**Decision:** Actuator listens on port 8081, apart from the API on 8080. It exposes only health and Prometheus metrics. Outside Docker it binds to localhost; compose does not publish it, and Prometheus reaches it inside the compose network. The API port has only `/livez` and `/readyz`.

Counters cover order status changes, webhooks by result, logins by result and refunds that are due. They are increased after the commit. Prometheus and Grafana run in the optional compose profile `monitoring`, and the dashboard is a file in the repository.

**Why:** Metrics show traffic and internals, so they should not be reachable by API users. A separate port does that without giving Prometheus an account. Counting after the commit keeps rolled back orders out of the numbers.

**Alternatives:**

- Metrics on the API port behind a login: Prometheus would need a token that expires after 15 minutes, or a second kind of login.
- Tracing with OpenTelemetry: helps to follow calls between services, and there is only one.

**Cost:**

- One more port to know about. Anyone who can reach it can read the metrics.
- Counters start again at zero with each restart. Prometheus handles that in its `rate` and `increase` functions.
- There are no alert rules.
