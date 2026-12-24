# 12. Mock payments with signed webhooks

**Decision:** Each order gets a payment reference and has 30 minutes to be paid. The provider reports payments with a webhook:

- It is signed with HMAC-SHA256 over a timestamp and the raw body. Signatures older than five minutes are refused.
- The provider's event id is a primary key in `payment_events`, stored in the same transaction as the status change. A repeated event is answered with success and changes nothing.
- The amount has to match the order.

A job runs every 30 seconds and expires unpaid orders, one transaction each. The payment fields are columns of the order.

**Why:** Providers send webhooks more than once and in any order, and anyone can call a public URL. Webhook, expiry and cancel all lock the same order row, so the first one wins and the others see the result.

**Late payments:** If money arrives for an order that has ended, the payment becomes `REFUND_DUE` and a warning is logged. Cancelling a paid order does the same. The goods may already be sold to someone else, so the order is not reopened.

**Alternatives:**

- A payments table: needed for several attempts or partial payments, but adds a second row to lock.
- Checking for expiry when an order is read: no job, but unpaid orders would hold stock until someone looks at them.
- A delayed message per order: exact timing, but needs a broker.

**Cost:**

- The provider is a mock inside this application. No real payment has ever been processed, and refunds are only flagged.
- Orders can expire up to 30 seconds late, plus the time to work through a backlog of 200 orders per run.
- Repeating an order request with the same `Idempotency-Key` after it expired returns the expired order. A new attempt needs a new key.
