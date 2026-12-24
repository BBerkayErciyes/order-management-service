# 1. Row locks for stock

**Decision:** Lock product rows with `SELECT ... FOR UPDATE`, ordered by id, before checking and changing stock.

**Why:** Two orders that read the same stock value could otherwise both succeed. With the lock, the second waits and sees the new value. The fixed order prevents deadlocks when orders share several products.

**Alternatives:**

- Optimistic locking with `@Version`: no waiting, but a popular product causes many failed commits and needs retry code.
- A single `UPDATE ... SET stock = stock - ? WHERE stock >= ?`: holds the lock for less time, but moves the rule into SQL and makes it harder to say which product was short.

**Cost:** Orders for the same product run one at a time. That is fine at this size. A product update can leave out `stockQuantity` to keep the current stock. If it is sent, it is an absolute number and replaces whatever orders did after the admin loaded the page.
