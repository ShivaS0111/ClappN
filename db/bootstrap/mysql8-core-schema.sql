-- Core schema expected by Flyway V2 and later.
-- Apply once to an empty MySQL 8 database, then let Flyway baseline at version 1.
-- Contains schema definitions and initial sequence values only.

-- Batch clients must stop on the first SQL error. An existing schema fails this check.
CREATE TEMPORARY TABLE craftline_empty_schema_guard (
    is_empty BOOLEAN NOT NULL,
    CONSTRAINT craftline_bootstrap_requires_empty_schema CHECK (is_empty = TRUE)
);
INSERT INTO craftline_empty_schema_guard (is_empty)
SELECT DATABASE() IS NOT NULL
   AND NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE())
   AND NOT EXISTS (SELECT 1 FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA = DATABASE())
   AND NOT EXISTS (SELECT 1 FROM information_schema.EVENTS WHERE EVENT_SCHEMA = DATABASE());
DROP TEMPORARY TABLE craftline_empty_schema_guard;

-- Definitions contain foreign keys to tables declared later in this file.
SET @craftline_previous_fk_checks = @@SESSION.FOREIGN_KEY_CHECKS;
SET SESSION FOREIGN_KEY_CHECKS = 0;

CREATE TABLE `address_management` (
  `id` bigint NOT NULL,
  `city` varchar(50) NOT NULL,
  `digi_pin` varchar(255) DEFAULT NULL,
  `latitude` double DEFAULT NULL,
  `longitude` double DEFAULT NULL,
  `postal_code` varchar(20) NOT NULL,
  `reference_id` bigint NOT NULL,
  `state` varchar(50) NOT NULL,
  `street` varchar(100) NOT NULL,
  `type` varchar(255) NOT NULL,
  `area_id` bigint DEFAULT NULL,
  `country_id` bigint DEFAULT NULL,
  `district_id` bigint DEFAULT NULL,
  `landmark_id` bigint DEFAULT NULL,
  `place_id` bigint DEFAULT NULL,
  `region_id` bigint DEFAULT NULL,
  `subregion_id` bigint DEFAULT NULL,
  `zipcode_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FK9ywpei1luy05gy8p74bujox0i` (`area_id`),
  KEY `FKih4iylojf7r67fe81mh0cnxoo` (`country_id`),
  KEY `FK6ihlk4s9ulq39nwg5opyocnfv` (`district_id`),
  KEY `FK5l8v4e2s23jrd329tamd8g8dm` (`landmark_id`),
  KEY `FKloclbc7707kq90m3b9i02fel5` (`place_id`),
  KEY `FKtklf5ed3g3g5ytugcqls3fw3h` (`region_id`),
  KEY `FK17hhkbi7ft0gi75os9cqh8ona` (`subregion_id`),
  KEY `FKbp8ijnkpcwe2n17h4s1sncv5c` (`zipcode_id`),
  CONSTRAINT `FK17hhkbi7ft0gi75os9cqh8ona` FOREIGN KEY (`subregion_id`) REFERENCES `subregion` (`id`),
  CONSTRAINT `FK5l8v4e2s23jrd329tamd8g8dm` FOREIGN KEY (`landmark_id`) REFERENCES `landmark` (`id`),
  CONSTRAINT `FK6ihlk4s9ulq39nwg5opyocnfv` FOREIGN KEY (`district_id`) REFERENCES `district` (`id`),
  CONSTRAINT `FK9ywpei1luy05gy8p74bujox0i` FOREIGN KEY (`area_id`) REFERENCES `area` (`id`),
  CONSTRAINT `FKbp8ijnkpcwe2n17h4s1sncv5c` FOREIGN KEY (`zipcode_id`) REFERENCES `zipcode` (`id`),
  CONSTRAINT `FKih4iylojf7r67fe81mh0cnxoo` FOREIGN KEY (`country_id`) REFERENCES `country` (`id`),
  CONSTRAINT `FKloclbc7707kq90m3b9i02fel5` FOREIGN KEY (`place_id`) REFERENCES `place` (`id`),
  CONSTRAINT `FKtklf5ed3g3g5ytugcqls3fw3h` FOREIGN KEY (`region_id`) REFERENCES `region` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `address_management_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `area` (
  `id` bigint NOT NULL,
  `name` varchar(255) NOT NULL,
  `place_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_226rm1fd8fl8ewh0a7n1k8f94` (`name`),
  UNIQUE KEY `UK226rm1fd8fl8ewh0a7n1k8f94` (`name`),
  KEY `FKgqdqjd8wp0t966covkbjql7by` (`place_id`),
  CONSTRAINT `FKgqdqjd8wp0t966covkbjql7by` FOREIGN KEY (`place_id`) REFERENCES `place` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `area_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `booking_details` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `address` varchar(255) DEFAULT NULL,
  `appointment_date` datetime(6) DEFAULT NULL,
  `appointment_time` varchar(255) DEFAULT NULL,
  `booking_status` varchar(255) DEFAULT NULL,
  `location_type` varchar(255) DEFAULT NULL,
  `staff_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `brands` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `description` varchar(255) DEFAULT NULL,
  `name` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `business` (
  `id` bigint NOT NULL,
  `address` varchar(255) DEFAULT NULL,
  `business_name` varchar(255) DEFAULT NULL,
  `contact` varchar(255) DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `created_by` bigint DEFAULT NULL,
  `description` varchar(255) DEFAULT NULL,
  `email` varchar(255) DEFAULT NULL,
  `latitude` double DEFAULT NULL,
  `longitude` double DEFAULT NULL,
  `status` int NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `website` varchar(255) DEFAULT NULL,
  `banner_url` varchar(500) DEFAULT NULL,
  `gallery_urls` json DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `business_product` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` float NOT NULL,
  `created_at` date DEFAULT NULL,
  `created_by` bigint DEFAULT NULL,
  `currency` bigint DEFAULT NULL,
  `description` varchar(255) DEFAULT NULL,
  `name` varchar(255) NOT NULL,
  `status` int NOT NULL,
  `updated_at` date DEFAULT NULL,
  `brand` bigint DEFAULT NULL,
  `business_type` bigint DEFAULT NULL,
  `gallery_urls` json DEFAULT NULL,
  `thumbnail_url` varchar(500) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_dm0r8r8qe08kmk8ijw6kya3vr` (`name`),
  KEY `FKfy1lx4j51f0q2cby2mgjh3bs` (`brand`),
  KEY `FK2ojt4d5jhgxdycony1k2g8cbb` (`business_type`),
  CONSTRAINT `FK2ojt4d5jhgxdycony1k2g8cbb` FOREIGN KEY (`business_type`) REFERENCES `business_type` (`id`),
  CONSTRAINT `FKfy1lx4j51f0q2cby2mgjh3bs` FOREIGN KEY (`brand`) REFERENCES `brands` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `business_product_categories` (
  `product_id` bigint NOT NULL,
  `category_id` bigint NOT NULL,
  KEY `FK81g1g7k39ib966gb8h31ag5p6` (`category_id`),
  KEY `FKfa0v5pxtcsxlh67m9usrceykj` (`product_id`),
  CONSTRAINT `FK81g1g7k39ib966gb8h31ag5p6` FOREIGN KEY (`category_id`) REFERENCES `categories` (`id`),
  CONSTRAINT `FKfa0v5pxtcsxlh67m9usrceykj` FOREIGN KEY (`product_id`) REFERENCES `business_product` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `business_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `business_service` (
  `id` bigint NOT NULL,
  `amount` float NOT NULL,
  `created_at` date DEFAULT NULL,
  `created_by` bigint DEFAULT NULL,
  `currency` bigint DEFAULT NULL,
  `description` varchar(255) DEFAULT NULL,
  `duration` bigint DEFAULT NULL,
  `service_name` varchar(255) NOT NULL,
  `status` int NOT NULL,
  `updated_at` date DEFAULT NULL,
  `business_type` bigint NOT NULL,
  `gallery_urls` json DEFAULT NULL,
  `thumbnail_url` varchar(500) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_eoe588si6m4t8rvnuv941oyol` (`service_name`),
  KEY `FKd9loemx8qjvnjfqo0sl1fxsku` (`business_type`),
  CONSTRAINT `FKd9loemx8qjvnjfqo0sl1fxsku` FOREIGN KEY (`business_type`) REFERENCES `business_type` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `business_service_categories` (
  `service_id` bigint NOT NULL,
  `category_id` bigint NOT NULL,
  KEY `FKq4cvwgcu9ov71jcdog483f0ev` (`category_id`),
  KEY `FKh14idtam59pq5dpan039rxn82` (`service_id`),
  CONSTRAINT `FKh14idtam59pq5dpan039rxn82` FOREIGN KEY (`service_id`) REFERENCES `business_service` (`id`),
  CONSTRAINT `FKq4cvwgcu9ov71jcdog483f0ev` FOREIGN KEY (`category_id`) REFERENCES `categories` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `business_service_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `business_type` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `business_name` varchar(255) NOT NULL,
  `created_at` date DEFAULT NULL,
  `created_by` bigint DEFAULT NULL,
  `description` varchar(255) DEFAULT NULL,
  `status` int DEFAULT NULL,
  `updated_at` date DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_lkea5upn7687vebwnkcekk2vp` (`business_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `categories` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `description` varchar(255) DEFAULT NULL,
  `name` varchar(255) DEFAULT NULL,
  `status` int DEFAULT NULL,
  `parent_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKsaok720gsu4u2wrgbk10b5n8d` (`parent_id`),
  CONSTRAINT `FKsaok720gsu4u2wrgbk10b5n8d` FOREIGN KEY (`parent_id`) REFERENCES `categories` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `country` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `iso_code` varchar(2) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_llidyp77h6xkeokpbmoy710d4` (`name`),
  UNIQUE KEY `UK_av2arkcvltlksdbnjxo0b8eht` (`iso_code`),
  UNIQUE KEY `UKllidyp77h6xkeokpbmoy710d4` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `country_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `currency` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `code` varchar(3) NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `name` varchar(255) NOT NULL,
  `symbol` varchar(5) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_h84pd2rtr12isnifnj655rkra` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `delivery_info` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `address` varchar(255) DEFAULT NULL,
  `courier_service` varchar(255) DEFAULT NULL,
  `delivery_date` datetime(6) DEFAULT NULL,
  `shipped_date` datetime(6) DEFAULT NULL,
  `tracking_number` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `district` (
  `id` bigint NOT NULL,
  `name` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_kvkg405mr04cjytv1tuyh7ryr` (`name`),
  UNIQUE KEY `UKkvkg405mr04cjytv1tuyh7ryr` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `district_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `employee` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `business_id` bigint DEFAULT NULL,
  `email` varchar(255) DEFAULT NULL,
  `employee_code` varchar(255) NOT NULL,
  `first_name` varchar(255) DEFAULT NULL,
  `join_date` varchar(255) DEFAULT NULL,
  `last_name` varchar(255) DEFAULT NULL,
  `leave_date` varchar(255) DEFAULT NULL,
  `name` varchar(255) NOT NULL,
  `phone` varchar(255) DEFAULT NULL,
  `role_id` bigint DEFAULT NULL,
  `store_id` bigint DEFAULT NULL,
  `sur_name` varchar(255) DEFAULT NULL,
  `user_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `invoice` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `invoice_date` datetime(6) DEFAULT NULL,
  `order_id` bigint NOT NULL,
  `status` enum('CANCELLED','GENERATED','PAID') DEFAULT NULL,
  `store_id` bigint NOT NULL,
  `total_amount` decimal(38,2) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `invoice_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `invoice_id` bigint NOT NULL,
  `product_id` bigint NOT NULL,
  `quantity` int NOT NULL,
  `unit_price` decimal(38,2) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `landmark` (
  `id` bigint NOT NULL,
  `name` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_plktx7pslnppyyblpa86wjthm` (`name`),
  UNIQUE KEY `UKplktx7pslnppyyblpa86wjthm` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `landmark_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `order_allocated_lot` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `allocated_quantity` int NOT NULL,
  `order_item_id` bigint NOT NULL,
  `product_lot_id` bigint NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `order_items` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `item_id` bigint NOT NULL,
  `item_type` bigint NOT NULL,
  `price` double NOT NULL,
  `quantity` int NOT NULL,
  `status` enum('CANCELLED','DELIVERED','PACKED','PENDING','RETURNED','SHIPPED') NOT NULL,
  `booking_details_id` bigint DEFAULT NULL,
  `delivery_info_id` bigint DEFAULT NULL,
  `order_id` bigint DEFAULT NULL,
  `return_info_id` bigint DEFAULT NULL,
  `virtual_product_details_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_iibthn4t81au61a160no7on08` (`booking_details_id`),
  UNIQUE KEY `UK_j73tok34ofl18wi36ii94x1qj` (`delivery_info_id`),
  UNIQUE KEY `UK_g4nftj6btfmdyrbiyrretx0cu` (`return_info_id`),
  UNIQUE KEY `UK_hyrw2s916vlrkybnuo4ash145` (`virtual_product_details_id`),
  KEY `FKbioxgbv59vetrxe0ejfubep1w` (`order_id`),
  CONSTRAINT `FK24v9m1o7rkyc56b6qfcqdqdf1` FOREIGN KEY (`return_info_id`) REFERENCES `return_info` (`id`),
  CONSTRAINT `FK2m83e3fe1ptthvdcc5v4loa8q` FOREIGN KEY (`booking_details_id`) REFERENCES `booking_details` (`id`),
  CONSTRAINT `FKbioxgbv59vetrxe0ejfubep1w` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`),
  CONSTRAINT `FKivp2rm77u6gs5ejerx01wxvg9` FOREIGN KEY (`virtual_product_details_id`) REFERENCES `virtual_product_details` (`id`),
  CONSTRAINT `FKjccxd1fi4jjoquvwsevpw3rn8` FOREIGN KEY (`delivery_info_id`) REFERENCES `delivery_info` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `orders` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `customer_id` bigint NOT NULL,
  `order_date` datetime(6) NOT NULL,
  `status` varchar(255) NOT NULL,
  `store_id` bigint DEFAULT NULL,
  `total_amount` decimal(38,2) NOT NULL,
  `delivery_info_id` bigint DEFAULT NULL,
  `payment_info_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_qh132tgg0wbcmrh09s46nwgu1` (`delivery_info_id`),
  UNIQUE KEY `UK_fy0idgv68407hubdr7pyugcys` (`payment_info_id`),
  CONSTRAINT `FK1avf6y738hjskhmmxovllx5qf` FOREIGN KEY (`payment_info_id`) REFERENCES `payment_info` (`id`),
  CONSTRAINT `FKog5c4dewaxrg2d0tpklulvca2` FOREIGN KEY (`delivery_info_id`) REFERENCES `delivery_info` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `payment_info` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` double DEFAULT NULL,
  `payment_method` varchar(255) DEFAULT NULL,
  `status` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `payment_transaction` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` bigint DEFAULT NULL,
  `callback_url` varchar(255) DEFAULT NULL,
  `completed_at` datetime(6) DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `currency` varchar(255) DEFAULT NULL,
  `gateway` varchar(255) DEFAULT NULL,
  `order_id` varchar(255) DEFAULT NULL,
  `provider_order_id` varchar(255) DEFAULT NULL,
  `provider_payment_id` varchar(255) DEFAULT NULL,
  `status` varchar(255) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `permission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `description` varchar(255) DEFAULT NULL,
  `name` varchar(255) NOT NULL,
  `category` varchar(100) DEFAULT NULL,
  `type` varchar(100) DEFAULT NULL,
  `level` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_2ojme20jpga3r4r79tdso17gi` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `place` (
  `id` bigint NOT NULL,
  `name` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_b8nbstg9t15unnmk6uod41f47` (`name`),
  UNIQUE KEY `UKb8nbstg9t15unnmk6uod41f47` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `place_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `product_lot` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `active` int NOT NULL,
  `blocked` int NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `currency_id` bigint DEFAULT NULL,
  `expiry_at` datetime(6) DEFAULT NULL,
  `lot_code` varchar(255) DEFAULT NULL,
  `mfg_date` datetime(6) DEFAULT NULL,
  `product_id` bigint DEFAULT NULL,
  `purchased_at` datetime(6) DEFAULT NULL,
  `quantity` int NOT NULL,
  `sold` int NOT NULL,
  `store_id` bigint DEFAULT NULL,
  `unit_price` double NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `product_lot_transaction` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `after_quantity` int NOT NULL,
  `before_quantity` int NOT NULL,
  `correlation_id` varchar(255) DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `performed_by` bigint DEFAULT NULL,
  `quantity_change` int NOT NULL,
  `reason` varchar(255) DEFAULT NULL,
  `reference_id` varchar(255) DEFAULT NULL,
  `type` enum('ADJUST','BLOCK','RETURN','SOLD','UNBLOCK') NOT NULL,
  `unit_price` decimal(38,2) DEFAULT NULL,
  `version` bigint NOT NULL,
  `product_lot_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKhnod72ghdxldp7f3c7a2pi2jp` (`product_lot_id`),
  CONSTRAINT `FKhnod72ghdxldp7f3c7a2pi2jp` FOREIGN KEY (`product_lot_id`) REFERENCES `product_lot` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `region` (
  `id` bigint NOT NULL,
  `name` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_ixr2itih2n9q41fv3qx6mbkrp` (`name`),
  UNIQUE KEY `UKixr2itih2n9q41fv3qx6mbkrp` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `region_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `return_info` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `reason` varchar(255) DEFAULT NULL,
  `return_processed_date` datetime(6) DEFAULT NULL,
  `return_request_date` datetime(6) DEFAULT NULL,
  `status` enum('APPROVED','REFUNDED','REJECTED','REQUESTED') DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `role` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_8sewwnpamngi6b1dwaa88askk` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `role_permission` (
  `role_id` bigint NOT NULL,
  `permission_id` bigint NOT NULL,
  PRIMARY KEY (`role_id`,`permission_id`),
  KEY `FKf8yllw1ecvwqy3ehyxawqa1qp` (`permission_id`),
  CONSTRAINT `FKa6jx8n8xkesmjmv6jqug6bg68` FOREIGN KEY (`role_id`) REFERENCES `role` (`id`),
  CONSTRAINT `FKf8yllw1ecvwqy3ehyxawqa1qp` FOREIGN KEY (`permission_id`) REFERENCES `permission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `store` (
  `id` bigint NOT NULL,
  `address` varchar(255) DEFAULT NULL,
  `address_id` bigint DEFAULT NULL,
  `business_type` bigint DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `created_by` bigint DEFAULT NULL,
  `description` varchar(255) DEFAULT NULL,
  `email` varchar(255) DEFAULT NULL,
  `manager` varchar(255) DEFAULT NULL,
  `phone` varchar(255) DEFAULT NULL,
  `status` int NOT NULL,
  `store_name` varchar(255) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `business_id` bigint DEFAULT NULL,
  `hours` varchar(255) DEFAULT NULL,
  `banner_url` varchar(500) DEFAULT NULL,
  `gallery_urls` json DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKlnce5t87mqsq2xik7qwuyfy7u` (`business_id`),
  CONSTRAINT `FKlnce5t87mqsq2xik7qwuyfy7u` FOREIGN KEY (`business_id`) REFERENCES `business` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `store_inventory` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `available` int NOT NULL,
  `blocked` int NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `damaged` int NOT NULL,
  `product_id` bigint DEFAULT NULL,
  `sold` int NOT NULL,
  `store_id` bigint DEFAULT NULL,
  `total_quantity` int NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `store_inventory_transaction` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `action` enum('ADJUST','DAMAGE','EXPIRE','IN','OUT','TRANSFER') DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `quantity_change` int NOT NULL,
  `reason` varchar(255) DEFAULT NULL,
  `reference_id` varchar(255) DEFAULT NULL,
  `reference_type` varchar(255) DEFAULT NULL,
  `store_inventory_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKaen5ypa75lo78wuvcctw8em0j` (`store_inventory_id`),
  CONSTRAINT `FKaen5ypa75lo78wuvcctw8em0j` FOREIGN KEY (`store_inventory_id`) REFERENCES `store_inventory` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `store_item_price` (
  `id` bigint NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `created_by` bigint NOT NULL,
  `currency` bigint DEFAULT NULL,
  `item_id` bigint DEFAULT NULL,
  `item_type` bigint DEFAULT NULL,
  `min_quantity` int DEFAULT NULL,
  `override_type` enum('BULK','CUSTOMER_SPECIFIC','DEFAULT','PROMOTION') DEFAULT NULL,
  `price` double NOT NULL,
  `status` int NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `valid_from` datetime(6) DEFAULT NULL,
  `valid_to` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `store_item_price_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `store_offered_product` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `alias_name` varchar(255) DEFAULT NULL,
  `business_id` bigint DEFAULT NULL,
  `business_product_id` bigint DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `created_by` bigint DEFAULT NULL,
  `description` varchar(255) DEFAULT NULL,
  `status` int NOT NULL,
  `store_id` bigint DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `gallery_urls` json DEFAULT NULL,
  `thumbnail_url` varchar(500) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `store_offered_service` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `alias_name` varchar(255) DEFAULT NULL,
  `business_id` bigint DEFAULT NULL,
  `business_service_id` bigint DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `created_by` bigint DEFAULT NULL,
  `description` varchar(255) DEFAULT NULL,
  `status` int NOT NULL,
  `store_id` bigint DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `gallery_urls` json DEFAULT NULL,
  `thumbnail_url` varchar(500) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `store_products` (
  `store_id` bigint NOT NULL,
  `store_product_id` bigint NOT NULL,
  PRIMARY KEY (`store_id`,`store_product_id`),
  KEY `FKtgjbej4sn43lo4ahohn1eqkte` (`store_product_id`),
  CONSTRAINT `FK7ajkqsjo8mdfh213onp1r0kcm` FOREIGN KEY (`store_id`) REFERENCES `store` (`id`),
  CONSTRAINT `FKtgjbej4sn43lo4ahohn1eqkte` FOREIGN KEY (`store_product_id`) REFERENCES `store_offered_product` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `store_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `store_services` (
  `store_id` bigint NOT NULL,
  `store_service_id` bigint NOT NULL,
  PRIMARY KEY (`store_id`,`store_service_id`),
  KEY `FK97f9le2geui3s5696xp0sif0y` (`store_service_id`),
  CONSTRAINT `FK97f9le2geui3s5696xp0sif0y` FOREIGN KEY (`store_service_id`) REFERENCES `store_offered_service` (`id`),
  CONSTRAINT `FKg5u9rmwsymohw3hugvoaooyyo` FOREIGN KEY (`store_id`) REFERENCES `store` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `subregion` (
  `id` bigint NOT NULL,
  `name` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_a4rkyltd5krqpnwsmhy90nhh9` (`name`),
  UNIQUE KEY `UKa4rkyltd5krqpnwsmhy90nhh9` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `subregion_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `user` (
  `id` bigint NOT NULL,
  `account_non_expired` bit(1) NOT NULL,
  `account_non_locked` bit(1) NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `credentials_non_expired` bit(1) NOT NULL,
  `email` varchar(100) NOT NULL,
  `enabled` bit(1) NOT NULL,
  `full_name` varchar(100) NOT NULL,
  `password` varchar(255) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `verified` int NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_ob8kqyqqgmefl0aco34akdtpe` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `user_allowed_permissions` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `granted_by` varchar(255) DEFAULT NULL,
  `reason` varchar(255) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `permission_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FK67oyulsv8xl2egfk7ysx8ox0w` (`permission_id`),
  KEY `FK31u1f7ks14ewefvaqvj3d08je` (`user_id`),
  CONSTRAINT `FK31u1f7ks14ewefvaqvj3d08je` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`),
  CONSTRAINT `FK67oyulsv8xl2egfk7ysx8ox0w` FOREIGN KEY (`permission_id`) REFERENCES `permission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `user_denied_permissions` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `denied_by` varchar(255) DEFAULT NULL,
  `reason` varchar(255) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `permission_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKhwd28mkdwedewgtimhdhhjbx6` (`permission_id`),
  KEY `FK4a1c1w4dnu3bnfppt5cjnuq6g` (`user_id`),
  CONSTRAINT `FK4a1c1w4dnu3bnfppt5cjnuq6g` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`),
  CONSTRAINT `FKhwd28mkdwedewgtimhdhhjbx6` FOREIGN KEY (`permission_id`) REFERENCES `permission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `user_roles` (
  `user_id` bigint NOT NULL,
  `role_id` bigint NOT NULL,
  PRIMARY KEY (`user_id`,`role_id`),
  KEY `FKrhfovtciq1l558cw6udg0h0d3` (`role_id`),
  CONSTRAINT `FK55itppkw3i07do3h7qoclqd4k` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`),
  CONSTRAINT `FKrhfovtciq1l558cw6udg0h0d3` FOREIGN KEY (`role_id`) REFERENCES `role` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `user_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `virtual_product_details` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `activation_date` datetime(6) DEFAULT NULL,
  `license_key` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `zipcode` (
  `id` bigint NOT NULL,
  `code` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_pc37rk133tpoq2j9b71h3sykn` (`code`),
  UNIQUE KEY `UKpc37rk133tpoq2j9b71h3sykn` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `zipcode_seq` (
  `next_val` bigint DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

SET SESSION FOREIGN_KEY_CHECKS = @craftline_previous_fk_checks;

-- Hibernate table-backed sequences require an initial row.
INSERT INTO `address_management_seq` (next_val) VALUES (1);
INSERT INTO `area_seq` (next_val) VALUES (1);
INSERT INTO `business_seq` (next_val) VALUES (1);
INSERT INTO `business_service_seq` (next_val) VALUES (1);
INSERT INTO `country_seq` (next_val) VALUES (1);
INSERT INTO `district_seq` (next_val) VALUES (1);
INSERT INTO `landmark_seq` (next_val) VALUES (1);
INSERT INTO `place_seq` (next_val) VALUES (1);
INSERT INTO `region_seq` (next_val) VALUES (1);
INSERT INTO `store_item_price_seq` (next_val) VALUES (1);
INSERT INTO `store_seq` (next_val) VALUES (1);
INSERT INTO `subregion_seq` (next_val) VALUES (1);
INSERT INTO `user_seq` (next_val) VALUES (1);
INSERT INTO `zipcode_seq` (next_val) VALUES (1);
