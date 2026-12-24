CREATE TABLE platform_gst_config (
    id BIGINT NOT NULL PRIMARY KEY,
    operator_legal_name VARCHAR(255) NULL,
    operator_gstin VARCHAR(15) NULL,
    operator_state_code VARCHAR(2) NULL,
    collects_consideration BOOLEAN NOT NULL DEFAULT FALSE,
    tcs_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    tcs_rate DECIMAL(6,4) NOT NULL DEFAULT 1.0000,
    updated_at TIMESTAMP NULL
);

INSERT INTO platform_gst_config (id, collects_consideration, tcs_enabled, tcs_rate)
VALUES (1, FALSE, TRUE, 1.0000);

ALTER TABLE business
    ADD COLUMN gstin VARCHAR(15) NULL,
    ADD COLUMN taxpayer_type VARCHAR(20) NULL,
    ADD COLUMN gst_state_code VARCHAR(2) NULL,
    ADD COLUMN enrolment_number VARCHAR(32) NULL,
    ADD COLUMN pan VARCHAR(10) NULL;

ALTER TABLE store
    ADD COLUMN gst_state_code VARCHAR(2) NULL;

ALTER TABLE business_product
    ADD COLUMN hsn_code VARCHAR(8) NULL,
    ADD COLUMN tax_classification VARCHAR(16) NULL;

ALTER TABLE business_service
    ADD COLUMN sac_code VARCHAR(8) NULL,
    ADD COLUMN tax_classification VARCHAR(16) NULL;

ALTER TABLE orders
    ADD COLUMN seller_gstin VARCHAR(15) NULL,
    ADD COLUMN seller_taxpayer_type VARCHAR(20) NULL,
    ADD COLUMN seller_state_code VARCHAR(2) NULL,
    ADD COLUMN place_of_supply_state VARCHAR(2) NULL,
    ADD COLUMN supply_type VARCHAR(8) NULL,
    ADD COLUMN invoice_kind VARCHAR(20) NULL,
    ADD COLUMN taxable_value DECIMAL(38,2) NULL,
    ADD COLUMN tcs_amount DECIMAL(38,2) NULL,
    ADD COLUMN tcs_cgst DECIMAL(38,2) NULL,
    ADD COLUMN tcs_sgst DECIMAL(38,2) NULL,
    ADD COLUMN tcs_igst DECIMAL(38,2) NULL,
    ADD COLUMN seller_settlement DECIMAL(38,2) NULL;

ALTER TABLE order_items
    ADD COLUMN hsn_sac VARCHAR(8) NULL,
    ADD COLUMN tax_classification VARCHAR(16) NULL;

ALTER TABLE invoice
    ADD COLUMN seller_name VARCHAR(255) NULL,
    ADD COLUMN seller_gstin VARCHAR(15) NULL,
    ADD COLUMN seller_address VARCHAR(512) NULL,
    ADD COLUMN seller_state_code VARCHAR(2) NULL,
    ADD COLUMN seller_taxpayer_type VARCHAR(20) NULL,
    ADD COLUMN place_of_supply_state VARCHAR(2) NULL,
    ADD COLUMN supply_type VARCHAR(8) NULL,
    ADD COLUMN invoice_kind VARCHAR(20) NULL,
    ADD COLUMN taxable_value DECIMAL(38,2) NULL,
    ADD COLUMN tcs_amount DECIMAL(38,2) NULL,
    ADD COLUMN seller_settlement DECIMAL(38,2) NULL;

ALTER TABLE invoice_item
    ADD COLUMN hsn_sac VARCHAR(8) NULL;
