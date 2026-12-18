-- Seed per-category return policies so returns use the correct policy instead of a default.
-- Category id is derived as UUID.nameUUIDFromBytes(categoryName) for deterministic resolution.
INSERT INTO return_policies (id, category_id, version, effective_from, effective_to, return_window_days,
    full_refund_allowed, partial_refund_allowed, restocking_fee_percent, policy_text, active, created_at)
VALUES
 ('10000000-0000-0000-0000-000000000001', 'd2d7ba3c-0ae3-3d4a-aca9-f86a5e657f43', 1, DATE '2020-01-01', NULL, 30, TRUE, TRUE, 0, 'Return policy for Smartphones.', TRUE, NOW()),
 ('10000000-0000-0000-0000-000000000002', '48b773c8-3746-3a99-84ae-56389cd0dc9d', 1, DATE '2020-01-01', NULL, 30, TRUE, TRUE, 0, 'Return policy for Laptops.', TRUE, NOW()),
 ('10000000-0000-0000-0000-000000000003', 'b22f0418-e8ac-315e-b66f-829d262d14a2', 1, DATE '2020-01-01', NULL, 30, TRUE, TRUE, 0, 'Return policy for Audio.', TRUE, NOW()),
 ('10000000-0000-0000-0000-000000000004', '928daca5-eed3-3262-88a5-6e1d73d8e793', 1, DATE '2020-01-01', NULL, 30, TRUE, TRUE, 0, 'Return policy for Smartwatches.', TRUE, NOW()),
 ('10000000-0000-0000-0000-000000000005', '6732e04d-c985-38f2-8626-af33431614c0', 1, DATE '2020-01-01', NULL, 30, TRUE, TRUE, 0, 'Return policy for Tablets.', TRUE, NOW())
ON CONFLICT DO NOTHING;