CREATE TABLE seller_push_device (
    id CHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    business_id BIGINT NOT NULL,
    store_id BIGINT NULL,
    session_version BIGINT NOT NULL,
    endpoint_hash BINARY(32) NOT NULL UNIQUE,
    endpoint VARCHAR(2048) NOT NULL,
    public_key VARCHAR(96) NOT NULL,
    auth_secret VARCHAR(32) NOT NULL,
    expires_at DATETIME NOT NULL,
    INDEX idx_push_workspace (business_id, store_id),
    FOREIGN KEY (user_id) REFERENCES user(id) ON DELETE CASCADE
);

-- A delivery is committed or rolled back with its source change.
CREATE TABLE seller_push_delivery (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id CHAR(36) NOT NULL,
    store_id BIGINT NOT NULL,
    kind VARCHAR(12) NOT NULL,
    resource_id BIGINT NOT NULL,
    event_name VARCHAR(16) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    next_attempt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    attempts INT NOT NULL DEFAULT 0,
    INDEX idx_push_due (next_attempt),
    FOREIGN KEY (device_id) REFERENCES seller_push_device(id) ON DELETE CASCADE
);

CREATE TRIGGER seller_push_booking_insert AFTER INSERT ON booking_details
FOR EACH ROW
INSERT INTO seller_push_delivery (device_id, store_id, kind, resource_id, event_name)
SELECT d.id, NEW.store_id, 'booking', NEW.id, 'new'
FROM seller_push_device d JOIN store s ON s.business_id = d.business_id
WHERE s.id = NEW.store_id AND (d.store_id IS NULL OR d.store_id = NEW.store_id)
  AND d.expires_at > CURRENT_TIMESTAMP;

CREATE TRIGGER seller_push_booking_update AFTER UPDATE ON booking_details
FOR EACH ROW
INSERT INTO seller_push_delivery (device_id, store_id, kind, resource_id, event_name)
SELECT d.id, NEW.store_id, 'booking', NEW.id, 'updated'
FROM seller_push_device d JOIN store s ON s.business_id = d.business_id
WHERE s.id = NEW.store_id AND (d.store_id IS NULL OR d.store_id = NEW.store_id)
  AND d.expires_at > CURRENT_TIMESTAMP
  AND NOT (OLD.booking_status <=> NEW.booking_status AND OLD.appointment_date <=> NEW.appointment_date AND OLD.appointment_time <=> NEW.appointment_time);

CREATE TRIGGER seller_push_order_insert AFTER INSERT ON orders
FOR EACH ROW
INSERT INTO seller_push_delivery (device_id, store_id, kind, resource_id, event_name)
SELECT d.id, NEW.store_id, 'order', NEW.id, 'new'
FROM seller_push_device d JOIN store s ON s.business_id = d.business_id
WHERE s.id = NEW.store_id AND (d.store_id IS NULL OR d.store_id = NEW.store_id)
  AND d.expires_at > CURRENT_TIMESTAMP;

CREATE TRIGGER seller_push_order_update AFTER UPDATE ON orders
FOR EACH ROW
INSERT INTO seller_push_delivery (device_id, store_id, kind, resource_id, event_name)
SELECT d.id, NEW.store_id, 'order', NEW.id, 'updated'
FROM seller_push_device d JOIN store s ON s.business_id = d.business_id
WHERE s.id = NEW.store_id AND (d.store_id IS NULL OR d.store_id = NEW.store_id)
  AND d.expires_at > CURRENT_TIMESTAMP
  AND NOT (OLD.status <=> NEW.status AND OLD.payment_info_id <=> NEW.payment_info_id);

CREATE TRIGGER seller_push_payment_update AFTER UPDATE ON payment_info
FOR EACH ROW
INSERT INTO seller_push_delivery (device_id, store_id, kind, resource_id, event_name)
SELECT d.id, o.store_id, 'order', o.id, 'updated'
FROM orders o JOIN store s ON s.id = o.store_id
JOIN seller_push_device d ON d.business_id = s.business_id
WHERE o.payment_info_id = NEW.id AND NOT (OLD.status <=> NEW.status)
  AND (d.store_id IS NULL OR d.store_id = o.store_id) AND d.expires_at > CURRENT_TIMESTAMP;

