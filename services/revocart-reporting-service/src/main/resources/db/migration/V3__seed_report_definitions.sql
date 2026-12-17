-- ============================================================================
-- revocart-reporting-service (revocart_reporting)
-- V3: seed the report catalog.
--
-- required_permission is the report-specific permission (seeded by identity, V3).
-- Exporting any report additionally needs REPORT_EXPORT (checked in the service layer).
-- ============================================================================

INSERT INTO report_definitions (id, report_code, title, required_permission, active) VALUES
                                                                                         ('30000000-0000-0000-0000-000000000001', 'SALES_SUMMARY',              'Sales summary (operational vs reconciled)', 'ANALYTICS_SALES_READ',     TRUE),
                                                                                         ('30000000-0000-0000-0000-000000000002', 'INVENTORY_SUMMARY',          'Inventory and refurbishment summary',       'ANALYTICS_INVENTORY_READ', TRUE),
                                                                                         ('30000000-0000-0000-0000-000000000003', 'REPAIR_SUMMARY',             'Repair turnaround and workload summary',    'ANALYTICS_REPAIR_READ',    TRUE),
                                                                                         ('30000000-0000-0000-0000-000000000004', 'SUPPORT_SUMMARY',            'Support backlog and SLA summary',           'ANALYTICS_SUPPORT_READ',   TRUE),
                                                                                         ('30000000-0000-0000-0000-000000000005', 'PARTNER_SETTLEMENT_SUMMARY', 'Partner payables vs recorded payouts',      'ANALYTICS_FINANCE_READ',   TRUE)
    ON CONFLICT (report_code) DO NOTHING;