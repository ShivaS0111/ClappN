-- Bind refresh tokens created before account IDs were stored on the token record.
SET @sql := IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'refresh_tokens' AND column_name = 'user_id'
), 'SELECT 1', 'ALTER TABLE refresh_tokens ADD COLUMN user_id BIGINT NULL');
PREPARE migration_stmt FROM @sql; EXECUTE migration_stmt; DEALLOCATE PREPARE migration_stmt;

UPDATE refresh_tokens t
JOIN `user` u ON u.email = t.username
SET t.user_id = u.id
WHERE t.user_id IS NULL;
