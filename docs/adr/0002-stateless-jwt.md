# 2. Stateless JWT

**Decision:** Login returns an HS256 token valid for 10 hours. The key comes from `JWT_SECRET` and has no default. The customer and role are loaded from the database on each request.

**Why:** No session store is needed. Loading the customer costs one query, but a role change or removed account takes effect at once.

**Alternatives:**

- Server-side sessions: easy to revoke, but need shared storage with more than one instance.
- RS256: useful when other services verify the tokens. Here the same app signs and verifies.

**Cost:** There is no logout or refresh token. A stolen token works until it expires, or until the key is changed, which logs everyone out.
