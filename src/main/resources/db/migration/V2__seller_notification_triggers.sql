-- Seller inbox and web-push queues. PostgreSQL triggers replace the MySQL V54/V55/V64 triggers.

CREATE OR REPLACE FUNCTION seller_push_enqueue() RETURNS trigger AS $$
BEGIN
  IF TG_TABLE_NAME = 'booking_details' THEN
    IF TG_OP = 'UPDATE' AND OLD.booking_status IS NOT DISTINCT FROM NEW.booking_status
       AND OLD.appointment_date IS NOT DISTINCT FROM NEW.appointment_date
       AND OLD.appointment_time IS NOT DISTINCT FROM NEW.appointment_time THEN
      RETURN NEW;
    END IF;
    INSERT INTO seller_push_delivery (device_id, store_id, kind, resource_id, event_name)
    SELECT d.id, NEW.store_id, 'booking', NEW.id, CASE WHEN TG_OP = 'INSERT' THEN 'new' ELSE 'updated' END
    FROM seller_push_device d
    JOIN store s ON s.business_id = d.business_id
    WHERE s.id = NEW.store_id
      AND (d.store_id IS NULL OR d.store_id = NEW.store_id)
      AND d.expires_at > CURRENT_TIMESTAMP;
  ELSIF TG_TABLE_NAME = 'orders' THEN
    IF TG_OP = 'UPDATE' AND OLD.status IS NOT DISTINCT FROM NEW.status
       AND OLD.payment_info_id IS NOT DISTINCT FROM NEW.payment_info_id THEN
      RETURN NEW;
    END IF;
    INSERT INTO seller_push_delivery (device_id, store_id, kind, resource_id, event_name)
    SELECT d.id, NEW.store_id, 'order', NEW.id, CASE WHEN TG_OP = 'INSERT' THEN 'new' ELSE 'updated' END
    FROM seller_push_device d
    JOIN store s ON s.business_id = d.business_id
    WHERE s.id = NEW.store_id
      AND (d.store_id IS NULL OR d.store_id = NEW.store_id)
      AND d.expires_at > CURRENT_TIMESTAMP;
  ELSIF TG_TABLE_NAME = 'payment_info' THEN
    IF OLD.status IS NOT DISTINCT FROM NEW.status THEN
      RETURN NEW;
    END IF;
    INSERT INTO seller_push_delivery (device_id, store_id, kind, resource_id, event_name)
    SELECT d.id, o.store_id, 'order', o.id, 'updated'
    FROM orders o
    JOIN store s ON s.id = o.store_id
    JOIN seller_push_device d ON d.business_id = s.business_id
    WHERE o.payment_info_id = NEW.id
      AND (d.store_id IS NULL OR d.store_id = o.store_id)
      AND d.expires_at > CURRENT_TIMESTAMP;
  END IF;
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER seller_push_booking_insert AFTER INSERT ON booking_details
FOR EACH ROW EXECUTE FUNCTION seller_push_enqueue();
CREATE TRIGGER seller_push_booking_update AFTER UPDATE ON booking_details
FOR EACH ROW EXECUTE FUNCTION seller_push_enqueue();
CREATE TRIGGER seller_push_order_insert AFTER INSERT ON orders
FOR EACH ROW EXECUTE FUNCTION seller_push_enqueue();
CREATE TRIGGER seller_push_order_update AFTER UPDATE ON orders
FOR EACH ROW EXECUTE FUNCTION seller_push_enqueue();
CREATE TRIGGER seller_push_payment_update AFTER UPDATE ON payment_info
FOR EACH ROW EXECUTE FUNCTION seller_push_enqueue();

CREATE OR REPLACE FUNCTION seller_inbox_enqueue() RETURNS trigger AS $$
BEGIN
  IF TG_TABLE_NAME = 'booking_details' THEN
    IF TG_OP = 'UPDATE' AND OLD.booking_status IS NOT DISTINCT FROM NEW.booking_status
       AND OLD.appointment_date IS NOT DISTINCT FROM NEW.appointment_date
       AND OLD.appointment_time IS NOT DISTINCT FROM NEW.appointment_time THEN
      RETURN NEW;
    END IF;
    INSERT INTO seller_notification (business_id, store_id, kind, resource_id, event_name, detail)
    SELECT s.business_id, s.id, 'booking', NEW.id, CASE WHEN TG_OP = 'INSERT' THEN 'new' ELSE 'updated' END,
           concat_ws(' ', NEW.booking_status, to_char(NEW.appointment_date, 'YYYY-MM-DD'), NEW.appointment_time)
    FROM store s
    WHERE s.id = NEW.store_id AND s.business_id IS NOT NULL;
  ELSIF TG_TABLE_NAME = 'orders' THEN
    IF TG_OP = 'UPDATE' AND OLD.status IS NOT DISTINCT FROM NEW.status
       AND OLD.payment_info_id IS NOT DISTINCT FROM NEW.payment_info_id THEN
      RETURN NEW;
    END IF;
    INSERT INTO seller_notification (business_id, store_id, kind, resource_id, event_name, detail)
    SELECT s.business_id, s.id, 'order', NEW.id, CASE WHEN TG_OP = 'INSERT' THEN 'new' ELSE 'updated' END,
           concat_ws(' · ', NEW.status, p.status)
    FROM store s
    LEFT JOIN payment_info p ON p.id = NEW.payment_info_id
    WHERE s.id = NEW.store_id AND s.business_id IS NOT NULL;
  ELSIF TG_TABLE_NAME = 'payment_info' THEN
    IF OLD.status IS NOT DISTINCT FROM NEW.status THEN
      RETURN NEW;
    END IF;
    INSERT INTO seller_notification (business_id, store_id, kind, resource_id, event_name, detail)
    SELECT s.business_id, s.id, 'order', o.id, 'updated', concat_ws(' · ', o.status, NEW.status)
    FROM orders o
    JOIN store s ON s.id = o.store_id
    WHERE o.payment_info_id = NEW.id AND s.business_id IS NOT NULL;
  ELSIF TG_TABLE_NAME = 'customer_message' THEN
    INSERT INTO seller_notification (business_id, store_id, kind, resource_id, event_name, detail)
    SELECT s.business_id, s.id, 'message', NEW.customer_id, 'new',
           left(concat_ws(': ', concat_ws(' ', c.first_name, c.last_name), left(NEW.body, 120)), 1024)
    FROM store s
    JOIN customers c ON c.id = NEW.customer_id
    WHERE s.id = NEW.store_id AND s.business_id IS NOT NULL AND NEW.sender = 'CUSTOMER';
  END IF;
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER seller_inbox_booking_insert AFTER INSERT ON booking_details
FOR EACH ROW EXECUTE FUNCTION seller_inbox_enqueue();
CREATE TRIGGER seller_inbox_booking_update AFTER UPDATE ON booking_details
FOR EACH ROW EXECUTE FUNCTION seller_inbox_enqueue();
CREATE TRIGGER seller_inbox_order_insert AFTER INSERT ON orders
FOR EACH ROW EXECUTE FUNCTION seller_inbox_enqueue();
CREATE TRIGGER seller_inbox_order_update AFTER UPDATE ON orders
FOR EACH ROW EXECUTE FUNCTION seller_inbox_enqueue();
CREATE TRIGGER seller_inbox_payment_update AFTER UPDATE ON payment_info
FOR EACH ROW EXECUTE FUNCTION seller_inbox_enqueue();
CREATE TRIGGER seller_inbox_customer_message AFTER INSERT ON customer_message
FOR EACH ROW EXECUTE FUNCTION seller_inbox_enqueue();
