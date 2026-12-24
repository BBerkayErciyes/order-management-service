# Design of the payment, catalog and operations phases

Written before the code. All phases are done. It extends [architecture.md](architecture.md), which describes the running system and is updated with each phase. Decisions are recorded in [adr/](adr).

It stays one application with one PostgreSQL database. Redis is added as a helper: losing it makes the app slower, not wrong.

## Data flow

```mermaid
flowchart LR
    client[Client] --> api[Spring Boot application]
    api --> db[(PostgreSQL)]
    api -->|product cache, login counters| redis[(Redis)]
    simulator[Mock payment provider] -->|signed webhook| api
    job[Expiry job] -->|expire unpaid orders| db
    prometheus[Prometheus] -->|scrape| api
    grafana[Grafana] --> prometheus
```

An order is `NEW` until it is paid:

```mermaid
stateDiagram-v2
    [*] --> NEW
    NEW --> PAID: payment webhook
    NEW --> EXPIRED: not paid in time
    NEW --> CANCELLED
    PAID --> APPROVED
    PAID --> CANCELLED
    APPROVED --> SHIPPED
    APPROVED --> CANCELLED
    SHIPPED --> DELIVERED
```

`EXPIRED` and `CANCELLED` return the stock.

## Schema changes

| Phase | Change |
| --- | --- |
| 1 | `order_status_changes`: order, from, to, who (customer, admin, system or payment provider), customer id, time |
| 2 | `categories`; `products.category_id`; partial indexes for active products by price, name and category; trigram index for name search |
| 3 | `orders`: payment reference (unique), payment status, payment due time; `payment_events`: provider event id as primary key |

Phases 4 to 8 don't touch the schema.

## Phases

### 1. Status history

The `Order` entity writes a history row in the same method that changes the status, so no code path can skip it. Customers see what kind of actor made a change. Admins also see which account.

### 2. Categories, filters and sorting

`GET /api/products` takes optional filters: category, name, price range and in stock. Sorting is a fixed list of options, so every one of them has an index. A product has at most one category.

### 3. Payments

The provider is a mock and no money moves. Each order gets a payment reference and a due time. The provider reports the result with a webhook:

1. Check the HMAC signature over the timestamp and the raw body. Reject timestamps older than five minutes.
2. Lock the order.
3. If the event id is already stored, answer 204 and stop.
4. Store the event and mark the order `PAID`, in one transaction.

A job looks for unpaid orders past their due time and expires each in its own transaction. It takes the same row lock as the webhook, so an order is either paid or expired, never both. A payment that arrives too late is marked as due for refund.

In the `dev` profile an extra endpoint plays the provider and sends a signed webhook over HTTP.

### 4. Redis

- Single products are cached for a minute and evicted after each commit that changes them. Orders never read the cache.
- Login counters move to Redis, so all instances share them.
- If Redis is down, products come from PostgreSQL and login counting falls back to memory.

### 5. Metrics

Actuator moves to its own port, which compose does not publish. Prometheus scrapes it inside the compose network. Counters cover orders by status, webhooks by result, and logins by result. The Grafana dashboard is a file in the repository.

### 6. Load test

A k6 script runs against the compose stack. The report has only measured numbers, with the machine and the settings.

### 7. Coverage and dependencies

JaCoCo report in CI with a minimum, Dependabot for updates, and a Trivy scan of the built image that fails on fixable high or critical findings.

### 8. README

Intro, demo GIF, diagrams, guarantees, quick start, API and limitations.

## Main trade-offs

| Choice | Gain | Price |
| --- | --- | --- |
| Payment fields on the order row | One lock covers order and payment | One payment per order |
| Polling job for expiry | No scheduler service or broker | Orders expire up to one interval late |
| Cache single products only | Simple, exact eviction | Lists always hit the database |
| Redis is optional at runtime | An outage doesn't stop orders | During an outage login limits are per instance |
| Separate actuator port | Metrics are never public | One more port to know about |

Out of scope: real payments, refunds, partial payments, message brokers, more services, a frontend.
