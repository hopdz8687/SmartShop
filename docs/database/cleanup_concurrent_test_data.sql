-- ============================================================================
-- Cleanup Script for Polluted Integration Test Data in smartshop_dev
-- Source: CheckoutVoucherIntegrationTest (before test DB isolation)
--
-- STEP 1: Run the SELECT queries below FIRST to verify exact rows to be deleted.
-- STEP 2: Review the output, then run the DELETE block inside a transaction.
-- ============================================================================

-- 1. VERIFY AFFECTED RECORDS
SELECT 'categories' AS table_name, COUNT(*) AS row_count
FROM categories WHERE name = 'Concurrent Cat'
UNION ALL
SELECT 'stores', COUNT(*)
FROM stores WHERE store_name LIKE 'Concurrent Store %'
UNION ALL
SELECT 'products', COUNT(*)
FROM products WHERE name LIKE 'Concurrent Item%'
UNION ALL
SELECT 'product_variants', COUNT(*)
FROM product_variants pv
JOIN products p ON p.id = pv.product_id
WHERE p.name LIKE 'Concurrent Item%'
UNION ALL
SELECT 'cart_items', COUNT(*)
FROM cart_items ci
JOIN product_variants pv ON pv.id = ci.variant_id
JOIN products p ON p.id = pv.product_id
WHERE p.name LIKE 'Concurrent Item%'
UNION ALL
SELECT 'order_items', COUNT(*)
FROM order_items oi
JOIN product_variants pv ON pv.id = oi.variant_id
JOIN products p ON p.id = pv.product_id
WHERE p.name LIKE 'Concurrent Item%'
UNION ALL
SELECT 'seller_orders', COUNT(*)
FROM seller_orders so
JOIN stores s ON s.id = so.store_id
WHERE s.store_name LIKE 'Concurrent Store %'
UNION ALL
SELECT 'orders', COUNT(DISTINCT so.order_id)
FROM seller_orders so
JOIN stores s ON s.id = so.store_id
WHERE s.store_name LIKE 'Concurrent Store %'
UNION ALL
SELECT 'payments', COUNT(*)
FROM payments pay
JOIN seller_orders so ON so.id = pay.seller_order_id
JOIN stores s ON s.id = so.store_id
WHERE s.store_name LIKE 'Concurrent Store %'
UNION ALL
SELECT 'voucher_usages', COUNT(*)
FROM voucher_usages vu
WHERE vu.order_id IN (
  SELECT so.order_id
  FROM seller_orders so
  JOIN stores s ON s.id = so.store_id
  WHERE s.store_name LIKE 'Concurrent Store %'
)
UNION ALL
SELECT 'vouchers', COUNT(*)
FROM vouchers
WHERE code LIKE 'RACE1\_%' OR code LIKE 'USER1\_%';

-- 2. CONDITIONAL CLEANUP (Execute only after verifying Step 1)
-- START TRANSACTION;
--
-- CREATE TEMPORARY TABLE tmp_test_store_ids AS
--   SELECT id, user_id FROM stores WHERE store_name LIKE 'Concurrent Store %';
--
-- CREATE TEMPORARY TABLE tmp_test_order_ids AS
--   SELECT DISTINCT so.order_id AS id, o.user_id
--   FROM seller_orders so
--   JOIN orders o ON o.id = so.order_id
--   WHERE so.store_id IN (SELECT id FROM tmp_test_store_ids);
--
-- CREATE TEMPORARY TABLE tmp_test_voucher_ids AS
--   SELECT id, created_by_user_id FROM vouchers
--   WHERE code LIKE 'RACE1\_%' OR code LIKE 'USER1\_%';
--
-- CREATE TEMPORARY TABLE tmp_test_user_ids AS
--   SELECT DISTINCT u.id
--   FROM users u
--   WHERE u.email LIKE '%@test.com'
--     AND (
--       u.id IN (SELECT user_id FROM tmp_test_store_ids)
--       OR u.id IN (SELECT user_id FROM tmp_test_order_ids)
--       OR u.id IN (SELECT created_by_user_id FROM tmp_test_voucher_ids)
--     );
--
-- DELETE FROM voucher_usages
-- WHERE order_id IN (SELECT id FROM tmp_test_order_ids)
--    OR voucher_id IN (SELECT id FROM tmp_test_voucher_ids);
--
-- DELETE FROM payments
-- WHERE seller_order_id IN (
--   SELECT id FROM seller_orders WHERE store_id IN (SELECT id FROM tmp_test_store_ids)
-- );
--
-- DELETE FROM order_items
-- WHERE seller_order_id IN (
--   SELECT id FROM seller_orders WHERE store_id IN (SELECT id FROM tmp_test_store_ids)
-- );
--
-- DELETE FROM seller_orders
-- WHERE store_id IN (SELECT id FROM tmp_test_store_ids);
--
-- DELETE FROM orders
-- WHERE id IN (SELECT id FROM tmp_test_order_ids);
--
-- DELETE FROM cart_items
-- WHERE variant_id IN (
--   SELECT pv.id FROM product_variants pv
--   JOIN products p ON p.id = pv.product_id
--   WHERE p.store_id IN (SELECT id FROM tmp_test_store_ids)
-- );
--
-- DELETE FROM carts
-- WHERE user_id IN (SELECT id FROM tmp_test_user_ids);
--
-- DELETE FROM vouchers
-- WHERE id IN (SELECT id FROM tmp_test_voucher_ids);
--
-- DELETE FROM product_variants
-- WHERE product_id IN (
--   SELECT id FROM products WHERE store_id IN (SELECT id FROM tmp_test_store_ids)
-- );
--
-- DELETE FROM products
-- WHERE store_id IN (SELECT id FROM tmp_test_store_ids);
--
-- DELETE FROM categories
-- WHERE name = 'Concurrent Cat'
--   AND id NOT IN (SELECT DISTINCT category_id FROM products);
--
-- DELETE FROM messages
-- WHERE conversation_id IN (
--   SELECT id FROM conversations WHERE store_id IN (SELECT id FROM tmp_test_store_ids)
-- );
--
-- DELETE FROM conversations
-- WHERE store_id IN (SELECT id FROM tmp_test_store_ids);
--
-- DELETE FROM stores
-- WHERE id IN (SELECT id FROM tmp_test_store_ids);
--
-- DELETE FROM user_roles
-- WHERE user_id IN (SELECT id FROM tmp_test_user_ids);
--
-- DELETE FROM users
-- WHERE id IN (SELECT id FROM tmp_test_user_ids);
--
-- DROP TEMPORARY TABLE IF EXISTS tmp_test_user_ids;
-- DROP TEMPORARY TABLE IF EXISTS tmp_test_voucher_ids;
-- DROP TEMPORARY TABLE IF EXISTS tmp_test_order_ids;
-- DROP TEMPORARY TABLE IF EXISTS tmp_test_store_ids;
--
-- COMMIT;
