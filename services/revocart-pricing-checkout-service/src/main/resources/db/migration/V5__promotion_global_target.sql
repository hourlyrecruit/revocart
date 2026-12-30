-- Allow global promotions (no specific product/category target).
ALTER TABLE promotion_rules DROP CONSTRAINT IF EXISTS chk_promotion_target;
