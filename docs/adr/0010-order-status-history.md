# 10. Status history written by the order entity

**Decision:** Each status change adds a row to `order_status_changes` with the old and new status, the time, and who did it. `Order.changeStatus` writes it, and it is the only way to change a status.

**Why:** The history is in the same transaction as the change, so they can't disagree. New code that changes a status can't forget it.

**Alternatives:**

- Database trigger: catches manual SQL too, but doesn't know which user is acting.
- Hibernate Envers: records every column of every version, which is more than the question "who moved this order, and when" needs.

**Cost:** Changes made directly in the database are not recorded. For orders from before this change, only the creation is known.
