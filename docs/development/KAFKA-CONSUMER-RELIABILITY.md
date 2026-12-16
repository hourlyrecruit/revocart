# Kafka Consumer Reliability - Identity Service

## DLT recovery behavior

- Failed records are retried using exponential backoff.
- Non-retryable failures include invalid JSON, missing `eventId`, unsupported event type, and missing or malformed `userId`.
- After retries are exhausted, the failed record is published to `revocart.identity.staff-offboarded.DLT`.
- `resetStateOnRecoveryFailure` is set to `false`. If DLT publication fails, retry state is retained. The next redelivery attempts DLT publication again instead of starting a new retry cycle.
- The original Kafka record is not acknowledged when DLT publication fails.
- DLT publication failures are logged with topic, partition, offset, and exception details.

## Retry configuration

- `revocart.identity.kafka.retry.max-attempts`: maximum retries after the initial attempt.
- `revocart.identity.kafka.retry.initial-interval-ms`: initial retry delay.
- `revocart.identity.kafka.retry.multiplier`: exponential multiplier.
- `revocart.identity.kafka.retry.max-interval-ms`: maximum retry delay.
- `revocart.identity.kafka.retry.jitter-ms`: absolute jitter in milliseconds added to retry delays.

## DLT topic provisioning

- The DLT topic is `revocart.identity.staff-offboarded.DLT`.
- In environments where Kafka topic auto-creation is disabled, create this topic before deployment.
- The topic should have the same partition count strategy as the source topic or at least one partition.

## Payload validation

- `StaffOffboarded` events require `payload.userId`.
- Missing or malformed `userId` values are permanent failures.
- Invalid messages are routed to the DLT and do not create a `ProcessedEvent` marker.
">