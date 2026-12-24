# Architecture

One Spring Boot application, one PostgreSQL database, and Redis for caching and login counters. There is no message broker and no second service: every operation fits in a single database transaction.

## Layers

| Package | Job |
| --- | --- |
| `controller` | HTTP mapping, input validation, status codes. No business rules. |
| `service` | Business rules and transaction boundaries. Maps entities to DTOs. |
| `repository` | Spring Data JPA queries, including the locking ones. |
| `entity`, `enums` | Tables and the order status rules. |
| `dto` | Request and response records. Entities never leave the service layer. |
| `exception` | Business exceptions and the handler that turns errors into problem details. |
| `config` | Security, JWT and request id filters, OpenAPI. |

## Security

- Login returns a signed JWT (HS256, 15 minutes) and a refresh token (7 days). The key comes from `JWT_SECRET`; the app does not start without it.
- The filter reads the token, loads the customer and sets the role. A bad or expired token counts as no token.
- A refresh token works once. Using an old one ends the login, and so does logout.
- Failed logins are limited per email and address, and per address.
- The customer for an order is always the logged-in one. The request has no customer id.
- Missing or bad credentials give 401, a missing role gives 403.
- Webhooks have no login. They need a valid signature.
- Someone else's order gives 404, so ids can't be probed.
- Demo accounts, demo products and Swagger UI exist only in the `dev` profile.

## Data model

- `customers`: unique email, BCrypt hash, role (`ROLE_USER` or `ROLE_ADMIN`).
- `login_sessions`: one row per login, with a hash of the current refresh token.
- `categories`: unique name. A product has at most one.
- `products`: price, stock (`CHECK >= 0`), `active` flag, category. Each sort option has an index. Deleting a product clears the flag, so old orders stay intact.
- `orders`: customer, date, status, total, optional idempotency key (unique per customer), payment reference, status and due time.
- `payment_events`: ids of processed webhooks.
- `order_status_changes`: old and new status, time, and who made the change.
- `order_items`: product, quantity, and the name and price at the time of the order.

Flyway owns the schema. Hibernate only validates it.

## Placing an order

In one transaction:

1. Merge duplicate products in the request.
2. If there is an `Idempotency-Key`, lock the customer row and look for an order with that key. If it has the same items, return it and stop.
3. Lock the product rows with `SELECT ... FOR UPDATE`, ordered by id.
4. For each product, check that it exists and has enough stock, and reduce the stock.
5. Insert the order with its items and a payment reference.

Any failure rolls back everything. Locking in id order keeps two orders for the same products from deadlocking.

## Order status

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

Anything else gives 409. `PAID` and `EXPIRED` can't be set by hand. Cancelling and expiring lock the order row first and then returns the stock, so stock can't be returned twice.

## Payments

The provider is a mock. It reports payments to `/api/webhooks/payments`:

1. Check the HMAC signature and its timestamp.
2. Lock the order that has the payment reference.
3. If the event id is already in `payment_events`, answer with success and stop.
4. Store the event, check the amount and mark the order `PAID`.

A job looks for unpaid orders every 30 seconds and expires each in its own transaction. Money for an order that has ended is marked `REFUND_DUE`; paying it back is manual.

## Redis

Single products are cached for 60 seconds and evicted after each commit that changes them. Orders always read PostgreSQL. Login attempts are counted in Redis, so all instances share the limit. If Redis fails, products come from PostgreSQL and logins are counted in memory.

## Errors

All errors are RFC 7807 problem details (`application/problem+json`): 400 for bad input, 401, 403, 404, 409 for conflicts such as insufficient stock, 422 for a reused idempotency key, 429 for too many logins, and 500 without internal details.

## Operations

`/livez` and `/readyz` are public and show only the status. Readiness includes the database. Health details and Prometheus metrics are on port 8081, which compose does not publish. Prometheus and Grafana are in the compose profile `monitoring`. Each request has an id in the `X-Request-Id` header and in its log lines.

## Tests

- Unit tests for the status rules, JWT handling and order logic.
- Integration tests over HTTP against PostgreSQL and Redis in Testcontainers, including concurrent orders, cancels, retries and token refreshes.
- GitHub Actions runs both with a minimum coverage, starts everything with docker compose, places and pays an order, checks that each dashboard panel has data, and scans the image for known vulnerabilities.
