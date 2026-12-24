# Order Management Service

[![CI](https://github.com/BBerkayErciyes/order-management-service/actions/workflows/ci.yml/badge.svg)](https://github.com/BBerkayErciyes/order-management-service/actions/workflows/ci.yml)

A REST API for a small shop: customers register and log in, browse products, and place or cancel orders. Admins manage products and set order statuses. Authentication uses JWTs, with two roles, `USER` and `ADMIN`.

## Stack

- Java 17
- Spring Boot 4.0 (Web MVC, Data JPA, Security, Validation)
- PostgreSQL 17, Flyway, Redis 8
- jjwt, springdoc-openapi, Lombok
- JUnit, Mockito, Testcontainers
- Prometheus, Grafana
- Docker, GitHub Actions

## How it works

```mermaid
flowchart LR
    client[Client] -->|HTTP + JWT| filters[Request id and JWT filters]
    subgraph app[Spring Boot application]
        filters --> controllers[Controllers]
        controllers --> services[Services]
        services --> repositories[Repositories]
        errors[Exception handler]
    end
    repositories --> db[(PostgreSQL)]
    services -->|product cache, login counters| redis[(Redis)]
    filters -.->|error| errors
    controllers -.->|error| errors
    errors -.->|problem details| client
```

Placing an order is one database transaction:

```mermaid
sequenceDiagram
    participant C as Client
    participant A as OrderService
    participant D as PostgreSQL
    C->>A: POST /api/orders (Idempotency-Key)
    A->>D: BEGIN
    opt key sent
        A->>D: lock customer, look up key
    end
    alt key already used for the same items
        A-->>C: 201 with the existing order
    else product missing or short on stock
        A->>D: lock products in id order
        A->>D: ROLLBACK
        A-->>C: 404 or 409
    else enough stock
        A->>D: lock products in id order
        A->>D: insert order and items, reduce stock
        A->>D: COMMIT
        A-->>C: 201 with the new order
    end
```

An order moves through these statuses:

```mermaid
stateDiagram-v2
    [*] --> NEW
    NEW --> PAID: payment webhook
    NEW --> EXPIRED: not paid in 30 minutes, stock returned
    PAID --> APPROVED
    PAID --> CANCELLED: stock returned
    APPROVED --> SHIPPED
    SHIPPED --> DELIVERED
    NEW --> CANCELLED: stock returned
    APPROVED --> CANCELLED: stock returned
    DELIVERED --> [*]
    CANCELLED --> [*]
    EXPIRED --> [*]
```

More detail is in [docs/architecture.md](docs/architecture.md). The trade-offs are in [docs/adr](docs/adr).

## Run with Docker

```bash
git clone https://github.com/BBerkayErciyes/order-management-service.git
cd order-management-service
cp .env.example .env
```

Fill in the empty values in `.env`. The comments there say how to generate the secrets. Then:

```bash
docker compose up --build
```

The API is at `http://localhost:8080` and Swagger UI at `http://localhost:8080/swagger-ui.html`. Swagger UI is only on in the `dev` profile, which `.env.example` sets. The port is only open on your own machine, not to the network. `docker compose down -v` stops everything and deletes the database.

### Metrics

```bash
docker compose --profile monitoring up --build
```

This also starts Prometheus at `http://localhost:9090` and Grafana at `http://localhost:3000`. Log in as `admin` with `GRAFANA_PASSWORD` from `.env` and open the dashboard "Order Management Service".

## Run without Docker

You need JDK 17 or newer and a PostgreSQL server with an empty database called `ecommerce_db`. Redis on `localhost:6379` is optional; without it the app logs warnings, skips the cache and counts logins in memory. Set `SPRING_DATA_REDIS_HOST` for another host.

```bash
export SPRING_DATASOURCE_USERNAME=your_user
export SPRING_DATASOURCE_PASSWORD=your_password
export JWT_SECRET=$(openssl rand -base64 32)
export PAYMENT_WEBHOOK_SECRET=$(openssl rand -hex 32)
export SPRING_PROFILES_ACTIVE=dev
./mvnw spring-boot:run
```

In PowerShell, set them with `$env:NAME = "value"` and run `.\mvnw.cmd spring-boot:run`. Tokens stop working when `JWT_SECRET` changes, so keep the same value between restarts.

The default URL is `jdbc:postgresql://localhost:5432/ecommerce_db`; override it with `SPRING_DATASOURCE_URL`. Flyway creates the tables. A database made by an older version of this project has to be dropped and recreated first.

## Tests

```bash
./mvnw verify                                 # everything, needs Docker
./mvnw test -DexcludedGroups=integration      # unit tests only
```

The integration tests start PostgreSQL and Redis in Testcontainers. They include concurrent orders, cancels, payments, retries and token refreshes. `verify` also writes a coverage report to `target/site/jacoco/index.html` and fails below 85% of lines.

## Endpoints

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | Public | Create a user account. Body: `firstName`, `lastName`, `email`, `password`, `phone` (optional) |
| POST | `/api/auth/login` | Public | Body: `email`, `password`. Returns `accessToken` and `refreshToken` |
| POST | `/api/auth/refresh` | Public | Body: `refreshToken`. Returns new tokens |
| POST | `/api/auth/logout` | Public | Body: `refreshToken`. Ends that login |
| GET | `/api/products` | Logged in | List products. Filters: `categoryId`, `name`, `minPrice`, `maxPrice`, `inStock`. `sort`: `OLDEST`, `NEWEST`, `NAME`, `PRICE_ASC`, `PRICE_DESC` |
| GET | `/api/products/{id}` | Logged in | Get one product |
| GET | `/api/products/search?name=` | Logged in | Search by name, case-insensitive |
| POST | `/api/products` | Admin | Create a product. Body: `name`, `price`, `stockQuantity`, `categoryId` (optional) |
| PUT | `/api/products/{id}` | Admin | Update a product. Leave out `stockQuantity` to keep the stock; leaving out `categoryId` removes the category |
| DELETE | `/api/products/{id}` | Admin | Take a product off sale. Old orders keep it |
| GET | `/api/categories` | Logged in | List categories |
| POST | `/api/categories` | Admin | Create a category. Body: `name` |
| PUT | `/api/categories/{id}` | Admin | Rename a category |
| DELETE | `/api/categories/{id}` | Admin | Delete a category without products on sale |
| GET | `/api/customers/me` | Logged in | Get your profile |
| PUT | `/api/customers/me` | Logged in | Update `firstName`, `lastName` or `phone` |
| POST | `/api/orders` | Logged in | Place an order |
| GET | `/api/orders` | Logged in | List your orders |
| GET | `/api/orders/{id}` | Logged in | Get one of your orders |
| GET | `/api/orders/{id}/history` | Logged in | Who changed the status and when. Admins can read any order |
| PUT | `/api/orders/{id}/cancel` | Logged in | Cancel your order before it ships. Returns the stock |
| PATCH | `/api/orders/{id}/status?status=` | Admin | Move an order to its next status |
| GET | `/api/orders/admin/all` | Admin | List all orders |
| POST | `/api/webhooks/payments` | Signature | Called by the payment provider |
| POST | `/api/dev/payments/{reference}` | Logged in, `dev` only | Pay an order at the mock provider. `succeeded=false` lets it fail |
| GET | `/livez`, `/readyz` | Public | Whether the app runs, and whether it can take requests |

Send the access token as `Authorization: Bearer <token>`. It expires after 15 minutes; use the refresh token to get a new one. Each refresh token works once, and using an old one ends the login. After 7 days you have to log in again.

After 5 failed logins for one email from the same address, login returns 429 for up to 15 minutes.

Lists take `page` (from 0) and `size` (default 20, max 100).

An order can hold several products:

```json
{"items": [{"productId": 1, "quantity": 1}, {"productId": 2, "quantity": 3}]}
```

If any product is missing or short on stock, nothing is ordered.

To retry safely, send an `Idempotency-Key` header with a unique value per order. Repeating the request returns the first order instead of creating another. The same key with different items gives 422.

A new order has to be paid within 30 minutes, or it expires and the stock is returned. Payments are a mock, no money moves. In the `dev` profile, call `/api/dev/payments/{reference}` with the `payment.reference` of the order. The mock provider then sends a signed webhook, and the order becomes `PAID`.

Errors are RFC 7807 problem details:

```json
{"title": "Insufficient stock", "status": 409, "detail": "Product 2 has 1 in stock, 3 requested.", "instance": "/api/orders"}
```

Every response has an `X-Request-Id` header, and the same id is on the log lines for that request. You can send your own.

## Demo accounts

Only created in the `dev` profile, when the customers table is empty. The profile also adds two categories and two products.

| Role | Email | Password |
| --- | --- | --- |
| User | `customer@test.com` | `123456` |
| Admin | `admin@test.com` | `admin123` |

Without the `dev` profile there is no admin. Register an account and promote it in the database:

```sql
UPDATE customers SET role = 'ROLE_ADMIN' WHERE email = 'you@example.com';
```

## License

MIT, see [LICENSE](LICENSE).
