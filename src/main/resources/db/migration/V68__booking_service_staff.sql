ALTER TABLE booking_service
    ADD COLUMN staff_id BIGINT NULL,
    ADD INDEX ix_booking_service_staff (staff_id, booking_id),
    ADD CONSTRAINT fk_booking_service_staff FOREIGN KEY (staff_id) REFERENCES membership(id);
