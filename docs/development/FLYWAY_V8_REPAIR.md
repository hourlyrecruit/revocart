# Flyway repair after the V8 comment change

## When this is needed

This note applies to databases where migration `V8__storage_bucket_identity.sql` was already applied before the V8 comment-only change.

The V8 SQL file changed only a comment. The migration itself is not rerun. Flyway stores a checksum for each applied migration in `flyway_schema_history`. The comment change changes that checksum, so an already-applied database can fail Flyway validation on startup.

## What repair does

`Flyway repair` updates the stored checksum in `flyway_schema_history` for version 8. It does not run V8 again. It does not change application tables, rows, files, buckets, or objects.

## Safe development command

Run this from the project root after the operations database is reachable on host port `5433`:

```bash
export JAVA_HOME="/c/Program Files/Java/jdk-25.0.5.0.3"
export PATH="$JAVA_HOME/bin:$PATH"

(cd services/revocart-operations-service && mvn -q dependency:build-classpath -Dmdep.outputFile=target/flyway-cp.txt -DskipTests)

CP="$(cat services/revocart-operations-service/target/flyway-cp.txt)"
mkdir -p services/revocart-operations-service/target/flyway-repair
javac -cp "$CP" -d services/revocart-operations-service/target/flyway-repair scripts/FlywayRepairOperations.java

JDBC_URL="jdbc:postgresql://localhost:5433/revocart_operations" \
POSTGRES_USER=postgres \
POSTGRES_PASSWORD=postgres \
java -cp "$CP;services/revocart-operations-service/target/flyway-repair" FlywayRepairOperations
```

Expected result: `Flyway repair completed for jdbc:postgresql://localhost:5433/revocart_operations`.

## Verify

```sql
SELECT version, description, checksum, success
FROM flyway_schema_history
WHERE version = '8';
```

The row should have `success = true`. Then start `revocart-operations-service` normally.

## Rollback note

No database rollback is needed for the repair itself. The repair changes only Flyway metadata.

If you must undo the whole change, restore the database from a backup taken before the repair. Do not edit `flyway_schema_history` by hand unless you are restoring a known checksum value. Do not delete migration history rows.

If you change V8 again after repair, run repair again before starting the service.