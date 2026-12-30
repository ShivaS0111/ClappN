CREATE TABLE business_service_brands (
  service_id BIGINT NOT NULL,
  brand_id BIGINT NOT NULL,
  PRIMARY KEY (service_id, brand_id),
  CONSTRAINT fk_bsb_service FOREIGN KEY (service_id) REFERENCES business_service (id),
  CONSTRAINT fk_bsb_brand FOREIGN KEY (brand_id) REFERENCES brands (id)
);
