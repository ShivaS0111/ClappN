-- Preserve cancelled redemption history while excluding it from active usage limits.
ALTER TABLE promotion_redemption ADD COLUMN reversed_at TIMESTAMP NULL;
CREATE INDEX idx_pr_active_order ON promotion_redemption (order_id, reversed_at);
CREATE INDEX idx_pr_active_user ON promotion_redemption (promotion_id, user_id, reversed_at);

UPDATE promotion_redemption r
JOIN orders o ON o.id = r.order_id
SET r.reversed_at = CURRENT_TIMESTAMP
WHERE UPPER(o.status) = 'CANCELLED' AND r.reversed_at IS NULL;

INSERT INTO promotion_usage_stats (promotion_id, redemption_count, total_discount_given)
SELECT p.id, 0, 0 FROM promotion p
LEFT JOIN promotion_usage_stats s ON s.promotion_id = p.id
WHERE s.promotion_id IS NULL;

UPDATE promotion_usage_stats s
LEFT JOIN (
    SELECT promotion_id, COUNT(*) AS active_count, SUM(discount_amount) AS active_discount
    FROM promotion_redemption
    WHERE reversed_at IS NULL
    GROUP BY promotion_id
) r ON r.promotion_id = s.promotion_id
SET s.redemption_count = COALESCE(r.active_count, 0),
    s.total_discount_given = COALESCE(r.active_discount, 0);
