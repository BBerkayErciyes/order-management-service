# 8. Health checks, API docs and request ids

> Actuator moved to its own port in [0014](0014-metrics.md). The API port now has `/livez` and `/readyz`.

**Decision:**

- Only the actuator health endpoint is exposed. It is public and returns just the status. Readiness includes the database, liveness does not.
- Swagger UI and `/v3/api-docs` are on only in the `dev` profile. Elsewhere they return 404.
- Every request gets an id from `X-Request-Id`, or a new UUID. It is returned in the response and added to each log line.

**Why:** A database outage should stop traffic to the app, not restart it, so only readiness checks the database. The API docs help during development and give away the whole API in production. A request id finds the log lines for one failed call without a tracing system.

**Alternatives:**

- Swagger UI behind an admin login: a browser can't send the bearer token when opening the page.
- Micrometer Tracing: useful across several services. There is only one here.

**Cost:** Ids from callers are accepted if they are short and plain, so two requests can share one. Successful requests write no log line of their own.
