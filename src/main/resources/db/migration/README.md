# Flyway migrations

See the [PostgreSQL setup guide](../../../../../db/README.md) for provisioning and release checks. Keep applied migrations immutable and add the next sequential version for every change.

V1 creates the current PostgreSQL schema. V2 installs seller inbox and web-push triggers. V3 loads configuration seed data needed to bootstrap a fresh application. Historical MySQL migrations through V77 are archived in `db/migration-mysql/`.
