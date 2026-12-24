# Flyway migrations

See the [MySQL setup guide](../../../../../db/README.md) for provisioning and release checks. Keep applied migrations immutable and add the next sequential version for every change. The backend test suite verifies the historical checksums through V30. Extend that checkpoint when publishing later migrations.

V1 is a historical marker. The bootstrap supplies its original schema. V15 migrates legacy employees to memberships and profiles, and V16 removes the legacy employee table. V26 records GST snapshots, V27 stores GST defaults, V28 records invoice item identity, and V29 adds split GST rates. V30 aligns GST rate precision and customer/booking columns using forward changes. V37 adds product and service business-type join tables and a product brand join table, then backfills them from the existing foreign keys. V39 adds the append-only `audit_event` table for authentication, authorization denials and mutating API actions.
