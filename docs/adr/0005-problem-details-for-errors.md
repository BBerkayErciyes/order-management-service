# 5. Problem details for errors

**Decision:** All errors use Spring's `ProblemDetail` (RFC 7807, now updated by RFC 9457). Validation errors add an `errors` list with the field and message.

**Why:** Clients get one format, including for errors raised in the security filters, which are passed to the same handler. Spring supports it without extra code.

**Details:**

- Another customer's order returns 404, not 403, so the response doesn't reveal that it exists.
- Insufficient stock and forbidden status changes return 409: the request is valid but conflicts with the current state.
- Unexpected errors return a generic 500. The details go to the log only.
