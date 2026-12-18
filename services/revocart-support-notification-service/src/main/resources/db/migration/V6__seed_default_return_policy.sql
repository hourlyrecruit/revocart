-- Seed a default return policy so returns can be requested without a category id.
INSERT INTO return_policies (id, category_id, version, effective_from, effective_to, return_window_days,
    full_refund_allowed, partial_refund_allowed, restocking_fee_percent, policy_text, active, created_at)
VALUES ('00000000-0000-0000-0000-000000000010',
        '00000000-0000-0000-0000-000000000001',
        1, DATE '2020-01-01', NULL, 30, TRUE, TRUE, 0,
        'Default return policy seeded for items without a resolved category.', TRUE, NOW())
ON CONFLICT DO NOTHING;