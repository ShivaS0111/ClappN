-- Add invoice split-GST snapshot fields as a forward migration.
-- A local schema may already have these fields from Hibernate schema updates.
SET @db := DATABASE();

SET @sql := (SELECT IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
     WHERE TABLE_SCHEMA=@db AND TABLE_NAME='invoice_item' AND COLUMN_NAME='cgst_rate')=0,
    'ALTER TABLE invoice_item ADD COLUMN cgst_rate DECIMAL(10,4)',
    'SELECT 1'));
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql := (SELECT IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
     WHERE TABLE_SCHEMA=@db AND TABLE_NAME='invoice_item' AND COLUMN_NAME='sgst_rate')=0,
    'ALTER TABLE invoice_item ADD COLUMN sgst_rate DECIMAL(10,4)',
    'SELECT 1'));
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;
