# Architecture

One Spring Boot application and one PostgreSQL database. There is no message broker and no second service: every operation fits in a single database transaction.

## Layers

| Package | Job |
| --- | --- |
| `controller` | HTTP mapping, input validation, status codes. No business rules. |
| `service` | Business rules and transaction boundaries. Maps entities to DTOs. |
| `repository` | Spring Data JPA queries, including the locking ones. |
| `entity`, `enums` | Tables and the order status rules. |
| `dto` | Request and response records. Entities never leave the service layer. |
| `exception` | Business exceptions and the handler that turns errors into problem details. |
| `config` | Security, JWT filter, OpenAPI. |

## Security

- Login returns a signed JWT (HS256). The key comes from `JWT_SECRET`; the app does not start without it.
- The filter reads the token, loads the customer and sets the role. A bad or expired token counts as no token.
- The customer for an order is always the logged-in one. The request has no customer id.
- Missing or bad credentials give 401, a missing role gives 403.
- Someone else's order gives 404, so ids can't be probed.
- Demo accounts and products exist only in the `dev` profile.

## Data model

- `customers`: unique email, BCrypt hash, role (`USER` or `ADMIN`).
- `products`: price, stock (`CHECK >= 0`), `active` flag. Deleting a product clears the flag, so old orders stay intact.
- `orders`: customer, date, status, total.
- `order_items`: product, quantity, and the name and price at the time of the order.

Flyway owns the schema. Hibernate only validates it.

## Placing an order

In one transaction:

1. Merge duplicate products in the request.
2. Lock the product rows with `SELECT ... FOR UPDATE`, ordered by id.
3. Check that every product exists and has enough stock.
4. Reduce stock and insert the order with its items.

Any failure rolls back everything. Locking in id order keeps two orders for the same products from deadlocking.

## Order status

```
NEW ------> APPROVED ------> SHIPPED ------> DELIVERED
 |              |
 +--------------+-------> CANCELLED
```

`DELIVERED` and `CANCELLED` are final. Anything else gives 409. Cancelling, by the customer or an admin, locks the order row first and then returns the stock, so a double cancel can't return it twice.

## Errors

All errors are RFC 7807 problem details (`application/problem+json`): 400 for bad input, 401, 403, 404, 409 for conflicts such as insufficient stock, and 500 without internal details.

## Tests

- Unit tests for the status rules, JWT handling and order logic.
- Integration tests over HTTP against PostgreSQL in Testcontainers, including concurrent orders and cancels.
- GitHub Actions runs both, then builds the image and starts it with docker compose.

## Order of work

1. Flyway schema and Testcontainers setup
2. Security
3. Problem details, validation and DTOs
4. Orders: locking, multiple items, status rules, stock restore
5. Pagination and OpenAPI
6. Docker and CI
7. README and decision records in `docs/adr/`
