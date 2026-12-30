-- Widen without losing the integer range of legacy DECIMAL(38,2) rates.
ALTER TABLE invoice_item
    MODIFY gst_rate DECIMAL(40,4) NULL,
    MODIFY cgst_rate DECIMAL(40,4) NULL,
    MODIFY sgst_rate DECIMAL(40,4) NULL;

-- Preserve the larger text limits from both the bootstrap and Hibernate-managed schemas.
ALTER TABLE booking_details MODIFY notes TEXT NULL;
ALTER TABLE customers
    MODIFY first_name VARCHAR(255) NOT NULL,
    MODIFY last_name VARCHAR(255) NULL,
    MODIFY phone VARCHAR(255) NULL,
    MODIFY address VARCHAR(500) NULL,
    MODIFY city VARCHAR(255) NULL,
    MODIFY state VARCHAR(255) NULL,
    MODIFY zip_code VARCHAR(255) NULL,
    MODIFY country VARCHAR(255) NULL,
    MODIFY preferred_payment VARCHAR(255) NULL;

SET @sql := IF(EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'customers'
      AND seq_in_index = 1 AND column_name = 'business_id'
), 'SELECT 1', 'CREATE INDEX idx_business_id ON customers (business_id)');
PREPARE migration_stmt FROM @sql; EXECUTE migration_stmt; DEALLOCATE PREPARE migration_stmt;

SET @sql := IF(EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'customers'
      AND seq_in_index = 1 AND column_name = 'store_id'
), 'SELECT 1', 'CREATE INDEX idx_store_id ON customers (store_id)');
PREPARE migration_stmt FROM @sql; EXECUTE migration_stmt; DEALLOCATE PREPARE migration_stmt;
