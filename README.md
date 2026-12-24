# Order Management Service

A REST API for a small shop: customers register and log in, browse products, and place or cancel orders. Admins manage products and set order statuses. Authentication uses JWTs, with two roles, `USER` and `ADMIN`.

## Stack

- Java 17
- Spring Boot 4.0 (Web MVC, Data JPA, Security, Validation)
- PostgreSQL 17, Flyway
- jjwt, springdoc-openapi, Lombok
- JUnit, Mockito, Testcontainers
- Docker, GitHub Actions

## Run with Docker

```bash
git clone https://github.com/BBerkayErciyes/order-management-service.git
cd order-management-service
cp .env.example .env
```

Fill in `POSTGRES_PASSWORD` and `JWT_SECRET` in `.env`. The secret is Base64 and at least 32 bytes; `openssl rand -base64 32` prints one. Then:

```bash
docker compose up --build
```

The API is at `http://localhost:8080` and Swagger UI at `http://localhost:8080/swagger-ui.html`. `docker compose down -v` stops everything and deletes the database.

## Run without Docker

You need JDK 17 or newer and a PostgreSQL server with an empty database called `ecommerce_db`.

```bash
export SPRING_DATASOURCE_USERNAME=your_user
export SPRING_DATASOURCE_PASSWORD=your_password
export JWT_SECRET=$(openssl rand -base64 32)
export SPRING_PROFILES_ACTIVE=dev
./mvnw spring-boot:run
```

In PowerShell, set them with `$env:NAME = "value"` and run `.\mvnw.cmd spring-boot:run`. Tokens stop working when `JWT_SECRET` changes, so keep the same value between restarts.

The default URL is `jdbc:postgresql://localhost:5432/ecommerce_db`; override it with `SPRING_DATASOURCE_URL`. Flyway creates the tables. A database made by an older version of this project has to be dropped and recreated first.

## Tests

```bash
./mvnw test                                   # everything, needs Docker
./mvnw test -DexcludedGroups=integration      # unit tests only
```

The integration tests start PostgreSQL in Testcontainers. They include concurrent orders and cancels.

## Endpoints

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | Public | Create a user account. Body: `firstName`, `lastName`, `email`, `password`, `phone` (optional) |
| POST | `/api/auth/login` | Public | Body: `email`, `password`. Returns `accessToken` |
| GET | `/api/products` | Logged in | List products |
| GET | `/api/products/{id}` | Logged in | Get one product |
| GET | `/api/products/search?name=` | Logged in | Search by name, case-insensitive |
| POST | `/api/products` | Admin | Create a product. Body: `name`, `price`, `stockQuantity` |
| PUT | `/api/products/{id}` | Admin | Update a product. Leave out `stockQuantity` to keep the stock |
| DELETE | `/api/products/{id}` | Admin | Take a product off sale. Old orders keep it |
| GET | `/api/customers/me` | Logged in | Get your profile |
| PUT | `/api/customers/me` | Logged in | Update `firstName`, `lastName` or `phone` |
| POST | `/api/orders` | Logged in | Place an order |
| GET | `/api/orders` | Logged in | List your orders |
| GET | `/api/orders/{id}` | Logged in | Get one of your orders |
| PUT | `/api/orders/{id}/cancel` | Logged in | Cancel your order before it ships. Returns the stock |
| PATCH | `/api/orders/{id}/status?status=` | Admin | Move an order to its next status |
| GET | `/api/orders/admin/all` | Admin | List all orders |

Send the token as `Authorization: Bearer <token>`. It expires after 10 hours.

Lists take `page` (from 0) and `size` (default 20, max 100).

An order can hold several products:

```json
{"items": [{"productId": 1, "quantity": 1}, {"productId": 2, "quantity": 3}]}
```

If any product is missing or short on stock, nothing is ordered. An order goes `NEW`, `APPROVED`, `SHIPPED`, `DELIVERED`, and can be `CANCELLED` until it ships.

Errors are RFC 7807 problem details:

```json
{"title": "Insufficient stock", "status": 409, "detail": "Product 2 has 1 in stock, 3 requested.", "instance": "/api/orders"}
```

## Demo accounts

Only created in the `dev` profile, when the customers table is empty. The profile also adds two sample products.

| Role | Email | Password |
| --- | --- | --- |
| User | `customer@test.com` | `123456` |
| Admin | `admin@test.com` | `admin123` |

Without the `dev` profile there is no admin. Register an account and promote it in the database:

```sql
UPDATE customers SET role = 'ROLE_ADMIN' WHERE email = 'you@example.com';
```

## Design notes

[docs/architecture.md](docs/architecture.md) describes how it fits together. The trade-offs are in [docs/adr](docs/adr).

## License

MIT, see [LICENSE](LICENSE).
