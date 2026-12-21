CREATE TABLE membership_allowed_permissions (
    membership_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (membership_id, permission_id),
    FOREIGN KEY (membership_id) REFERENCES membership(id) ON DELETE CASCADE,
    FOREIGN KEY (permission_id) REFERENCES permission(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- A legacy grant with multiple possible businesses requires explicit reassignment.
-- Keep historical rows for review. Preserve denials on all existing memberships.
INSERT INTO membership_allowed_permissions (membership_id, permission_id)
SELECT DISTINCT m.id, p.permission_id
FROM user_allowed_permissions p
JOIN membership m ON m.user_id = p.user_id
WHERE NOT EXISTS (SELECT 1 FROM membership other
                  WHERE other.user_id = m.user_id AND other.id <> m.id);

ALTER TABLE user_allowed_permissions ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE user_allowed_permissions p JOIN membership m ON m.user_id = p.user_id SET p.archived = TRUE;

CREATE TABLE membership_denied_permissions (
    membership_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (membership_id, permission_id),
    FOREIGN KEY (membership_id) REFERENCES membership(id) ON DELETE CASCADE,
    FOREIGN KEY (permission_id) REFERENCES permission(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- A legacy grant with multiple possible businesses requires explicit reassignment.
-- Keep historical rows for review. Preserve denials on all existing memberships.
INSERT INTO membership_denied_permissions (membership_id, permission_id)
SELECT DISTINCT m.id, p.permission_id
FROM user_denied_permissions p
JOIN membership m ON m.user_id = p.user_id;

ALTER TABLE user_denied_permissions ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE user_denied_permissions p JOIN membership m ON m.user_id = p.user_id SET p.archived = TRUE;
