# PostgreSQL schema setup

## New database

Create an empty PostgreSQL 16 database. The backend applies Flyway from `classpath:db/migration`. V1 creates the current schema, V2 installs seller notification triggers, and V3 loads configuration seed data: business types, categories, brands, country, currency, GST platform defaults, public site settings, roles, permissions and role-permission grants.

Do not import operational tenant data such as businesses, stores, orders, invoices or general user accounts into a fresh development database.

Use the migration account and set FLYWAY_URL, FLYWAY_USER and FLYWAY_PASSWORD when running Maven Flyway goals. Automatic baselining stays disabled. The first backend startup applies the pending migrations.

Local Windows development can run the portable PostgreSQL binaries under `.local-private`. Keep that directory out of Git.

## Existing MySQL database

The previous MySQL 8 chain is archived in `db/migration-mysql/`. Keep a full MySQL dump before leaving that engine. Do not apply the archived MySQL scripts to PostgreSQL.

## Existing PostgreSQL database

Back up the target and test the release against a restored copy before deployment. Run normal Flyway migration against the existing history, followed by Hibernate schema validation and a backend health check. Keep applied migration scripts and filenames intact. For any mismatch, compare the version, SQL and schema with the release that applied it. Recover the original migration or roll forward with a new version.

Development, PostgreSQL integration tests and production use Flyway for schema changes and Hibernate for validation. Use a dedicated test schema for the thorough suite.
