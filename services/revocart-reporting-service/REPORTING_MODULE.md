# revocart-reporting-service: implementation notes (Module 10)

Everything here was ADDED; no existing file was changed (pom.xml, application.yml, SecurityConfig, GlobalExceptionHandler are untouched).

## Layers added
| Package | Contents |
|---|---|
| db/migration | V4 fact tables, V5 report_audit_log |
| config | ReportingProperties, ReportingInfrastructureConfig (Clock, ZoneId, @EnableScheduling) |
| event | EventEnvelope, EventTypes, PayloadReader, MalformedEventException; consumer/ (listener, DLQ error handler); producer/ (OutboxService, relay) |
| repository | ProjectionRepository (writes), AnalyticsRepository (reads), OutboxEventRepository, ReportAuditRepository |
| service | EventProjectionService, AnalyticsService, ReportDataService, ReportExportService, ReportJobStateService, ReportJobWorker, ReportScheduleRunner, ReportRetentionJob, CsvWriter |
| storage | ReportStorage, S3ReportStorage, SigV4Signer (JDK only, no AWS SDK) |
| controller / dto / exception | AnalyticsController, ReportExportController, DTO records, ReportingException(+Handler) |

## Endpoints (all under /api/v1/admin, ROLE_ADMIN)
| Method + path | Authority |
|---|---|
| GET /analytics/sales/summary?fromDate&toDate&currency | ANALYTICS_SALES_READ |
| GET /analytics/inventory/summary | ANALYTICS_INVENTORY_READ |
| GET /analytics/repairs/summary | ANALYTICS_REPAIR_READ |
| GET /analytics/support/summary | ANALYTICS_SUPPORT_READ |
| GET /analytics/partners/{partnerId}/settlement-summary | ANALYTICS_FINANCE_READ |
| GET /reports | REPORT_READ (catalog filtered by your permissions) |
| POST /reports/exports (header Idempotency-Key) -> 202 | REPORT_EXPORT + the report's own permission |
| GET /reports/exports/{jobId} | owner, or REPORT_READ; COMPLETED includes a presigned downloadUrl |
| GET /reports/exports?page&size | REPORT_READ |
| POST /reports/schedules, GET /reports/schedules, DELETE /reports/schedules/{id} | REPORT_EXPORT / REPORT_READ |

Dates default to the last 30 days, max range 366 days. Day buckets use zone Asia/Kolkata.

## Event payload contracts the projections expect
Upstream services are not built yet, so these are the contracts to agree with them. Unknown event types are ignored; missing required ids go to the DLQ.
- OrderPlaced: totalAmount, currency, items[{productId, conditionType NEW|USED|REFURBISHED, category, quantity, lineTotal}]
- OrderCancelled: currency, items[] (optional)
- PaymentCaptured / RefundCompleted: amount, currency
- PartnerPayoutRecorded: partnerId, amount, currency
- PurchaseOrderCreated: partnerId, totalAmount, currency, totalUnits or items[{quantity}]
- GoodsReceived: partnerId, receivedUnits or items[{quantity}]
- PartnerApproved: partnerId
- InventoryReceived: productId, quantity. StockAvailabilityChanged: productId, availableQuantity
- DeviceIntakeCompleted, QualityCheckPassed, QualityCheckRejected: counted per day
- RepairBooked / RepairStatusChanged / TechnicianAssigned: repairJobId, status (COMPLETED, CANCELLED are special), estimateDecision APPROVED|REJECTED, technicianId
- SupportTicketCreated: ticketId, category, priority, slaDueAt. SupportTicketEscalated / SupportTicketResolved: ticketId

Produced: ScheduledReportGenerated on revocart.reporting.export.v1 (jobId, scheduleId, reportCode, completedAt).

## Optional settings (all have defaults)
revocart.reporting.report-zone, default-currency, export-retention (7d), presigned-url-ttl (15m), storage-region (us-east-1),
revocart.reporting.kafka.consumer-enabled, worker.enabled, scheduler.enabled, retention.enabled, outbox.relay-enabled.
Local run without Kafka: set revocart.reporting.kafka.consumer-enabled=false and outbox.relay-enabled=false.
The MinIO bucket (revocart.storage.bucket) must exist before exports can complete.
