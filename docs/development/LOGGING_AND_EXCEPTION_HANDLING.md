# Logging and Exception Handling

## 1. Logging architecture
RevoCart uses Spring Boot, SLF4J and Logback. Application logs go to stdout/stderr. Docker forwards container logs to AWS CloudWatch in production.

```text
RevoCart Microservices -> Spring Boot/SLF4J/Logback -> stdout/stderr -> Docker awslogs -> AWS CloudWatch Logs -> CloudWatch Logs Insights
```

Grafana and Loki are not used.

## 2. Spring Boot logging implementation
- Shared Logback configuration: `infrastructure/revocart-common/src/main/resources/logback-spring.xml`
- Gateway Logback configuration: `infrastructure/revocart-gateway/src/main/resources/logback-spring.xml`
- Log levels are configurable with `LOG_LEVEL_ROOT` and `LOG_LEVEL_REVOCART`.
- Console pattern includes timestamp, level, service, thread, logger, correlation ID and message.
- Structured JSON can be enabled in production with `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`.

## 3. Log levels and conventions
- ERROR: unexpected exceptions, database, Redis, Kafka and external service failures.
- WARN: validation failures, unauthorized and forbidden requests, degraded optional calls.
- INFO: normal business events.
- DEBUG: development-only details. Do not log secrets or raw OTP values.

## 4. Exception handling
Every service has a `GlobalExceptionHandler` with `@RestControllerAdvice`. Unexpected exceptions are logged with stack traces and correlation IDs. Expected 4xx errors are logged at WARN or not at ERROR.

## 5. Correlation ID propagation
- Header: `X-Correlation-Id`
- MDC key: `correlationId`
- Gateway generates or validates the ID and forwards it.
- Services validate incoming IDs and clear MDC after request processing.
- Kafka consumers restore the ID from `EventEnvelope.correlationId()` and clear MDC in `finally`.

## 6. Docker logging configuration
- Local development uses the default Docker JSON log driver.
- Production uses the override file `docker/docker-compose.cloudwatch.yml`.
- Example command:
```bash
docker compose -f docker/docker-compose.apps.yml -f docker/docker-compose.cloudwatch.yml up -d
```

## 7. AWS CloudWatch integration
- Region: `AWS_REGION`
- Log groups: `AWS_LOG_GROUP_*`
- Log streams are named per service.
- Log groups are created automatically with `awslogs-create-group: true`.

## 8. IAM Instance Profile setup
Attach an IAM role to the EC2 instance. Do not store AWS access keys in Compose or source code.

Required permissions:
- `logs:CreateLogGroup`
- `logs:CreateLogStream`
- `logs:PutLogEvents`
- `logs:DescribeLogStreams`

## 9. Environment variables
See `.env.example` for all AWS log group variables. Keep `.env` out of Git.

## 10. CloudWatch retention configuration
The Docker awslogs driver does not set retention. Set it with AWS CLI:

```bash
aws logs put-retention-policy --log-group-name /revocart/identity-service --retention-in-days 30
```

Repeat for each log group.

## 11. CloudWatch Logs Insights examples
Find errors by correlation ID:
```text
fields @timestamp, @message
| filter correlationId = "req-12345"
| sort @timestamp desc
```

Find unhandled exceptions:
```text
fields @timestamp, service, @message
| filter level = "ERROR"
| sort @timestamp desc
```

## 12. Local development logging instructions
Run services normally. Logs appear in the container or terminal. No AWS credentials are required.

## 13. Production troubleshooting
- Check `docker compose logs <service>`.
- Verify the EC2 instance profile.
- Verify environment variables.
- Check CloudWatch log group and stream names.
- Verify IAM permissions.