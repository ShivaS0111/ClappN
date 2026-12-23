-- Allow master products and services to belong to multiple business types,
-- and products to belong to multiple brands. Existing single foreign keys
-- remain the primary assignment for older readers.

CREATE TABLE business_product_business_types (
  product_id BIGINT NOT NULL,
  business_type_id BIGINT NOT NULL,
  PRIMARY KEY (product_id, business_type_id),
  CONSTRAINT fk_bpbt_product FOREIGN KEY (product_id) REFERENCES business_product (id),
  CONSTRAINT fk_bpbt_type FOREIGN KEY (business_type_id) REFERENCES business_type (id)
);

INSERT INTO business_product_business_types (product_id, business_type_id)
SELECT id, business_type FROM business_product WHERE business_type IS NOT NULL;

CREATE TABLE business_product_brands (
  product_id BIGINT NOT NULL,
  brand_id BIGINT NOT NULL,
  PRIMARY KEY (product_id, brand_id),
  CONSTRAINT fk_bpb_product FOREIGN KEY (product_id) REFERENCES business_product (id),
  CONSTRAINT fk_bpb_brand FOREIGN KEY (brand_id) REFERENCES brands (id)
);

INSERT INTO business_product_brands (product_id, brand_id)
SELECT id, brand FROM business_product WHERE brand IS NOT NULL;

CREATE TABLE business_service_business_types (
  service_id BIGINT NOT NULL,
  business_type_id BIGINT NOT NULL,
  PRIMARY KEY (service_id, business_type_id),
  CONSTRAINT fk_bsbt_service FOREIGN KEY (service_id) REFERENCES business_service (id),
  CONSTRAINT fk_bsbt_type FOREIGN KEY (business_type_id) REFERENCES business_type (id)
);

INSERT INTO business_service_business_types (service_id, business_type_id)
SELECT id, business_type FROM business_service WHERE business_type IS NOT NULL;
