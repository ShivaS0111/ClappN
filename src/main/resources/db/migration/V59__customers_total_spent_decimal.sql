-- Older Hibernate-created schemas stored total_spent as DOUBLE.
-- V5 and CustomerEntity already use DECIMAL(12,2).
ALTER TABLE customers
    MODIFY total_spent DECIMAL(12,2) DEFAULT 0.00;
