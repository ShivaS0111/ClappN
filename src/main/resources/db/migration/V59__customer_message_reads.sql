ALTER TABLE customer_message
    ADD COLUMN read_at DATETIME(6) NULL,
    ADD INDEX idx_customer_message_unread (store_id, sender, read_at);

CREATE TRIGGER seller_inbox_customer_message AFTER INSERT ON customer_message
FOR EACH ROW
INSERT INTO seller_notification (business_id,store_id,kind,resource_id,event_name,detail)
SELECT s.business_id,s.id,'message',NEW.customer_id,'new',
       LEFT(CONCAT_WS(': ',CONCAT_WS(' ',c.first_name,c.last_name),LEFT(NEW.body,120)),1024)
FROM store s JOIN customers c ON c.id=NEW.customer_id
WHERE s.id=NEW.store_id AND s.business_id IS NOT NULL AND NEW.sender='CUSTOMER';
