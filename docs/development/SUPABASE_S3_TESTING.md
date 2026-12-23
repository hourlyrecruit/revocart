# Optional Supabase S3 integration test

The Supabase S3 integration test is skipped unless these environment variables are set:

- `SUPABASE_S3_ENDPOINT` (for example `https://<project-ref>.storage.supabase.co/storage/v1/s3`)
- `SUPABASE_S3_REGION`
- `SUPABASE_S3_ACCESS_KEY`
- `SUPABASE_S3_SECRET_KEY`
- `SUPABASE_S3_PUBLIC_BUCKET`
- `SUPABASE_S3_PRIVATE_BUCKET`
- `SUPABASE_S3_PATH_STYLE_ACCESS` (optional, default `true`)
- `SUPABASE_S3_CREATE_BUCKET_IF_MISSING` is intentionally not used; create both buckets in Supabase first and make the public bucket publicly readable.

Run it with:

```bash
export JAVA_HOME="/c/Program Files/Java/jdk-25.0.5.0.3"
export PATH="$JAVA_HOME/bin:$PATH"

SUPABASE_S3_ENDPOINT="https://<project-ref>.storage.supabase.co/storage/v1/s3" \
SUPABASE_S3_REGION="<region>" \
SUPABASE_S3_ACCESS_KEY="<access-key>" \
SUPABASE_S3_SECRET_KEY="<secret-key>" \
SUPABASE_S3_PUBLIC_BUCKET="revocart-public" \
SUPABASE_S3_PRIVATE_BUCKET="revocart-private" \
mvn -pl services/revocart-operations-service test -Dtest=S3StorageServiceSupabaseTest
```

Supabase S3 support is not claimed as tested until this test passes with real credentials.