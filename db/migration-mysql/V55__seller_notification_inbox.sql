-- Capture events even without a browser subscription. V54's delivery queue is transient.
CREATE TABLE seller_notification (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    business_id BIGINT NOT NULL,
    store_id BIGINT NOT NULL,
    kind VARCHAR(12) NOT NULL,
    resource_id BIGINT NOT NULL,
    event_name VARCHAR(16) NOT NULL,
    detail VARCHAR(1024) NOT NULL,
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    INDEX idx_inbox_business (business_id,id),
    INDEX idx_inbox_store (business_id,store_id,id),
    INDEX idx_inbox_age (created_at)
);

CREATE TABLE seller_notification_state (
    user_id BIGINT NOT NULL,
    notification_id BIGINT NOT NULL,
    status VARCHAR(12) NOT NULL,
    PRIMARY KEY (user_id,notification_id),
    FOREIGN KEY (notification_id) REFERENCES seller_notification(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES user(id) ON DELETE CASCADE
);

CREATE TRIGGER seller_inbox_booking_insert AFTER INSERT ON booking_details
FOR EACH ROW
INSERT INTO seller_notification (business_id,store_id,kind,resource_id,event_name,detail)
SELECT s.business_id,s.id,'booking',NEW.id,'new',
       CONCAT_WS(' ',NEW.booking_status,DATE_FORMAT(NEW.appointment_date,'%Y-%m-%d'),NEW.appointment_time)
FROM store s
WHERE s.id=NEW.store_id AND s.business_id IS NOT NULL;

CREATE TRIGGER seller_inbox_booking_update AFTER UPDATE ON booking_details
FOR EACH ROW
INSERT INTO seller_notification (business_id,store_id,kind,resource_id,event_name,detail)
SELECT s.business_id,s.id,'booking',NEW.id,'updated',
       CONCAT_WS(' ',NEW.booking_status,DATE_FORMAT(NEW.appointment_date,'%Y-%m-%d'),NEW.appointment_time)
FROM store s
WHERE s.id=NEW.store_id AND s.business_id IS NOT NULL
  AND NOT (OLD.booking_status <=> NEW.booking_status AND OLD.appointment_date <=> NEW.appointment_date AND OLD.appointment_time <=> NEW.appointment_time);

CREATE TRIGGER seller_inbox_order_insert AFTER INSERT ON orders
FOR EACH ROW
INSERT INTO seller_notification (business_id,store_id,kind,resource_id,event_name,detail)
SELECT s.business_id,s.id,'order',NEW.id,'new',
       CONCAT_WS(' · ',NEW.status,p.status)
FROM store s LEFT JOIN payment_info p ON p.id=NEW.payment_info_id
WHERE s.id=NEW.store_id AND s.business_id IS NOT NULL;

CREATE TRIGGER seller_inbox_order_update AFTER UPDATE ON orders
FOR EACH ROW
INSERT INTO seller_notification (business_id,store_id,kind,resource_id,event_name,detail)
SELECT s.business_id,s.id,'order',NEW.id,'updated',
       CONCAT_WS(' · ',NEW.status,p.status)
FROM store s LEFT JOIN payment_info p ON p.id=NEW.payment_info_id
WHERE s.id=NEW.store_id AND s.business_id IS NOT NULL
  AND NOT (OLD.status <=> NEW.status AND OLD.payment_info_id <=> NEW.payment_info_id);

CREATE TRIGGER seller_inbox_payment_update AFTER UPDATE ON payment_info
FOR EACH ROW
INSERT INTO seller_notification (business_id,store_id,kind,resource_id,event_name,detail)
SELECT s.business_id,s.id,'order',o.id,'updated',CONCAT_WS(' · ',o.status,NEW.status)
FROM orders o JOIN store s ON s.id=o.store_id
WHERE o.payment_info_id=NEW.id AND s.business_id IS NOT NULL AND NOT (OLD.status <=> NEW.status);

