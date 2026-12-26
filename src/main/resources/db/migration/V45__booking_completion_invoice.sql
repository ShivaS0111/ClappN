-- Store the invoice created or reused when a booking is completed.

ALTER TABLE booking_details
  ADD COLUMN invoice_id BIGINT NULL;
