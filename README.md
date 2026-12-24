# Order Management Service

A REST API for a small shop: customers register and log in, browse products, and place or cancel orders. Admins manage products and set order statuses. Authentication uses JWTs, with two roles, `USER` and `ADMIN`.

## Stack

- Java 17
- Spring Boot 4.0.0 (Web MVC, Data JPA, Security, Validation)
- PostgreSQL
- jjwt 0.11.5
- Lombok
- Maven (wrapper included)

## How to run

You need JDK 17 or newer and a running PostgreSQL server.

Clone the repo:

```bash
git clone https://github.com/BBerkayErciyes/order-management-service.git
cd order-management-service
```

Create the database:

```sql
CREATE DATABASE ecommerce_db;
```

Set your database credentials. `src/main/resources/application.properties` only has placeholders, so either edit it or set environment variables, which override it:

```bash
export SPRING_DATASOURCE_USERNAME=your_user
export SPRING_DATASOURCE_PASSWORD=your_password
```

In PowerShell:

```powershell
$env:SPRING_DATASOURCE_USERNAME = "your_user"
$env:SPRING_DATASOURCE_PASSWORD = "your_password"
```

The default URL is `jdbc:postgresql://localhost:5432/ecommerce_db`. Set `SPRING_DATASOURCE_URL` if yours is different.

Start the app:

```bash
sh mvnw spring-boot:run        # Linux/macOS
.\mvnw.cmd spring-boot:run     # Windows
```

It listens on `http://localhost:8080`. Hibernate creates the tables on startup.

To run the tests, use `sh mvnw test` or `.\mvnw.cmd test`. The only test loads the application context, so it needs the same database and credentials.

## Endpoints

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | Public | Create a `USER` account. Body: `firstName`, `lastName`, `email`, `password`, `phone` |
| POST | `/api/auth/login` | Public | Body: `email`, `password`. Returns the token as plain text |
| GET | `/api/products` | Logged in | List products |
| GET | `/api/products/{id}` | Logged in | Get one product |
| GET | `/api/products/search?name=` | Logged in | Search by name, case-insensitive |
| POST | `/api/products` | Admin | Create a product. Body: `name`, `price`, `stockQuantity` |
| PUT | `/api/products/{id}` | Admin | Update a product. Same body as create |
| DELETE | `/api/products/{id}` | Admin | Delete a product |
| GET | `/api/customers/me` | Logged in | Get your profile |
| PUT | `/api/customers/me` | Logged in | Update `firstName`, `lastName` or `phone` |
| POST | `/api/orders` | Logged in | Place an order and reduce stock. Body: `customerId`, `productId`, `quantity` |
| GET | `/api/orders` | Logged in | List your orders |
| GET | `/api/orders/{id}` | Logged in | Get one of your orders |
| PUT | `/api/orders/{id}/cancel` | Logged in | Cancel your order, unless it is shipped or delivered |
| PATCH | `/api/orders/{id}/status?status=` | Admin | Set the status: `NEW`, `APPROVED`, `SHIPPED`, `DELIVERED` or `CANCELLED` |
| GET | `/api/orders/admin/all` | Admin | List all orders |

Send the token in the `Authorization: Bearer <token>` header. Tokens expire after 10 hours.

## Demo accounts

These are created on startup if the customers table is empty. Two sample products are added if the products table is empty.

| Role | Email | Password |
| --- | --- | --- |
| User | `customer@test.com` | `123456` |
| Admin | `admin@test.com` | `admin123` |

## License

MIT, see [LICENSE](LICENSE).
