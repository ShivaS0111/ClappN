-- A booking can request more than one store service.

CREATE TABLE IF NOT EXISTS booking_service (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  booking_id BIGINT NOT NULL,
  store_service_id BIGINT NOT NULL,
  UNIQUE KEY uk_booking_service (booking_id, store_service_id),
  CONSTRAINT fk_booking_service_booking FOREIGN KEY (booking_id) REFERENCES booking_details(id)
);

INSERT INTO booking_service (booking_id, store_service_id)
SELECT id, service_id
FROM booking_details
WHERE service_id IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM booking_service existing
    WHERE existing.booking_id = booking_details.id
      AND existing.store_service_id = booking_details.service_id
  );

ALTER TABLE customer_subscription_visit
  DROP INDEX uk_csv_booking;

ALTER TABLE customer_subscription_visit
  ADD UNIQUE KEY uk_csv_booking_service (booking_id, store_service_id);
