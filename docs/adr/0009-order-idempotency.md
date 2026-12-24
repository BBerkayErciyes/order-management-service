# 9. Idempotency key on orders

**Decision:** `POST /api/orders` accepts an optional `Idempotency-Key` header. The key is stored on the order, unique per customer. With a key, the customer row is locked first, then an existing order with that key is looked up:

- Same items: the existing order is returned with 201, and nothing else happens.
- Different items: 422.

**Why:** A client that lost the response can retry without ordering twice. The key and the order are written in one transaction, so a failed order leaves no key behind and can be retried. Comparing with the stored order items avoids storing a request hash.

**Alternatives:**

- A separate table with the stored response: works for any endpoint and repeats the exact response, but needs cleanup and a state for requests in progress.
- Relying only on the unique constraint: the second request fails after doing the work, and the order has to be read again in a new transaction. The constraint is still there as a safety net.

**Cost:**

- Orders with a key from the same customer run one at a time.
- A repeat returns the order as it is now, so its status may have changed.
- Keys never expire. They cost one column on the order.
- The header is optional, so clients that leave it out are not protected.
