-- Permission levels are textual metadata in the entity and API.
-- Preserve legacy integers as their decimal text and keep NULL values unchanged.
SET @permission_level_ddl := IF(
    EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'permission'
          AND COLUMN_NAME = 'level'
          AND DATA_TYPE = 'int'
    ),
    'ALTER TABLE `permission` MODIFY COLUMN `level` VARCHAR(255) NULL',
    'SELECT 1'
);

PREPARE permission_level_stmt FROM @permission_level_ddl;
EXECUTE permission_level_stmt;
DEALLOCATE PREPARE permission_level_stmt;

