-- Empty means legacy behavior. Each override belongs to precisely one scope.
CREATE TABLE capability_setting (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    type_id BIGINT NULL,
    business_id BIGINT NULL,
    store_id BIGINT NULL,
    setting_key VARCHAR(64) NOT NULL,
    setting_value INT NOT NULL,
    UNIQUE (type_id, setting_key),
    UNIQUE (business_id, setting_key),
    UNIQUE (store_id, setting_key),
    CHECK ((CASE WHEN type_id IS NULL THEN 0 ELSE 1 END +
            CASE WHEN business_id IS NULL THEN 0 ELSE 1 END +
            CASE WHEN store_id IS NULL THEN 0 ELSE 1 END) = 1),
    FOREIGN KEY (type_id) REFERENCES business_type(id) ON DELETE CASCADE,
    FOREIGN KEY (business_id) REFERENCES business(id) ON DELETE CASCADE,
    FOREIGN KEY (store_id) REFERENCES store(id) ON DELETE CASCADE
);
