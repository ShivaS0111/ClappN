-- Existing refresh tokens retain generation zero. Legacy access JWTs must refresh.
SET @sql := IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'user' AND column_name = 'session_version'
), 'SELECT 1', 'ALTER TABLE `user` ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0');
PREPARE migration_stmt FROM @sql; EXECUTE migration_stmt; DEALLOCATE PREPARE migration_stmt;

SET @sql := IF(EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'refresh_tokens'
      AND seq_in_index = 1 AND column_name = 'username'
), 'SELECT 1', 'CREATE INDEX idx_refresh_username ON refresh_tokens (username)');
PREPARE migration_stmt FROM @sql; EXECUTE migration_stmt; DEALLOCATE PREPARE migration_stmt;

SET @sql := IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'refresh_tokens' AND column_name = 'session_version'
), 'SELECT 1', 'ALTER TABLE refresh_tokens ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0');
PREPARE migration_stmt FROM @sql; EXECUTE migration_stmt; DEALLOCATE PREPARE migration_stmt;
