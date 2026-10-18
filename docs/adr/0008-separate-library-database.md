# Separate library database

Books and reading sessions live in `library.db`, apart from `stats.db`. Stats can be rebuilt, so `stats.db` resets on a schema change. Reading progress cannot be rebuilt, and losing it would be the worst failure in the app.

## Consequences

`library.db` must never use a destructive migration. Any schema change needs a real migration. Stats code that reads reading minutes opens both databases.
