# 6. Refresh tokens with one row per login

**Decision:** Login also returns a refresh token, `sessionId.secret`, valid for 7 days. Each login is one row in `login_sessions` with a SHA-256 hash of the current secret. Refreshing locks the row and replaces the hash. Logout deletes the row.

**Why:** Access tokens can stay short, and logins can be ended. If an old refresh token shows up, someone has a copy, so the session is deleted and both sides have to log in again. One row per login makes that a single delete and keeps the table small.

**Alternatives:**

- A row for every token ever issued: keeps history, but needs a family id, revoking many rows and regular cleanup.
- A refresh token as JWT: still needs the database to allow logout, so it gains nothing.
- Checking the session on every request: logout would work at once, for one more query per request.

**Cost:**

- After logout, an access token still works for up to 15 minutes.
- A client that sends the same refresh token twice at once, such as two browser tabs, is logged out. Clients have to refresh one at a time.
- The 7 days start at login and are not extended, so users log in at least once a week.
- Expired rows are removed at the customer's next login, not by a scheduled job.
