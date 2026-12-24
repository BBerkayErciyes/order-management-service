# Order Management Service

A REST API for a small shop that keeps stock, orders and payments consistent when many requests arrive at once. Customers order products and pay, and admins manage the catalog and ship. It is built with Spring Boot and PostgreSQL, with Redis for caching and Prometheus and Grafana for metrics.

![API calls and their answers: the same order is sent twice and created once, then paid through a signed webhook. At the end the status history is shown.](docs/demo.gif)

> Payments are a mock. No money moves, and no real provider is connected.

[![CI](https://github.com/BBerkayErciyes/order-management-service/actions/workflows/ci.yml/badge.svg)](https://github.com/BBerkayErciyes/order-management-service/actions/workflows/ci.yml)

## How it works

```mermaid
flowchart LR
    client[Client] -->|HTTP + JWT| app[Spring Boot application]
    app --> db[(PostgreSQL)]
    app -->|product cache, login counters| redis[(Redis)]
    provider[Mock payment provider] -->|signed webhook| app
    prometheus[Prometheus] -->|metrics| app
    grafana[Grafana] --> prometheus
```

```mermaid
sequenceDiagram
    participant C as Client
    participant A as Application
    participant D as PostgreSQL
    participant P as Mock provider

    C->>A: POST /api/orders (Idempotency-Key)
    A->>D: lock products, reduce stock, insert order
    A-->>C: 201, order is NEW, with a payment reference
    alt paid in time
        P->>A: signed webhook
        A->>D: lock order, store event id, mark PAID
    else not paid within 30 minutes
        A->>D: expiry job: lock order, mark EXPIRED, return stock
    end
```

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

## What it guarantees

Each of these has a test, most of them with parallel requests against a real PostgreSQL.

- **Stock is never oversold.** Orders lock the product rows, always in the same order, so they don't deadlock either.
- **An order is all or nothing.** If one product is missing or short, nothing is saved.
- **Retries are safe.** The same `Idempotency-Key` returns the first order instead of creating a second one.
- **A payment event counts once,** even if the provider sends it many times at the same moment. Webhooks with a wrong or old signature are refused.
- **An order is either paid or expired.** If both happen at once, one wins, and money that arrives too late is marked for refund.
- **Cancelled and expired orders return their stock exactly once.**
- **Every status change is recorded** with the time and who made it.
- **Orders keep working without Redis.** Products are then read from PostgreSQL, and each instance counts logins on its own.

[docs/architecture.md](docs/architecture.md) explains how, and [docs/adr](docs/adr) has the decisions and their trade-offs.

## Quick start

You only need Docker with Compose.

```bash
git clone https://github.com/BBerkayErciyes/order-management-service.git
cd order-management-service
cp .env.example .env    # then fill in the empty values, the comments say how
docker compose up -d --build --wait
```

Open http://localhost:8080/swagger-ui.html, log in with a demo account through `POST /api/auth/login`, and paste the `accessToken` into **Authorize**.

| Role | Email | Password |
| --- | --- | --- |
| User | `customer@test.com` | `123456` |
| Admin | `admin@test.com` | `admin123` |

To see an order being paid, place one and call `POST /api/dev/payments/{reference}` with its `payment.reference`.

The demo accounts, demo products, Swagger UI and the test payments only exist in the `dev` profile, which `.env.example` turns on. Without it, register an account and make it an admin in the database:

```bash
docker compose exec db psql -U orders -d ecommerce_db -c "UPDATE customers SET role = 'ROLE_ADMIN' WHERE email = 'you@example.com'"
```

`docker compose down` stops everything and keeps the data, `down -v` deletes it too. All ports are bound to localhost.

### Metrics

```bash
docker compose --profile monitoring up -d --build --wait
```

Grafana is at http://localhost:3000 (user `admin`, password from `.env`) with the dashboard "Order Management Service". Prometheus is at http://localhost:9090.

## Development

To run the app outside Docker you need JDK 17 or newer and a PostgreSQL server with an empty database called `ecommerce_db`. Redis on `localhost:6379` is optional.

```bash
export SPRING_DATASOURCE_USERNAME=your_user
export SPRING_DATASOURCE_PASSWORD=your_password
export JWT_SECRET=$(openssl rand -base64 32)
export PAYMENT_WEBHOOK_SECRET=$(openssl rand -hex 32)
export SPRING_PROFILES_ACTIVE=dev
./mvnw spring-boot:run
```

In PowerShell, set them with `$env:NAME = "value"` and run `.\mvnw.cmd spring-boot:run`. `SPRING_DATASOURCE_URL` and `SPRING_DATA_REDIS_HOST` point to other hosts. Flyway creates the tables. A database made before Flyway was added has to be recreated.

### Tests

```bash
./mvnw verify                                 # everything, needs Docker
./mvnw test -DexcludedGroups=integration      # unit tests only
```

The integration tests start PostgreSQL and Redis in Testcontainers. `verify` writes a coverage report to `target/site/jacoco/index.html` and fails below 85% of lines or 75% of branches.

CI also starts the whole stack, places and pays an order, checks that each dashboard panel has data, and scans the image for known vulnerabilities.

### Load test

[docs/load-test.md](docs/load-test.md) has the k6 results, the setup and how to repeat them. On one laptop with 50 users, over three runs, reading single products reached 2,181 to 3,971 requests per second, and orders spread over 100 products 459 to 994. When everyone orders the same product, orders run one at a time and drop to 175 to 236 per second. The product cache made no clear difference in this setup.

## API

Send the access token as `Authorization: Bearer <token>`. It is valid for 15 minutes. "User" means any logged-in account.

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | Public | `firstName`, `lastName`, `email`, `password`, `phone` (optional) |
| POST | `/api/auth/login` | Public | `email`, `password`. Returns `accessToken` and `refreshToken` |
| POST | `/api/auth/refresh` | Public | `refreshToken`. Returns new tokens; the old one stops working |
| POST | `/api/auth/logout` | Public | `refreshToken`. Ends that login |
| GET, PUT | `/api/customers/me` | User | Read or change your profile |
| GET | `/api/products` | User | List products, see below |
| GET | `/api/products/search?name=` | User | Search by name |
| GET | `/api/products/{id}` | User | One product |
| POST | `/api/products` | Admin | `name`, `price`, `stockQuantity`, `categoryId` (optional) |
| PUT | `/api/products/{id}` | Admin | Same body. Without `stockQuantity` the stock stays; without `categoryId` the category is removed |
| DELETE | `/api/products/{id}` | Admin | Take a product off sale. Old orders keep it |
| GET | `/api/categories` | User | List categories |
| POST | `/api/categories` | Admin | `name` |
| PUT, DELETE | `/api/categories/{id}` | Admin | Rename, or delete one without products on sale |
| POST | `/api/orders` | User | Place an order, see below |
| GET | `/api/orders`, `/api/orders/{id}` | User | Your orders |
| GET | `/api/orders/{id}/history` | User | Status changes. Admins can read any order |
| PUT | `/api/orders/{id}/cancel` | User | Cancel your order before it ships |
| GET | `/api/orders/admin/all` | Admin | All orders |
| PATCH | `/api/orders/{id}/status?status=` | Admin | `APPROVED`, `SHIPPED`, `DELIVERED` or `CANCELLED` |
| POST | `/api/webhooks/payments` | Signature | Called by the payment provider |
| POST | `/api/dev/payments/{reference}` | User, `dev` only | Pay at the mock provider. `succeeded=false` lets it fail |
| GET | `/livez`, `/readyz` | Public | Whether the app runs, and whether it can take requests |

**Lists** take `page` (from 0) and `size` (default 20, max 100). Products can be filtered with `categoryId`, `name`, `minPrice`, `maxPrice` and `inStock`, and sorted with `sort`: `OLDEST`, `NEWEST`, `NAME`, `PRICE_ASC` or `PRICE_DESC`.

**Orders** can hold several products:

```json
{"items": [{"productId": 1, "quantity": 1}, {"productId": 2, "quantity": 3}]}
```

Send an `Idempotency-Key` header with a new value per order to retry safely. The same key with different items gives 422.

**Errors** are RFC 7807 problem details:

```json
{"title": "Insufficient stock", "status": 409, "detail": "Product 2 has 1 in stock, 3 requested.", "instance": "/api/orders"}
```

Five failed logins for one email from the same address give 429 for up to 15 minutes. Every response has an `X-Request-Id`, which is also on the log lines of that request.

## Known limitations

- The payment provider is part of this application. Refunds are only marked as due, nothing pays them back.
- After logout, an access token still works until it expires, 15 minutes at most.
- Two refreshes with the same token at once end the login, so a client has to refresh one at a time.
- Orders for one very popular product wait for each other. See the load test.
- A cached product can be out of date for up to 60 seconds. Orders don't use the cache.
- Behind a reverse proxy all clients share one address for the login limit, until `server.forward-headers-strategy` is set. Docker Desktop has the same effect.
- There is no email verification, no password reset and no way to create an admin through the API.
- There is no TLS, and there are no alert rules or backups. It has only run on one machine, with one instance.

## Documentation

- [docs/architecture.md](docs/architecture.md): layers, data model, flows
- [docs/design.md](docs/design.md): the plan behind payments, catalog, caching and monitoring
- [docs/load-test.md](docs/load-test.md): measured results
- [docs/adr](docs/adr): decisions and their trade-offs

## License

MIT, see [LICENSE](LICENSE).
