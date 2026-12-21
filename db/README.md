# MySQL schema setup

## V36 employee permission migration

Before upgrading, record the results of this read-only check for grants requiring business review. Include suspended and inactive memberships when counting possible owners.

```sql
SELECT p.user_id, p.permission_id, COUNT(DISTINCT m.id) AS memberships
FROM user_allowed_permissions p
JOIN membership m ON m.user_id = p.user_id
GROUP BY p.user_id, p.permission_id
HAVING COUNT(DISTINCT m.id) > 1;
```

V36 copies grants only for users with one membership. It copies denials to every existing membership and archives the previous employee overrides in place. Users without memberships keep their account overrides. Retain the old rows for audit. Avoid running older backend versions alongside V36 because older versions do not recognize archived overrides.

After approval, assign each ambiguous grant only to its intended membership in `membership_allowed_permissions`. Use `membership_denied_permissions` for explicit denials. Both tables use the pair `(membership_id, permission_id)`. A denial takes precedence. Changing the business on a membership clears both sets. Reassess permissions in the destination business.

## New database

Create an empty MySQL 8 schema. Load the checked-in core schema once, using a MySQL batch client that stops on the first error.

```sh
mysql --host=127.0.0.1 --user=YOUR_DB_USER --password --database=YOUR_DB_NAME < db/bootstrap/mysql8-core-schema.sql
```

Use the migration account and set FLYWAY_URL, FLYWAY_USER and FLYWAY_PASSWORD for this schema. Explicitly record baseline version 1 with `./mvnw flyway:baseline`, then run `./mvnw flyway:migrate` and `./mvnw flyway:validate`. Windows uses `mvnw.cmd`. The first backend startup can apply the pending migrations after the explicit baseline. Automatic baselining stays disabled in regular environments. The existing integration workflow opts in only after importing the bootstrap into its disposable database.

## Existing database

Back up the target and test the release against a restored copy before deployment. Run normal Flyway migration against the existing history, followed by Hibernate schema validation and a backend health check. Never import the bootstrap into an existing schema. For an untracked legacy database, compare schema and data with the intended baseline before explicitly recording a version. In particular, check legacy employee rows and duplicate user/business pairs before crossing V15 and V16. Resolve legacy data discrepancies on the restored copy first.

Keep applied migration scripts and filenames intact. For any mismatch, compare the version, SQL and schema with the release that applied it. Recover the original migration or roll forward with a new version. If a MySQL migration fails halfway through, inspect the changes already committed, then restore the backup or follow an explicit reviewed recovery plan. Schema history repair by itself does not undo DDL.

V26 retains its original checksum (1390778790). V29 adds nullable invoice CGST and SGST/UTGST rate columns that are absent. If a database reports V26 checksum 768943116, inspect the schema and history for the edited variant before any recovery. V30 widens invoice rate precision without reducing the legacy integer range, aligns booking notes and customer text widths, and adds missing customer workspace indexes. Legacy tables and extra columns are retained for separate review.

V31 adds account session versions and retains its original checksum (-1710797987). V32 binds existing refresh tokens to the matching user ID. Apply both migrations before serving traffic with the updated backend. Access tokens issued before session versioning require renewal. A valid matching refresh token can renew an eligible account without a new sign-in.

Development, MySQL integration tests and production use Flyway for schema changes and Hibernate for validation. Use a dedicated test schema for the thorough suite. The files in `db/dump/` are historical references.
