# 4. Flyway owns the schema

**Decision:** Schema changes are SQL files in `src/main/resources/db/migration`. Hibernate runs with `ddl-auto=validate`.

**Why:** `ddl-auto=update` never drops or converts columns and leaves no record of changes. Migrations also allow check constraints, such as stock never going below zero.

**Cost:** Every entity change needs a migration. Databases created by the earlier `ddl-auto=update` version have no Flyway history, so the app refuses to start on them. They only held demo data and have to be recreated.
