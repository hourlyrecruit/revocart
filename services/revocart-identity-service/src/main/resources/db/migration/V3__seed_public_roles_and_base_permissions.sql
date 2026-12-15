-- ============================================================================
-- Module 01: Seed Public Roles & Baseline Module Permissions
-- ============================================================================

INSERT INTO roles (id, code, description) VALUES
    ('10000000-0000-0000-0000-000000000001', 'ADMIN', 'RevoCart platform administrator'),
    ('10000000-0000-0000-0000-000000000002', 'BUYER', 'Customer purchasing NEW or REFURBISHED products and booking repairs'),
    ('10000000-0000-0000-0000-000000000003', 'PARTNER', 'Approved B2B inventory supplier to RevoCart');

INSERT INTO permissions (id, code, module_scope, description) VALUES
    ('20000000-0000-0000-0000-000000000001', 'IDENTITY_STAFF_CREATE', 'M01', 'Provision internal staff user accounts'),
    ('20000000-0000-0000-0000-000000000002', 'IDENTITY_PERM_MANAGE', 'M01', 'Manage user roles and fine-grained permissions'),
    ('20000000-0000-0000-0000-000000000003', 'IDENTITY_USER_STATUS', 'M01', 'Activate, suspend, or deactivate accounts'),
    ('20000000-0000-0000-0000-000000000004', 'PARTNER_APPROVE', 'M02', 'Review KYC and approve/suspend partners'),
    ('20000000-0000-0000-0000-000000000005', 'PROCUREMENT_CREATE', 'M02', 'Create procurement purchase orders'),
    ('20000000-0000-0000-0000-000000000006', 'WAREHOUSE_RECEIVE', 'M02', 'Record warehouse goods receipts'),
    ('20000000-0000-0000-0000-000000000007', 'CATALOG_WRITE', 'M03', 'Create and update catalog products'),
    ('20000000-0000-0000-0000-000000000008', 'CATALOG_PUBLISH', 'M03', 'Publish approved catalog products'),
    ('20000000-0000-0000-0000-000000000009', 'SEARCH_ADMIN', 'M03', 'Trigger search index rebuilds'),
    ('20000000-0000-0000-0000-000000000010', 'INVENTORY_ADJUST', 'M04', 'Adjust stock levels and damage write-offs'),
    ('20000000-0000-0000-0000-000000000011', 'INVENTORY_TRANSFER', 'M04', 'Transfer stock across locations'),
    ('20000000-0000-0000-0000-000000000012', 'REFURB_INTAKE', 'M04', 'Record USED device intake'),
    ('20000000-0000-0000-0000-000000000013', 'REFURB_TECH', 'M04', 'Perform refurbishment diagnostics and tasks'),
    ('20000000-0000-0000-0000-000000000014', 'QUALITY_APPROVE', 'M04', 'Approve or reject refurbished quality checks'),
    ('20000000-0000-0000-0000-000000000015', 'PRICING_WRITE', 'M05', 'Manage retail pricing rules'),
    ('20000000-0000-0000-0000-000000000016', 'PROMO_WRITE', 'M05', 'Manage promotions and coupons'),
    ('20000000-0000-0000-0000-000000000017', 'ORDER_READ', 'M06', 'Read buyer orders'),
    ('20000000-0000-0000-0000-000000000018', 'ORDER_CANCEL', 'M06', 'Cancel orders administratively'),
    ('20000000-0000-0000-0000-000000000019', 'RETURN_APPROVE', 'M06', 'Approve buyer returns and exchanges'),
    ('20000000-0000-0000-0000-000000000020', 'PAYMENT_READ', 'M07', 'Read payment transactions'),
    ('20000000-0000-0000-0000-000000000021', 'PAYMENT_REFUND', 'M07', 'Initiate refunds'),
    ('20000000-0000-0000-0000-000000000022', 'PAYMENT_RECONCILE', 'M07', 'Reconcile uncertain gateway payments'),
    ('20000000-0000-0000-0000-000000000023', 'PAYOUT_EXECUTE', 'M07', 'Record and execute partner payouts'),
    ('20000000-0000-0000-0000-000000000024', 'STORE_MANAGE', 'M08', 'Manage RevoCart store profiles'),
    ('20000000-0000-0000-0000-000000000025', 'WORKFORCE_MANAGE', 'M08', 'Manage internal workforce profiles'),
    ('20000000-0000-0000-0000-000000000026', 'WORKFORCE_SCHEDULE', 'M08', 'Manage workforce shifts and schedules'),
    ('20000000-0000-0000-0000-000000000027', 'REPAIR_ASSIGN', 'M08', 'Assign technicians to repair jobs'),
    ('20000000-0000-0000-0000-000000000028', 'REPAIR_DIAGNOSE', 'M08', 'Submit repair diagnosis and estimates'),
    ('20000000-0000-0000-0000-000000000029', 'REPAIR_QC', 'M08', 'Verify repair quality checks'),
    ('20000000-0000-0000-0000-000000000030', 'SUPPORT_READ', 'M09', 'View assigned support tickets'),
    ('20000000-0000-0000-0000-000000000031', 'SUPPORT_ESCALATE', 'M09', 'Escalate support tickets'),
    ('20000000-0000-0000-0000-000000000032', 'ANALYTICS_SALES_READ', 'M10', 'Read sales analytics'),
    ('20000000-0000-0000-0000-000000000033', 'ANALYTICS_INVENTORY_READ', 'M10', 'Read inventory analytics'),
    ('20000000-0000-0000-0000-000000000034', 'ANALYTICS_REPAIR_READ', 'M10', 'Read repair operational analytics'),
    ('20000000-0000-0000-0000-000000000035', 'ANALYTICS_SUPPORT_READ', 'M10', 'Read customer support analytics'),
    ('20000000-0000-0000-0000-000000000036', 'ANALYTICS_FINANCE_READ', 'M10', 'Read partner settlement and financial reports'),
    ('20000000-0000-0000-0000-000000000037', 'REPORT_EXPORT', 'M10', 'Request asynchronous report exports'),
    ('20000000-0000-0000-0000-000000000038', 'REPORT_READ', 'M10', 'Download generated report exports');
