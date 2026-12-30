-- Invite accounts keep a temporary password until the first sign-in changes it.
-- Existing accounts stay usable and do not need a password change.
ALTER TABLE user
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
